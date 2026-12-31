#!/usr/bin/env python3
"""Confirm that blocked operating system input is ignored while harness input still works, inside containers.

Real mouse and keyboard events are sent to the virtual display with `xdotool`, which is what an operating system input
device would do. Two containers run the same steps:

* control (`-PtestkitBlockOsInput=false`): the events must reach the game, proving the test method itself works;
* blocked (`-PtestkitBlockOsInput=true`): the game must ignore them, while harness calls keep working.

Each run checks pointer movement, a click on Singleplayer and the Escape key on the options screen.
"""

import argparse
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "python" / "tools"))

import checkout_paths  # noqa: F401
from container_suite import parse_size, run_check
from container_harness import DEFAULT_IMAGE, DEFAULT_SCREEN
from harness_client import ACTION_WAIT_MILLIS, require_success
from harness_driver import KEY_ESCAPE, MAIN_MENU_SCREEN, clickable_buttons, element_center, gui_to_pixel

SINGLEPLAYER_INDEX = 0
OPTIONS_INDEX = 4
START_POSITION = (5.0, 5.0)
POSITION_TOLERANCE = 2.0
SETTLE_SECONDS = 1.5


def near(position, expected, tolerance=POSITION_TOLERANCE):
	return abs(position.x - expected[0]) <= tolerance and abs(position.y - expected[1]) <= tolerance


def make_check(blocked):
	"""The check for a client started with OS input blocked (`blocked`) or not."""

	def check(container, harness, driver, report):
		screen = driver.wait_for_screen(MAIN_MENU_SCREEN)
		singleplayer = element_center(clickable_buttons(screen)[SINGLEPLAYER_INDEX])
		pixel = gui_to_pixel(*singleplayer, container.window)
		require_success(harness.setMousePosition(*START_POSITION, ACTION_WAIT_MILLIS), "setMousePosition")
		time.sleep(0.5)

		container.x11_mouse_move(*pixel)
		time.sleep(SETTLE_SECONDS)
		moved = harness.getMousePosition()
		if blocked:
			report.check("OS pointer move is ignored", near(moved, START_POSITION), (moved.x, moved.y))
		else:
			report.check("OS pointer move reaches the game", near(moved, singleplayer, 3.0),
					"game cursor {:.1f},{:.1f} expected about {:.1f},{:.1f}".format(moved.x, moved.y, *singleplayer))

		container.x11_mouse_click()
		time.sleep(SETTLE_SECONDS)
		after_click = driver.screen_name()
		driver.screenshot("after_os_click")
		if blocked:
			report.check("OS click is ignored", after_click == MAIN_MENU_SCREEN, after_click)
		else:
			report.check("OS click reaches the game", after_click == "WorldSelectionScreen", after_click)
			driver.press(KEY_ESCAPE)
			driver.wait_for_screen(MAIN_MENU_SCREEN, timeout=15)

		# Harness input must work in both modes.
		driver.click_element(clickable_buttons(driver.harness.getScreen())[OPTIONS_INDEX])
		opened = driver.wait_for_screen("OptionsScreen", timeout=15)
		report.check("harness click opens options", opened.screen == "OptionsScreen", opened.screen)

		container.x11_key("Escape")
		time.sleep(SETTLE_SECONDS)
		after_key = driver.screen_name()
		driver.screenshot("after_os_escape")
		if blocked:
			report.check("OS Escape key is ignored", after_key == "OptionsScreen", after_key)
		else:
			report.check("OS Escape key reaches the game", after_key == MAIN_MENU_SCREEN, after_key)

		if after_key == "OptionsScreen":
			driver.press(KEY_ESCAPE)
		back = driver.wait_for_screen(MAIN_MENU_SCREEN, timeout=15)
		report.check("harness Escape key works", back.screen == MAIN_MENU_SCREEN, back.screen)

	return check


def main(argv=None):
	parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
	parser.add_argument("--screen", type=parse_size, default=DEFAULT_SCREEN, metavar="WxH")
	parser.add_argument("--image", default=DEFAULT_IMAGE)
	parser.add_argument("--engine", choices=("podman", "docker"))
	args = parser.parse_args(argv)
	success = True
	for name, blocked in (("container_os_input_control", False), ("container_os_input_blocked", True)):
		report = run_check(name, make_check(blocked), screen=args.screen, block_os_input=blocked, image=args.image,
				engine=args.engine)
		success = success and report.ok
	return 0 if success else 1


if __name__ == "__main__":
	sys.exit(main())
