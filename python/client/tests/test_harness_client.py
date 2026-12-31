import io
import json
import os
import sys
import tempfile
import unittest
from contextlib import redirect_stdout
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import Mock, patch

import harness_client
from harness_action_log import ACTION_LOG_ENVIRONMENT_VARIABLE, ActionLog
from harness_client import HarnessClient


class HarnessClientTest(unittest.TestCase):
    def setUp(self):
        self.socket = Mock()
        self.transport = Mock()
        self.protocol = Mock()
        self.service = Mock()

    def test_authenticates_before_exposing_generated_service_client(self):
        events = []
        self.transport.open.side_effect = lambda: events.append("open")
        self.protocol.writeString.side_effect = lambda token: events.append(("authenticate", token))
        self.transport.flush.side_effect = lambda: events.append("flush")

        def create_service_client(protocol):
            events.append("client")
            return self.service

        service_client = Mock(side_effect=create_service_client)

        with patch.object(harness_client.TSocket, "TSocket", return_value=self.socket) as make_socket:
            with patch.object(harness_client.TTransport, "TBufferedTransport", return_value=self.transport) as buffer_transport:
                with patch.object(harness_client.TBinaryProtocol, "TBinaryProtocol", return_value=self.protocol) as make_protocol:
                    with patch.object(harness_client.HarnessService, "Client", service_client):
                        client = HarnessClient("127.0.0.1", 9090, "launch-token", timeout_ms=2500)

        make_socket.assert_called_once_with("127.0.0.1", 9090)
        self.socket.setTimeout.assert_called_once_with(2500)
        buffer_transport.assert_called_once_with(self.socket)
        make_protocol.assert_called_once_with(self.transport)
        self.assertEqual(["open", ("authenticate", "launch-token"), "flush", "client"], events)
        service_client.assert_called_once_with(self.protocol)

        self.service.isReady.return_value = True
        self.assertTrue(client.isReady())
        self.service.isReady.assert_called_once_with()
        client.close()
        self.transport.close.assert_called_once_with()

    def test_reads_launch_token_from_environment(self):
        with patch.dict(os.environ, {"TESTKIT_HARNESS_TOKEN": "environment-token"}):
            with patch.object(harness_client.TSocket, "TSocket", return_value=self.socket):
                with patch.object(harness_client.TTransport, "TBufferedTransport", return_value=self.transport):
                    with patch.object(harness_client.TBinaryProtocol, "TBinaryProtocol", return_value=self.protocol):
                        with patch.object(harness_client.HarnessService, "Client", return_value=self.service):
                            HarnessClient("127.0.0.1", 9090)

        self.protocol.writeString.assert_called_once_with("environment-token")

    def test_rejects_missing_launch_token_without_connecting(self):
        with patch.dict(os.environ, {}, clear=True):
            with self.assertRaisesRegex(ValueError, "TESTKIT_HARNESS_TOKEN"):
                HarnessClient("127.0.0.1", 9090)

        self.socket.open.assert_not_called()

    def test_exposes_the_failure_and_its_keys_to_scripts(self):
        failure = harness_client.HarnessFailure(endpoint="typeText", error=Mock(
                key=harness_client.error_keys.ERROR_GAME_STOPPING))

        self.assertEqual("error.game.stopping", failure.error.key)

    def test_require_success_returns_the_payload(self):
        result = SimpleNamespace(state=harness_client.OperationState.SUCCEEDED, payload="payload")

        self.assertEqual("payload", harness_client.require_success(result, "setGameRule"))

    def test_require_success_raises_the_error_of_a_failed_operation(self):
        error = SimpleNamespace(key=harness_client.error_keys.ERROR_GAMERULE_UNKNOWN)
        result = SimpleNamespace(state=harness_client.OperationState.FAILED, error=error)

        with self.assertRaises(harness_client.HarnessFailure) as raised:
            harness_client.require_success(result, "setGameRule")

        self.assertEqual(("setGameRule", error), (raised.exception.endpoint, raised.exception.error))

    def test_require_success_reports_an_unfinished_operation_as_a_timeout(self):
        result = SimpleNamespace(state=harness_client.OperationState.RUNNING, operationId="abc")

        with self.assertRaisesRegex(TimeoutError, "abc"):
            harness_client.require_success(result, "setGameRule")

    def test_context_manager_closes_transport(self):
        with patch.object(harness_client.TSocket, "TSocket", return_value=self.socket):
            with patch.object(harness_client.TTransport, "TBufferedTransport", return_value=self.transport):
                with patch.object(harness_client.TBinaryProtocol, "TBinaryProtocol", return_value=self.protocol):
                    with patch.object(harness_client.HarnessService, "Client", return_value=self.service):
                        with HarnessClient("127.0.0.1", 9090, "launch-token"):
                            pass

        self.transport.close.assert_called_once_with()

    def test_closes_transport_when_authentication_fails(self):
        self.protocol.writeString.side_effect = RuntimeError("write failed")
        with patch.object(harness_client.TSocket, "TSocket", return_value=self.socket):
            with patch.object(harness_client.TTransport, "TBufferedTransport", return_value=self.transport):
                with patch.object(harness_client.TBinaryProtocol, "TBinaryProtocol", return_value=self.protocol):
                    with patch.object(harness_client.HarnessService, "Client", return_value=self.service):
                        with self.assertRaisesRegex(RuntimeError, "write failed"):
                            HarnessClient("127.0.0.1", 9090, "launch-token")

        self.transport.close.assert_called_once_with()


