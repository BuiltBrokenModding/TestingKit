#!/usr/bin/env python3
"""Start Minecraft through the harness, enter a peaceful Superflat creative world, and screenshot every creative tab.

The script starts `runClient` (unless --attach is given), creates the world named "creative tab test" when it does
not exist yet (Superflat, creative) or opens it when it does, then uses chat commands to force day, peaceful
difficulty, no daylight cycle and no weather change. It opens the creative inventory and saves one PNG per tab into
a timestamped directory under `.tests`.

All input goes through the harness, so no operating system mouse or keyboard input is used. Pass --attach to reuse a
client that is already running; its launch token must then be in TESTKIT_HARNESS_TOKEN.
"""

import argparse
import os
import sys
import time
from pathlib import Path

# Allow this repository example to run directly from a checkout.
SOURCE_ROOT = Path(__file__).resolve().parents[3]
sys.path[:0] = [str(SOURCE_ROOT / 'src' / 'main' / 'python'), str(SOURCE_ROOT / 'src' / 'generated' / 'python'),
		str(SOURCE_ROOT / 'src' / 'test' / 'python')]

from harness_client import HarnessClient
from compose_recording import compose
from harness_test_utils import DEFAULT_CLIENT_PORT, create_test_output_directory, start_client
from recording_session import RecordingSession, Win32Api, wait_for_window
from testkit_harness.ttypes import MousePosition


DEFAULT_HOST = "127.0.0.1"
DEFAULT_TEST_NAME = "creative_tab_test"
DEFAULT_GAME_DIRECTORY = SOURCE_ROOT / ".tests" / "client"
WORLD_NAME = "creative tab test"

# GLFW key codes
KEY_BACKSPACE = 259
KEY_ENTER = 257
KEY_ESCAPE = 256
KEY_E = 69
KEY_T = 84

# Create World screen: Game Mode cycles Survival, Hardcore, Creative; World Type cycles Default, Superflat, ...
GAME_MODE_CLICKS = 2
WORLD_TYPE_CLICKS = 1
WORLD_NAME_MAX_LENGTH = 32

# Run in this order: force the state first, then freeze it.
GAME_RULE_COMMANDS = (
	"/gamemode creative",
	"/difficulty peaceful",
	"/time set day",
	"/gamerule doDaylightCycle false",
	"/weather clear",
	"/gamerule doWeatherCycle false",
)

# (slot index in the creative screen, file name). Slots 0-5 are the top row, 6-11 the bottom row.
CREATIVE_TABS = (
	(0, "building_blocks"),
	(1, "decorations"),
	(2, "redstone"),
	(3, "transportation"),
	(4, "saved_hotbars"),
	(5, "search"),
	(6, "miscellaneous"),
	(7, "foodstuffs"),
	(8, "tools"),
	(9, "combat"),
	(10, "brewing"),
	(11, "survival_inventory"),
)

# Creative inventory background size and tab size in GUI-scaled pixels.
CREATIVE_GUI_WIDTH = 195
CREATIVE_GUI_HEIGHT = 136
TAB_WIDTH = 28
TAB_HEIGHT = 32
TABS_PER_ROW = 6
# Saved hotbars, search and the survival inventory sit against the right edge of the inventory.
RIGHT_ALIGNED_SLOTS = (4, 5, 11)
# The search box is drawn this far from the inventory's top-left corner.
SEARCH_FIELD_OFFSET = (82, 6)
# A point inside the first row of the world list.
WORLD_LIST_FIRST_ROW_Y = 66
NEUTRAL_MOUSE_POSITION = (2.0, 2.0)


def world_exists(game_directory, world_name):
	"""True when `saves/<world_name>/level.dat` exists under the game directory."""
	return (Path(game_directory) / "saves" / world_name / "level.dat").is_file()


def with_option(options_text, key, value):
	"""Return options.txt text with `key:value` set, replacing an existing line for the key or appending one."""
	lines = options_text.splitlines()
	replaced = False
	for index, line in enumerate(lines):
		if line.startswith(key + ":"):
			lines[index] = "{}:{}".format(key, value)
			replaced = True
	if not replaced:
		lines.append("{}:{}".format(key, value))
	return "\n".join(lines) + "\n"


def clickable_buttons(screen):
	"""Clickable buttons of a screen in reading order (top to bottom, then left to right)."""
	found = [element for element in screen.elements
			if element.bounds is not None and element.clickable and element.className.endswith(".Button")]
	return sorted(found, key=lambda element: (element.bounds.startY, element.bounds.startX))


