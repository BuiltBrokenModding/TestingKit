import unittest
from types import SimpleNamespace
from unittest import mock

from check_container_world import WORLD_NAME, WorldFlow


class WorldEndpointChecksTest(unittest.TestCase):
	def test_checks_saved_game_rules_after_reopening_the_world(self):
		nether = SimpleNamespace(loaded=True, gameRules={"doDaylightCycle": "false", "doWeatherCycle": "false"})
		harness = SimpleNamespace(getWorldInfo=mock.Mock(return_value=nether))
		report = SimpleNamespace(results=[], check=lambda name, passed, detail=None:
				report.results.append((name, passed, detail)))
		steps = SimpleNamespace(run_chat_command=mock.Mock())
		flow = WorldFlow.__new__(WorldFlow)
		flow.harness = harness
		flow.report = report
		flow.steps = steps

		with mock.patch("check_container_world.time.sleep"):
			flow.check_saved_game_rules()

		steps.run_chat_command.assert_called_once_with("/execute in minecraft:the_nether run tp @s 0 80 0")
		harness.getWorldInfo.assert_called_once_with("minecraft:the_nether")
		self.assertEqual([("Nether game-rule updates persist after saving and reopening the world", True, repr(nether))],
				report.results)

	def test_checks_player_world_server_dimensions_and_unknown_world(self):
		player_world = SimpleNamespace(loaded=True, dimensionId="minecraft:the_nether",
				gameRules={"doDaylightCycle": "true"})
		worlds = [SimpleNamespace(dimensionId="minecraft:overworld", loaded=True),
				SimpleNamespace(dimensionId="minecraft:the_nether", loaded=True)]
		world_info = mock.Mock(side_effect=[
				SimpleNamespace(loaded=True, dimensionId="minecraft:the_nether", worldName=WORLD_NAME,
						gameMode="creative", gameRules={"doDaylightCycle": "true"}),
				SimpleNamespace(loaded=True, dimensionId="minecraft:the_nether", worldName=WORLD_NAME,
						gameMode="creative", gameRules={"doDaylightCycle": "false", "doWeatherCycle": "false"}),
				SimpleNamespace(loaded=True, dimensionId="minecraft:overworld", worldName=WORLD_NAME),
				SimpleNamespace(loaded=False, dimensionId="testkit:missing", worldName=None, gameRules={}),
		])
		set_game_rule = mock.Mock(side_effect=[False, False, False, True])
		harness = SimpleNamespace(getCurrentPlayerWorld=mock.Mock(return_value=player_world),
				getWorlds=mock.Mock(return_value=worlds), getWorldInfo=world_info, setGameRule=set_game_rule)
		report = SimpleNamespace(results=[], check=lambda name, passed, detail=None:
				report.results.append((name, passed, detail)))
		steps = SimpleNamespace(run_chat_command=mock.Mock(), turn_off_weather=mock.Mock(return_value=True),
				turn_off_day_cycle=mock.Mock(return_value=True))
		flow = WorldFlow.__new__(WorldFlow)
		flow.harness = harness
		flow.report = report
		flow.steps = steps

		with mock.patch("check_container_world.time.sleep"):
			flow.check_world_endpoints()

		steps.run_chat_command.assert_has_calls([
				mock.call("/execute in minecraft:the_nether run tp @s 0 80 0"),
		])
		harness.getCurrentPlayerWorld.assert_called_once_with()
		harness.getWorlds.assert_called_once_with()
		set_game_rule.assert_has_calls([
				mock.call("testkit:missing", "doDaylightCycle", "true"),
				mock.call("minecraft:the_nether", "testkit:missing", "true"),
				mock.call("minecraft:the_nether", "doDaylightCycle", "invalid"),
				mock.call("minecraft:the_nether", "doDaylightCycle", "true"),
		])
		steps.turn_off_weather.assert_called_once_with("minecraft:the_nether")
		steps.turn_off_day_cycle.assert_called_once_with("minecraft:the_nether")
		world_info.assert_has_calls([
				mock.call("minecraft:the_nether"),
				mock.call("minecraft:the_nether"),
				mock.call("minecraft:overworld"),
				mock.call("testkit:missing"),
		])
		self.assertEqual(17, len(report.results))
		self.assertTrue(all(passed for _, passed, _ in report.results), report.results)


if __name__ == "__main__":
	unittest.main()