def slot(index, start_x, start_y):
    bounds = SimpleNamespace(startX=start_x, startY=start_y, endX=start_x + 16, endY=start_y + 16)
    return SimpleNamespace(index=index, bounds=bounds)


class HarnessClientAnnotationTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.path = Path(self.directory.name) / "actions.jsonl"
        self.service = Mock()
        self.service.getContainerSlots.return_value = SimpleNamespace(slots=[slot(0, 10, 20), slot(2, 50, 20)])
        self.output = io.StringIO()
        redirect = redirect_stdout(self.output)
        redirect.__enter__()
        self.addCleanup(redirect.__exit__, None, None, None)

    def create_client(self, logged=True):
        with patch.object(harness_client.TSocket, "TSocket"), \
                patch.object(harness_client.TTransport, "TBufferedTransport"), \
                patch.object(harness_client.TBinaryProtocol, "TBinaryProtocol"), \
                patch.object(harness_client.HarnessService, "Client", return_value=self.service), \
                patch.dict(os.environ, {}, clear=False):
            os.environ.pop(ACTION_LOG_ENVIRONMENT_VARIABLE, None)
            return HarnessClient("127.0.0.1", 9090, "token",
                                 action_log=ActionLog(self.path) if logged else None)

    def records(self):
        if not self.path.exists():
            return []
        return [json.loads(line) for line in self.path.read_text(encoding="utf-8").splitlines()]

    def test_section_records_its_start_and_end_around_the_calls(self):
        client = self.create_client()

        with client.section("World Setup"):
            client.isReady()

        start, call, end = self.records()
        self.assertEqual(("section", "start", "World Setup"), (start["type"], start["phase"], start["title"]))
        self.assertEqual("isReady", call["method"])
        self.assertEqual(("end", start["id"], False), (end["phase"], end["id"], end["failed"]))
        self.assertIn("Start: World Setup", self.output.getvalue())
        self.assertIn("End: World Setup", self.output.getvalue())

    def test_section_left_by_an_error_is_marked_failed_and_reraises(self):
        client = self.create_client()

        with self.assertRaises(KeyError):
            with client.section("Setup"):
                raise KeyError("boom")

        self.assertTrue(self.records()[-1]["failed"])
        self.assertIn("End: Setup (failed)", self.output.getvalue())

    def test_section_without_an_action_log_only_prints(self):
        client = self.create_client(logged=False)

        with client.section("Setup"):
            pass

        self.assertEqual([], self.records())
        self.assertIn("Start: Setup", self.output.getvalue())

    def test_highlight_slots_records_one_box_per_slot_without_logging_the_lookup(self):
        client = self.create_client()

        with client.highlight_slots((2, 0), "Watched"):
            pass

        start, end = self.records()
        self.assertEqual(("highlight", "start", "Watched"), (start["type"], start["phase"], start["label"]))
        self.assertEqual([[50, 20, 66, 36], [10, 20, 26, 36]], start["boxes"])
        self.assertEqual(("end", start["id"]), (end["phase"], end["id"]))

    def test_highlight_of_an_unknown_slot_warns_and_keeps_the_known_ones(self):
        client = self.create_client()

        with client.highlight_slots((0, 7)):
            pass

        self.assertEqual([[10, 20, 26, 36]], self.records()[0]["boxes"])
        self.assertIn("WARNING", self.output.getvalue())

    def test_highlight_that_cannot_be_measured_warns_and_runs_the_block(self):
        self.service.getContainerSlots.side_effect = RuntimeError("no screen")
        client = self.create_client()
        ran = []

        with client.highlight_slots((0,)):
            ran.append(True)

        self.assertEqual([True], ran)
        self.assertEqual([], self.records())
        self.assertIn("WARNING", self.output.getvalue())

    def test_highlight_without_an_action_log_makes_no_harness_calls(self):
        client = self.create_client(logged=False)

        with client.highlight_slots((0,)):
            pass

        self.service.getContainerSlots.assert_not_called()

    def test_highlight_area_accepts_screen_bounds_or_a_tuple(self):
        client = self.create_client()

        with client.highlight_area(slot(0, 1, 2).bounds):
            pass
        with client.highlight_area((3, 4, 5, 6)):
            pass

        boxes = [record["boxes"] for record in self.records() if record["phase"] == "start"]
        self.assertEqual([[[1, 2, 17, 18]], [[3, 4, 5, 6]]], boxes)

    def test_highlight_left_by_an_error_still_ends(self):
        client = self.create_client()

        with self.assertRaises(KeyError):
            with client.highlight_area((0, 0, 1, 1)):
                raise KeyError("boom")

        self.assertEqual("end", self.records()[-1]["phase"])


if __name__ == "__main__":
    unittest.main()