def text_fields(screen):
	return [element for element in screen.elements
			if element.bounds is not None and element.className.endswith("TextFieldWidget")]


def element_center(element):
	bounds = element.bounds
	return (bounds.startX + bounds.endX) / 2.0, (bounds.startY + bounds.endY) / 2.0


def creative_tab_center(gui_left, gui_top, slot):
	"""Centre of a creative tab, in GUI-scaled pixels, for the inventory whose top-left corner is given."""
	if type(slot) is not int or slot < 0 or slot >= 2 * TABS_PER_ROW:
		raise ValueError("Creative tab slot must be between 0 and {}".format(2 * TABS_PER_ROW - 1))
	column = slot % TABS_PER_ROW
	if slot in RIGHT_ALIGNED_SLOTS:
		offset_x = CREATIVE_GUI_WIDTH - TAB_WIDTH * (TABS_PER_ROW - column) + 2
	else:
		offset_x = TAB_WIDTH * column + column
	offset_y = -TAB_HEIGHT if slot < TABS_PER_ROW else CREATIVE_GUI_HEIGHT
	return gui_left + offset_x + TAB_WIDTH // 2, gui_top + offset_y + TAB_HEIGHT // 2


def gui_origin_from_search_field(search_field):
	"""Top-left corner of the creative inventory, derived from where its search box is placed."""
	bounds = search_field.bounds
	return bounds.startX - SEARCH_FIELD_OFFSET[0], bounds.startY - SEARCH_FIELD_OFFSET[1]


def log(message):
	print("[{}] {}".format(time.strftime("%H:%M:%S"), message), flush=True)


class CreativeTabCapture:
	"""Drives one connected harness client through the world setup and the tab screenshots."""

	def __init__(self, harness, output_directory, game_directory, pause=1.0):
		self.harness = harness
		self.output_directory = Path(output_directory)
		self.game_directory = Path(game_directory)
		self.pause = pause

	def wait_for_screen(self, names, timeout=120, prefix=False):
		deadline = time.time() + timeout
		screen = None
		while time.time() < deadline:
			screen = self.harness.getScreen()
			if (screen.screen.startswith(names) if prefix else screen.screen in names):
				return screen
			time.sleep(0.5)
		raise TimeoutError("Never reached {}; the screen is {!r}".format(names, None if screen is None else screen.screen))

	def click_at(self, x, y):
		self.harness.setMousePosition(x, y)
		time.sleep(0.3)
		self.harness.clickMouseButton(0, MousePosition(x=x, y=y))
		time.sleep(self.pause)

	def click_element(self, element):
		self.click_at(*element_center(element))

	def screenshot(self, image_name):
		path = self.output_directory / image_name
		path.write_bytes(bytes(self.harness.takeScreenshot()))
		log("saved {}".format(path))
		return path

	def open_world_screen(self):
		screen = self.harness.getScreen()
		if screen.screen != "MainMenuScreen":
			raise RuntimeError("Expected the main menu, found {!r}".format(screen.screen))
		self.click_element(clickable_buttons(screen)[0])
		return self.wait_for_screen(("WorldSelectionScreen",), timeout=30)

	def create_world(self, selection_screen):
		buttons = clickable_buttons(selection_screen)
		self.click_element(buttons[0])
		screen = self.wait_for_screen(("CreateWorldScreen",), timeout=30)

		name_field = text_fields(screen)[0]
		self.click_element(name_field)
		for _ in range(WORLD_NAME_MAX_LENGTH):
			self.harness.clickKey(KEY_BACKSPACE, 0)
		self.harness.typeText(WORLD_NAME)
		time.sleep(0.3)

		buttons = clickable_buttons(screen)
		game_mode, more_options = buttons[0], buttons[1]
		for _ in range(GAME_MODE_CLICKS):
			self.click_element(game_mode)
		self.click_element(more_options)

		options_screen = self.harness.getScreen()
		top_row = clickable_buttons(options_screen)
		first_y = top_row[0].bounds.startY
		world_type = max((b for b in top_row if b.bounds.startY == first_y), key=lambda b: b.bounds.startX)
		for _ in range(WORLD_TYPE_CLICKS):
			self.click_element(world_type)
		self.screenshot("world_options.png")

		create = self.bottom_left_button(self.harness.getScreen())
		self.click_element(create)

	def play_existing_world(self, selection_screen):
		search = text_fields(selection_screen)[0]
		self.click_element(search)
		self.harness.typeText(WORLD_NAME)
		time.sleep(0.5)
		# With no world selected the Play button is disabled, so the top-most clickable button is Create New World.
		# Play Selected World sits to its left in the same row, and the middle of the screen is 4 pixels to its left.
		create = clickable_buttons(self.harness.getScreen())[0]
		self.click_at(create.bounds.startX - 4, WORLD_LIST_FIRST_ROW_Y)
		row = [b for b in clickable_buttons(self.harness.getScreen()) if b.bounds.startY == create.bounds.startY]
		play = row[0]
		if play.bounds.startX >= create.bounds.startX:
			raise RuntimeError("Could not select the existing world")
		self.click_element(play)

	@staticmethod
	def bottom_left_button(screen):
		buttons = clickable_buttons(screen)
		if not buttons:
			raise RuntimeError("Screen {!r} has no clickable buttons".format(screen.screen))
		bottom = max(button.bounds.startY for button in buttons)
		return min((b for b in buttons if b.bounds.startY == bottom), key=lambda b: b.bounds.startX)

	def enter_world(self):
		selection = self.open_world_screen()
		if world_exists(self.game_directory, WORLD_NAME):
			log("world {!r} exists; opening it".format(WORLD_NAME))
			self.play_existing_world(selection)
		else:
			log("world {!r} is missing; creating it".format(WORLD_NAME))
			self.create_world(selection)
		self.wait_for_screen(("",), timeout=300)
		log("entered the world")
		time.sleep(8)

	def run_command(self, command):
		log("command {}".format(command))
		self.harness.clickKey(KEY_T, 0)
		time.sleep(0.5)
		self.harness.typeText(command)
		time.sleep(0.3)
		self.harness.clickKey(KEY_ENTER, 0)
		time.sleep(0.7)

	def prepare_world(self):
		for command in GAME_RULE_COMMANDS:
			self.run_command(command)
		self.screenshot("00_command_feedback.png")
		# Let the chat messages fade so they stay out of the screenshots.
		time.sleep(12)
		self.screenshot("00_world.png")

	def capture_tabs(self):
		self.harness.clickKey(KEY_E, 0)
		screen = self.wait_for_screen(("CreativeScreen",), timeout=30)
		fields = text_fields(screen)
		if not fields:
			raise RuntimeError("The creative screen has no search field to measure the inventory from")
		gui_left, gui_top = gui_origin_from_search_field(fields[0])
		saved = []
		for slot, name in CREATIVE_TABS:
			x, y = creative_tab_center(gui_left, gui_top, slot)
			self.click_at(x, y)
			self.harness.setMousePosition(*NEUTRAL_MOUSE_POSITION)
			time.sleep(0.5)
			saved.append(self.screenshot("{:02d}_{}.png".format(slot + 1, name)))
		self.harness.clickKey(KEY_ESCAPE, 0)
		return saved

	def run(self):
		self.harness.setWindowFocus(True)
		self.enter_world()
		self.prepare_world()
		return self.capture_tabs()


