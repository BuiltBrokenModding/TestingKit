import unittest
from types import SimpleNamespace
from unittest import mock

from check_container_world import WORLD_NAME, WorldFlow


class WorldEndpointChecksTest(unittest.TestCase):
	def test_checks_player_world_server_dimensions_and_unknown_world(self):
		player_world = SimpleNamespace(loaded=True, dimensionId="minecraft:the_nether",
				gameRules={"doDaylightCycle": "true"})
		worlds = [SimpleNamespace(dimensionId="minecraft:overworld", loaded=True),
				SimpleNamespace(dimensionId="minecraft:the_nether", loaded=True)]
		world_info = mock.Mock(side_effect=[
				SimpleNamespace(loaded=True, dimensionId="minecraft:the_nether", worldName=WORLD_NAME,
						gameMode="creative", gameRules={"doDaylightCycle": "false"}),
				SimpleNamespace(loaded=True, dimensionId="minecraft:overworld", worldName=WORLD_NAME),
				SimpleNamespace(loaded=False, dimensionId="testkit:missing", worldName=None, gameRules={}),
		])
		harness = SimpleNamespace(getCurrentPlayerWorld=mock.Mock(return_value=player_world),
				getWorlds=mock.Mock(return_value=worlds), getWorldInfo=world_info)
		report = SimpleNamespace(results=[], check=lambda name, passed, detail=None:
				report.results.append((name, passed, detail)))
		steps = SimpleNamespace(run_chat_command=mock.Mock())
		flow = WorldFlow.__new__(WorldFlow)
		flow.harness = harness
		flow.report = report
		flow.steps = steps

		with mock.patch("check_container_world.time.sleep"):
			flow.check_world_endpoints()

		steps.run_chat_command.assert_has_calls([
				mock.call("/execute in minecraft:the_nether run tp @s 0 80 0"),
				mock.call("/gamerule doDaylightCycle false"),
		])
		harness.getCurrentPlayerWorld.assert_called_once_with()
		harness.getWorlds.assert_called_once_with()
		world_info.assert_has_calls([
				mock.call("minecraft:the_nether"),
				mock.call("minecraft:overworld"),
				mock.call("testkit:missing"),
		])
		self.assertEqual(9, len(report.results))
		self.assertTrue(all(passed for _, passed, _ in report.results), report.results)


if __name__ == "__main__":
	unittest.main()