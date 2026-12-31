#!/usr/bin/env python3
"""Example check showing how to use the results of harness calls; see docs/harness/usage.md.

It enters (or creates) a world in a local client and shows four patterns: reading the result of an action, expecting a
known error key, waiting for an operation that was not finished at once, and running steps as one sequence. Run it as
described in check_client_world.py. It turns off the day cycle and sets the time to day in that world.

	python check_operations.py --port 9092 --world "my mod world"
"""

import sys
import time
from pathlib import Path

# Allow this example to run directly from a checkout; elsewhere the shipped folders must be on PYTHONPATH.
_PARENTS = Path(__file__).resolve().parents
TOOLS_DIRECTORY = _PARENTS[2] / "python" / "tools" if len(_PARENTS) > 2 else None
if TOOLS_DIRECTORY is not None and (TOOLS_DIRECTORY / "checkout_paths.py").is_file():
	sys.path.insert(0, str(TOOLS_DIRECTORY))
	import checkout_paths  # noqa: F401

from client_suite import build_parser, run_from_args
from harness_client import ACTION_WAIT_MILLIS, HarnessFailure, error_keys, require_success, run_sequence
from harness_steps import HarnessSteps, WorldSettings
from testkit_harness.ttypes import (AwaitScreenStep, ClickKeyStep, OperationState, SequenceStep, StepOutcome,
		TypeTextStep, Vec3d)

DEFAULT_WORLD_NAME = "client world"

# GLFW key codes.
KEY_ENTER = 257
KEY_T = 84


def wait_until_finished(harness, result, timeout=60):
	"""Waits for an operation that is still unfinished. Never repeat the call itself: the operation is still running."""
	deadline = time.monotonic() + timeout
	while result.state in (OperationState.QUEUED, OperationState.RUNNING) and time.monotonic() < deadline:
		result = harness.waitForOperation(result.operationId, ACTION_WAIT_MILLIS)
	return result


def expect_failure(report, description, key, call):
	"""Passes when `call` fails with the error `key`.

	A call that is refused raises at once and an accepted one that fails says so in its result; `require_success` turns
	the second into the same `HarnessFailure`. Match on the key, never on the message.
	"""
	try:
		require_success(call(), description)
	except HarnessFailure as failure:
		return report.check(description, failure.error.key == key, failure.error.key)
	return report.check(description, False, "the call succeeded")


def check_result_values(harness, report, dimension_id):
	"""An action reports what it did, so there is no need to read the value back."""
	result = harness.setGameRule(dimension_id, "doDaylightCycle", "false", ACTION_WAIT_MILLIS)
	rule = require_success(result, "setGameRule").gameRule
	report.check("the day cycle is off", rule.currentValue == "false",
			"was {}, changed: {}".format(rule.previousValue, rule.changed))


def check_known_failures(harness, report, dimension_id):
	expect_failure(report, "an unknown game rule fails", error_keys.ERROR_GAMERULE_UNKNOWN,
			lambda: harness.setGameRule(dimension_id, "noSuchRule", "true", ACTION_WAIT_MILLIS))
	expect_failure(report, "an invalid key is refused", error_keys.ERROR_INPUT_INVALID_KEY,
			lambda: harness.clickKey(999, 0, ACTION_WAIT_MILLIS))


def check_waiting_later(harness, report):
	"""Starts a teleport without waiting, which leaves the script free until it asks for the outcome."""
	start = harness.getPlayer("").entity.position
	target = Vec3d(start.x, start.y + 1, start.z)
	result = wait_until_finished(harness, harness.teleportPlayer(target, "", 0))
	moved = require_success(result, "teleportPlayer").player
	report.check("the player was moved up", abs(moved.entity.position.y - target.y) < 0.01, moved.entity.position)


def check_sequence(harness, report):
	"""Sends a chat command in one call; the game itself waits for chat to open and close, so nothing sleeps."""
	payload = run_sequence(harness, [
		SequenceStep(clickKey=ClickKeyStep(key=KEY_T, modifiers=0)),
		SequenceStep(awaitScreen=AwaitScreenStep(screen="ChatScreen", timeoutMillis=15000)),
		SequenceStep(typeText=TypeTextStep(text="/time set day")),
		SequenceStep(clickKey=ClickKeyStep(key=KEY_ENTER, modifiers=0)),
		SequenceStep(awaitScreen=AwaitScreenStep(screen="", timeoutMillis=15000)),
	])
	steps = payload.sequence.steps
	report.check("the chat command was sent", all(step.outcome == StepOutcome.SUCCEEDED for step in steps),
			"{} steps".format(len(steps)))


def make_check(world_name):
	def check_operations(client, harness, driver, report):
		steps = HarnessSteps(harness, driver, report, game_directory=client.game_directory)
		steps.wait_for_main_menu()
		steps.enter_world(WorldSettings(world_name))
		dimension_id = harness.getCurrentPlayerWorld().dimensionId
		check_result_values(harness, report, dimension_id)
		check_known_failures(harness, report, dimension_id)
		check_waiting_later(harness, report)
		check_sequence(harness, report)
		steps.save_and_quit()

	return check_operations


def main(argv=None):
	parser = build_parser(__doc__)
	parser.add_argument("--world", default=DEFAULT_WORLD_NAME, help="Name of the world to enter or create (default: %(default)s)")
	args = parser.parse_args(argv)
	return run_from_args("operations", make_check(args.world), args)


if __name__ == "__main__":
	sys.exit(main())