def wait_until_ready(host, port, token, timeout=600):
	deadline = time.time() + timeout
	while True:
		try:
			with HarnessClient(host, port, token) as probe:
				if probe.isReady():
					return
		except Exception:
			pass
		if time.time() > deadline:
			raise TimeoutError("The harness never became ready")
		time.sleep(2)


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

	client = None
	options_file = args.game_directory / "options.txt"
	original_options = None
	if args.attach:
		token = os.environ.get("TESTKIT_HARNESS_TOKEN")
		if token is None or not token.strip():
			parser.error("TESTKIT_HARNESS_TOKEN is not set or is empty")
		port = args.port
		output_directory = create_test_output_directory(args.test_name)
	else:
		# The tutorial hint would otherwise cover every screenshot; the original options are restored afterwards.
		original_options = options_file.read_text(encoding="utf-8") if options_file.is_file() else None
		options_file.parent.mkdir(parents=True, exist_ok=True)
		options_file.write_text(with_option(original_options or "", "tutorialStep", "none"), encoding="utf-8")
		client = start_client(args.test_name, port=args.port)
		token, port, output_directory = client.token, client.port, client.output_directory
	log("screenshots go to {}".format(output_directory))
	try:
		wait_until_ready(args.host, port, token)
		time.sleep(3)
		saved = run_capture(args.host, port, token, output_directory, args.game_directory, args.record)
	finally:
		if client is not None and not args.keep_running:
			client.stop()
			if original_options is None:
				options_file.unlink(missing_ok=True)
			else:
				options_file.write_text(original_options, encoding="utf-8")
	log("saved {} tab screenshots".format(len(saved)))
	return 0


if __name__ == "__main__":
	sys.exit(main())
