import json
import os
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import Mock, patch

import harness_client
from harness_action_log import ACTION_LOG_ENVIRONMENT_VARIABLE, ActionLog, summarize_value
from harness_client import HarnessClient
from testkit_harness.ttypes import (ClickKeyStep, HarnessError, MousePosition, OperationPayload, OperationResult,
                                    OperationState, SequenceResult, SequenceStep, TypeTextStep)


class FakeClock:
    def __init__(self, *times):
        self.times = list(times)

    def __call__(self):
        return self.times.pop(0)


class ActionLogTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.path = Path(self.directory.name) / "actions.jsonl"

    def read_records(self):
        return [json.loads(line) for line in self.path.read_text(encoding="utf-8").splitlines()]

    def test_records_successful_call_with_timing_arguments_and_result(self):
        # Arrange - a log with a fixed clock and a call that returns a value
        log = ActionLog(self.path, clock=FakeClock(100.0, 100.25))
        function = Mock(return_value=True)

        # Act - run the call through the log
        result = log.call("setMousePosition", function, (120.5, 64.0), {})

        # Assert - the call result is untouched and one record describes it
        self.assertTrue(result)
        function.assert_called_once_with(120.5, 64.0)
        self.assertEqual([{
            "type": "thrift",
            "method": "setMousePosition",
            "t": 100.0,
            "duration_ms": 250.0,
            "args": [120.5, 64.0],
            "result": "True",
        }], self.read_records())

    def test_records_failed_call_and_reraises(self):
        # Arrange
        log = ActionLog(self.path, clock=FakeClock(5.0, 5.5))
        function = Mock(side_effect=ValueError("bad coordinates"))

        # Act / Assert - the original exception reaches the caller
        with self.assertRaises(ValueError):
            log.call("setMousePosition", function, (-1.0, 0.0), {})

        record = self.read_records()[0]
        self.assertEqual("ValueError: bad coordinates", record["error"])
        self.assertNotIn("result", record)

    def test_a_failed_operation_is_recorded_as_an_error(self):
        log = ActionLog(self.path)
        result = OperationResult(operationId="1", state=OperationState.FAILED,
                                 error=HarnessError(key="error.input.position_mismatch", message="moved", details={}))

        log.call("clickMouseButton", Mock(return_value=result), (0, None, 100), {})

        record = self.read_records()[0]
        self.assertEqual("error.input.position_mismatch: moved", record["error"])
        self.assertNotIn("result", record)

    def test_a_succeeded_operation_is_recorded_with_its_state_and_payload(self):
        log = ActionLog(self.path)
        result = OperationResult(operationId="1", state=OperationState.SUCCEEDED,
                                 payload=OperationPayload(mousePosition=MousePosition(x=1.0, y=2.0)))

        log.call("setMousePosition", Mock(return_value=result), (1.0, 2.0, 100), {})

        self.assertEqual("SUCCEEDED MousePosition(x=1.0, y=2.0)", self.read_records()[0]["result"])

    def test_a_sequence_is_recorded_by_its_steps(self):
        log = ActionLog(self.path)
        steps = [SequenceStep(clickKey=ClickKeyStep(key=84, modifiers=0)),
                 SequenceStep(typeText=TypeTextStep(text="/weather clear"))]
        result = OperationResult(operationId="1", state=OperationState.SUCCEEDED,
                                 payload=OperationPayload(sequence=SequenceResult(steps=[])))

        log.call("runSequence", Mock(return_value=result), (steps, 100), {})

        record = self.read_records()[0]
        self.assertEqual(["clickKey(key=84, modifiers=0), typeText(text='/weather clear')", 100], record["args"])
        self.assertEqual("SUCCEEDED 0 steps", record["result"])

    def test_binary_results_are_summarized_by_length(self):
        self.assertEqual("<3 bytes>", summarize_value(b"abc"))
        self.assertEqual("<3 bytes>", summarize_value(memoryview(b"abc")))

    def test_long_values_are_truncated(self):
        summary = summarize_value("x" * 1000)

        self.assertLessEqual(len(summary), 200)
        self.assertTrue(summary.endswith("..."))

    def test_appends_one_line_per_call(self):
        log = ActionLog(self.path)

        log.call("isReady", Mock(return_value=False), (), {})
        log.call("isReady", Mock(return_value=True), (), {})

        self.assertEqual(2, len(self.read_records()))


class ActionLogAnnotationTest(unittest.TestCase):
    def test_annotation_records_carry_their_type_fields_and_time(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "actions.jsonl"
            log = ActionLog(path, clock=FakeClock(42.0))

            log.annotate("section", phase="start", id="a1", title="World Setup")

            self.assertEqual({"type": "section", "phase": "start", "id": "a1", "title": "World Setup", "t": 42.0},
                             json.loads(path.read_text(encoding="utf-8")))


class HarnessClientActionLogTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.path = Path(self.directory.name) / "actions.jsonl"
        self.service = Mock()
        self.service.isReady.return_value = True

    def create_client(self, **options):
        with patch.object(harness_client.TSocket, "TSocket"), \
                patch.object(harness_client.TTransport, "TBufferedTransport"), \
                patch.object(harness_client.TBinaryProtocol, "TBinaryProtocol"), \
                patch.object(harness_client.HarnessService, "Client", return_value=self.service):
            return HarnessClient("127.0.0.1", 9090, "secret-token", **options)

    def test_logs_calls_made_through_the_client_without_the_token(self):
        client = self.create_client(action_log=ActionLog(self.path))

        self.assertTrue(client.isReady())

        text = self.path.read_text(encoding="utf-8")
        self.assertEqual("isReady", json.loads(text)["method"])
        self.assertNotIn("secret-token", text)

    def test_does_not_log_when_no_action_log_is_configured(self):
        with patch.dict(os.environ, {}, clear=False):
            os.environ.pop(ACTION_LOG_ENVIRONMENT_VARIABLE, None)
            client = self.create_client()

            self.assertTrue(client.isReady())

        self.assertFalse(self.path.exists())

    def test_environment_variable_selects_the_action_log_file(self):
        with patch.dict(os.environ, {ACTION_LOG_ENVIRONMENT_VARIABLE: str(self.path)}):
            client = self.create_client()

        client.isReady()

        self.assertEqual("isReady", json.loads(self.path.read_text(encoding="utf-8"))["method"])


if __name__ == "__main__":
    unittest.main()
