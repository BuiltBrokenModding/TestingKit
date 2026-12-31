import tempfile
import unittest
from pathlib import Path
from types import SimpleNamespace
from unittest import mock

from check_operations import DEFAULT_WORLD_NAME, main, make_check
from client_suite import run_client_check
from fake_game import FakeGame, failed, succeeded
from harness_client import ACTION_WAIT_MILLIS
from test_client_suite import FakeClient
from testkit_harness import constants
from testkit_harness.ttypes import (GameRuleResult, HarnessError, HarnessFailure, OperationResult, OperationState,
		Vec3d)


class OperationsGame(FakeGame):
	"""The fake game with the game rules and the player that the example reads and changes."""

	def __init__(self, **arguments):
		super().__init__(**arguments)
		self.rules = {"doDaylightCycle": "true"}
		self.position = Vec3d(0.5, 4.0, 0.5)
		self.teleport_waits = []
		self.teleport_target = None
		self.teleport_error = None

	def getCurrentPlayerWorld(self):
		return SimpleNamespace(loaded=True, dimensionId="minecraft:overworld")

	def setGameRule(self, dimension_id, rule, value, wait_millis):
		if rule not in self.rules:
			return failed(constants.ERROR_GAMERULE_UNKNOWN)
		previous, self.rules[rule] = self.rules[rule], value
		return succeeded(wait_millis, gameRule=GameRuleResult(ruleName=rule, previousValue=previous,
				currentValue=value, changed=previous != value))

	def clickKey(self, key, modifiers, wait_millis):
		if key > 348:
			raise HarnessFailure(endpoint="clickKey", error=HarnessError(key=constants.ERROR_INPUT_INVALID_KEY,
					message="invalid key", details={}))
		return super().clickKey(key, modifiers, wait_millis)

	def getPlayer(self, player):
		return SimpleNamespace(entity=SimpleNamespace(position=self.position))

	def teleportPlayer(self, position, player, wait_millis):
		self.teleport_waits.append(wait_millis)
		self.teleport_target = position
		return OperationResult(operationId="teleport", state=OperationState.QUEUED)

	def waitForOperation(self, operation_id, timeout_millis):
		if operation_id != "teleport":
			return super().waitForOperation(operation_id, timeout_millis)
		if self.teleport_error is not None:
			return failed(self.teleport_error)
		self.position = self.teleport_target
		return succeeded(ACTION_WAIT_MILLIS, player=self.getPlayer(""))


class CheckOperationsTest(unittest.TestCase):
	"""Runs the example check end to end: runner, steps and fake game together."""

	def setUp(self):
		patcher = mock.patch("time.sleep")
		patcher.start()
		self.addCleanup(patcher.stop)
		self._directory = tempfile.TemporaryDirectory()
		self.addCleanup(self._directory.cleanup)
		self.root = Path(self._directory.name)
		self.output = self.root / "output"
		self.output.mkdir()
		self.game_directory = self.root / "game"
		self.game = OperationsGame(game_directory=self.game_directory)

	def run_example(self):
		client = FakeClient(self.output, self.game_directory)
		client.game = self.game
		return run_client_check("operations", make_check("demo"), game_directory=self.game_directory,
				start=lambda name, **arguments: client, pause=0)

	def test_every_pattern_passes_and_changes_the_game(self):
		report = self.run_example()

		self.assertTrue(report.ok, [result for result in report.results if not result["passed"]])
		self.assertEqual("false", self.game.rules["doDaylightCycle"])
		self.assertEqual([0], self.game.teleport_waits)
		self.assertEqual(5.0, self.game.position.y)
		self.assertEqual(["/time set day"], self.game.commands)
		self.assertEqual("MainMenuScreen", self.game.screen_name)

	def test_a_failed_operation_fails_the_report_with_its_error_key(self):
		self.game.teleport_error = constants.ERROR_PLAYER_NOT_FOUND

		report = self.run_example()

		self.assertFalse(report.ok)
		self.assertTrue(any(constants.ERROR_PLAYER_NOT_FOUND in result["detail"] for result in report.results),
				report.results)


class MainTest(unittest.TestCase):

	def test_the_world_option_reaches_the_check(self):
		with mock.patch("check_operations.make_check") as make, \
				mock.patch("client_suite.run_client_check", return_value=SimpleNamespace(ok=True)):
			code = main(["--world", "my world"])

		make.assert_called_once_with("my world")
		self.assertEqual(0, code)

	def test_the_default_world_name_is_used_without_the_option(self):
		with mock.patch("check_operations.make_check") as make, \
				mock.patch("client_suite.run_client_check", return_value=SimpleNamespace(ok=True)):
			main([])

		make.assert_called_once_with(DEFAULT_WORLD_NAME)


if __name__ == "__main__":
	unittest.main()
