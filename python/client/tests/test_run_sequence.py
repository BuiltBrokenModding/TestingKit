import unittest
from unittest import mock

from harness_client import ACTION_WAIT_MILLIS, run_sequence
from testkit_harness import constants
from testkit_harness.ttypes import (AwaitScreenStep, ClickKeyStep, HarnessError, HarnessFailure, OperationPayload,
		OperationResult, OperationState, SequenceResult, SequenceStep, SequenceStepResult, StepOutcome)


KEY_STEP = SequenceStep(clickKey=ClickKeyStep(key=84, modifiers=0))
WAIT_STEP = SequenceStep(awaitScreen=AwaitScreenStep(screen="ChatScreen", timeoutMillis=90_000))


def answer(state, outcomes=None, key=None):
	payload = None
	if outcomes is not None:
		steps = [SequenceStepResult(index=index, outcome=outcome) for index, outcome in enumerate(outcomes)]
		payload = OperationPayload(sequence=SequenceResult(steps=steps))
	error = None if key is None else HarnessError(key=key, message="failed", details={})
	return OperationResult(operationId="7", state=state, payload=payload, error=error)


class Clock:

	def __init__(self):
		self.now = 0.0

	def __call__(self):
		return self.now


class RunSequenceTest(unittest.TestCase):

	def setUp(self):
		self.clock = Clock()
		patcher = mock.patch("harness_client.time.monotonic", self.clock)
		patcher.start()
		self.addCleanup(patcher.stop)

	def harness_that_stays_unfinished(self):
		def wait(operation_id, timeout_millis):
			self.clock.now += timeout_millis / 1000.0
			return answer(OperationState.RUNNING)

		return mock.Mock(runSequence=mock.Mock(return_value=answer(OperationState.QUEUED)),
				waitForOperation=mock.Mock(side_effect=wait))

	def test_a_finished_sequence_returns_its_payload(self):
		done = answer(OperationState.SUCCEEDED, [StepOutcome.SUCCEEDED])
		harness = mock.Mock(runSequence=mock.Mock(return_value=done))

		self.assertEqual(done.payload, run_sequence(harness, [KEY_STEP]))

		harness.runSequence.assert_called_once_with([KEY_STEP], ACTION_WAIT_MILLIS)
		harness.waitForOperation.assert_not_called()

	def test_an_unfinished_sequence_is_waited_for(self):
		done = answer(OperationState.SUCCEEDED, [StepOutcome.SUCCEEDED])
		harness = mock.Mock(runSequence=mock.Mock(return_value=answer(OperationState.QUEUED)),
				waitForOperation=mock.Mock(side_effect=[answer(OperationState.RUNNING), done]))

		self.assertEqual(done.payload, run_sequence(harness, [KEY_STEP]))

		self.assertEqual([mock.call("7", ACTION_WAIT_MILLIS)] * 2, harness.waitForOperation.call_args_list)

	def test_the_overall_timeout_comes_from_the_steps(self):
		harness = self.harness_that_stays_unfinished()

		with self.assertRaises(TimeoutError):
			run_sequence(harness, [KEY_STEP, WAIT_STEP])

		waits = [call.args[1] for call in harness.waitForOperation.call_args_list]
		self.assertEqual(2 * ACTION_WAIT_MILLIS + 90_000, sum(waits))
		self.assertLessEqual(max(waits), ACTION_WAIT_MILLIS)

	def test_a_failed_sequence_raises_the_error_of_the_failed_step(self):
		failure = answer(OperationState.FAILED,
				[StepOutcome.SUCCEEDED, StepOutcome.FAILED, StepOutcome.SKIPPED], constants.ERROR_OPERATION_TIMEOUT)
		harness = mock.Mock(runSequence=mock.Mock(return_value=failure))

		with self.assertRaises(HarnessFailure) as raised:
			run_sequence(harness, [KEY_STEP, WAIT_STEP, KEY_STEP])

		self.assertEqual(constants.ERROR_OPERATION_TIMEOUT, raised.exception.error.key)
		self.assertEqual("runSequence step 1", raised.exception.endpoint)


if __name__ == "__main__":
	unittest.main()
