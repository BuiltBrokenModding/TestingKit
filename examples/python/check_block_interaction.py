#!/usr/bin/env python3
"""Aim and block endpoints in a real client: create a Superflat world, then exercise each call.

Each endpoint has its own stage method, so a failure points at the call that broke.
"""

import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "python" / "tools"))

import checkout_paths  # noqa: F401
from container_suite import suite_main
from harness_steps import HarnessSteps, WorldSettings

WORLD_NAME = "block interaction"
WORLD_COMMANDS = ("/gamemode creative", "/difficulty peaceful", "/time set day", "/gamerule doDaylightCycle false",
		"/weather clear", "/tp @s 0.5 4 0.5 0 0")


class BlockFlow:
	def __init__(self, harness, driver, report):
		self.harness = harness
		self.driver = driver
		self.report = report
		self.steps = HarnessSteps(harness, driver, report, screenshots=True)

	def enter_world(self):
		self.steps.wait_for_main_menu()
		selection = self.steps.open_world_list()
		self.steps.create_world(WorldSettings(WORLD_NAME, "creative", "superflat"), selection)
		self.steps.wait_in_world(timeout=300)
		self.steps.run_chat_commands(WORLD_COMMANDS)
		time.sleep(2.0)

	def stage_get_player_aim(self):
		harness, report = self.harness, self.report
		local = harness.getPlayerAim("")
		player = harness.getPlayer("")
		position = player.entity.position
		report.check("getPlayerAim reads the local look angles",
				abs(local.yaw - player.entity.yaw) < 0.01 and abs(local.pitch - player.entity.pitch) < 0.01,
				repr(local))
		report.check("getPlayerAim puts the eyes above the feet", local.eyePosition.x == position.x
				and abs(local.eyePosition.y - position.y - 1.62) < 0.01 and local.eyePosition.z == position.z,
				repr(local))
		report.check("getPlayerAim reports the creative reach", local.reach == 5.0, repr(local))
		named = harness.getPlayerAim(player.name)
		report.check("getPlayerAim reads the server player", named == local, "{} != {}".format(named, local))

	def run(self):
		self.enter_world()
		self.stage_get_player_aim()


def check_blocks(container, harness, driver, report):
	BlockFlow(harness, driver, report).run()


if __name__ == "__main__":
	sys.exit(suite_main("block_interaction", check_blocks))
