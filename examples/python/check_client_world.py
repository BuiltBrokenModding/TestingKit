#!/usr/bin/env python3
"""Example check for a local client: reach the main menu, enter (or create) a world, run commands, save and quit.

Copy this file to start a check for your own mod. It starts `runClient`, so run it from a workspace that has the TestKit
on the game's classpath with the harness port configured (see docs/harness/README.md). The world is created the first
time and opened on later runs, because its saved folder is looked up in the client's game folder.

	python check_client_world.py --port 9092 --world "my mod world"
"""

import sys
from pathlib import Path

# Allow this example to run directly from a checkout; elsewhere the shipped folders must be on PYTHONPATH.
_PARENTS = Path(__file__).resolve().parents
TOOLS_DIRECTORY = _PARENTS[2] / "python" / "tools" if len(_PARENTS) > 2 else None
if TOOLS_DIRECTORY is not None and (TOOLS_DIRECTORY / "checkout_paths.py").is_file():
	sys.path.insert(0, str(TOOLS_DIRECTORY))
	import checkout_paths  # noqa: F401

from client_suite import build_parser, run_from_args
from harness_steps import PEACEFUL_DAY_COMMANDS, HarnessSteps, WorldSettings

DEFAULT_WORLD_NAME = "client world"


def make_check(world_name):
	def check_world(client, harness, driver, report):
		steps = HarnessSteps(harness, driver, report, game_directory=client.game_directory, screenshots=True)
		steps.wait_for_main_menu()
		steps.enter_world(WorldSettings(world_name))
		steps.run_chat_commands(PEACEFUL_DAY_COMMANDS)
		driver.screenshot("world")
		steps.save_and_quit()
		report.check("the world was saved", steps.world_saved(world_name))

	return check_world


def main(argv=None):
	parser = build_parser(__doc__)
	parser.add_argument("--world", default=DEFAULT_WORLD_NAME, help="Name of the world to enter or create (default: %(default)s)")
	args = parser.parse_args(argv)
	return run_from_args("client_world", make_check(args.world), args)


if __name__ == "__main__":
	sys.exit(main())
