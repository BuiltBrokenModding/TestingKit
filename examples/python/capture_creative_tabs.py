#!/usr/bin/env python3
"""Start Minecraft through the harness, enter a peaceful Superflat creative world, and screenshot every creative tab.

The script starts `runClient` (unless --attach is given), creates the world named "creative tab test" when it does
not exist yet (Superflat, creative) or opens it when it does, then uses chat commands to force day, peaceful
difficulty, no daylight cycle and no weather change. It opens the creative inventory and saves one PNG per tab into
a timestamped directory under `.tests`.

All input goes through the harness, so no operating system mouse or keyboard input is used. Pass --attach to reuse a
client that is already running; its launch token must then be in TESTKIT_HARNESS_TOKEN.

The world and inventory work is done by the reusable steps in `harness_steps`; this script only adds the screenshots.
"""

import argparse
import contextlib
import os
import re
import sys
import time
from pathlib import Path

# Allow this repository example to run directly from a checkout.
SOURCE_ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(SOURCE_ROOT / "python" / "tools"))

import checkout_paths  # noqa: F401

from compose_recording import compose
from harness_client import ACTION_WAIT_MILLIS, HarnessClient, require_success
from harness_driver import HarnessDriver, log
from harness_steps import PEACEFUL_DAY_COMMANDS, HarnessSteps, WorldSettings
from harness_test_utils import (DEFAULT_CLIENT_PORT, create_test_output_directory, start_client, wait_for_harness)
from harness_worlds import temporary_options
from recording_session import RecordingSession, Win32Api, wait_for_window


DEFAULT_HOST = "127.0.0.1"
DEFAULT_TEST_NAME = "creative_tab_test"
DEFAULT_GAME_DIRECTORY = SOURCE_ROOT / ".tests" / "client"
WORLD_NAME = "creative tab test"

# Run in this order: force the state first, then freeze it.
GAME_RULE_COMMANDS = PEACEFUL_DAY_COMMANDS


def creative_tab_file_name(tab_id):
	"""Make a stable creative tab ID safe for use in a screenshot filename."""
	if not isinstance(tab_id, str) or not tab_id:
		raise ValueError("Creative tab ID must be a non-empty string")
	return (re.sub(r"[^a-z0-9_-]+", "_", tab_id.casefold()).strip("_-") or "tab")[:100]


class CreativeTabCapture:
	"""Drives one connected harness client through the world setup and the tab screenshots."""

	def __init__(self, harness, output_directory, game_directory, pause=1.0):
		self.harness = harness
		self.output_directory = Path(output_directory)
		self.steps = HarnessSteps(harness, HarnessDriver(harness, output_directory, pause=pause),
				game_directory=game_directory)

	def screenshot(self, image_name):
		path = self.output_directory / image_name
		path.write_bytes(bytes(self.harness.takeScreenshot()))
		log("saved {}".format(path))
		return path

	def enter_world(self):
		outcome = self.steps.enter_world(WorldSettings(WORLD_NAME))
		log("world {!r} was {}".format(WORLD_NAME, outcome))

	def prepare_world(self):
		self.steps.run_chat_commands(GAME_RULE_COMMANDS)
		self.screenshot("00_command_feedback.png")
		# Let the chat messages fade so they stay out of the screenshots.
		time.sleep(12)
		self.screenshot("00_world.png")

	def capture_tabs(self):
		self.steps.open_creative_inventory()
		tabs = self.harness.getCreativeTabs().tabs
		saved = []
		for index, tab in enumerate(tabs, start=1):
			self.steps.select_creative_tab(tab.id)
			saved.append(self.screenshot("{:02d}_{}.png".format(index, creative_tab_file_name(tab.id))))
		self.steps.close_creative_inventory()
		return saved

	def run(self):
		require_success(self.harness.setWindowFocus(True, ACTION_WAIT_MILLIS), "setWindowFocus")
		self.enter_world()
		self.prepare_world()
		return self.capture_tabs()


def run_capture(host, port, token, output_directory, game_directory, record=False):
	"""Runs the capture on a ready harness; with `record` it also films the window and renders the annotated video."""
	if not record:
		with HarnessClient(host, port, token) as harness:
			return CreativeTabCapture(harness, output_directory, game_directory).run()
	api = Win32Api()
	window, region = wait_for_window(api, "Minecraft", timeout=300)
	# The capture films a screen region, so the game window has to be above every other window.
	api.set_topmost(window, True)
	try:
		with RecordingSession(output_directory, region, window, api):
			time.sleep(2)
			with HarnessClient(host, port, token) as harness:
				saved = CreativeTabCapture(harness, output_directory, game_directory).run()
			time.sleep(2)
	finally:
		api.set_topmost(window, False)
	log("rendering the annotated video")
	log("saved video {}".format(compose(output_directory)))
	return saved


def main(argv=None):
	parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
	parser.add_argument("--host", default=DEFAULT_HOST, help="Harness host with --attach (default: %(default)s)")
	parser.add_argument("--port", type=int, default=DEFAULT_CLIENT_PORT, help="Harness port (default: %(default)s)")
	parser.add_argument("--attach", action="store_true",
			help="Use an already running client instead of starting one; needs TESTKIT_HARNESS_TOKEN")
	parser.add_argument("--keep-running", action="store_true", help="Leave a client started by this script running")
	parser.add_argument("--record", action="store_true",
			help="Film the game window and render an annotated video (needs ffmpeg on the PATH; Windows)")
	parser.add_argument("--test-name", default=DEFAULT_TEST_NAME,
			help="Name for the timestamped directory under .tests (default: %(default)s)")
	parser.add_argument("--game-directory", type=Path, default=DEFAULT_GAME_DIRECTORY,
			help="Directory holding the client's saves folder (default: %(default)s)")
	args = parser.parse_args(argv)

	with contextlib.ExitStack() as stack:
		if args.attach:
			token = os.environ.get("TESTKIT_HARNESS_TOKEN")
			if token is None or not token.strip():
				parser.error("TESTKIT_HARNESS_TOKEN is not set or is empty")
			port = args.port
			output_directory = create_test_output_directory(args.test_name)
		else:
			# The tutorial hint would otherwise cover every screenshot; the original options are restored afterwards.
			stack.enter_context(temporary_options(args.game_directory, tutorialStep="none"))
			client = start_client(args.test_name, port=args.port)
			if not args.keep_running:
				stack.callback(client.stop)
			token, port, output_directory = client.token, client.port, client.output_directory
		log("screenshots go to {}".format(output_directory))
		wait_for_harness(args.host, port, token)
		time.sleep(3)
		saved = run_capture(args.host, port, token, output_directory, args.game_directory, args.record)
	log("saved {} tab screenshots".format(len(saved)))
	return 0


if __name__ == "__main__":
	sys.exit(main())
