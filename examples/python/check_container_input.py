#!/usr/bin/env python3
"""Baby step 3: exercise harness mouse and keyboard input in a container, on the menus only (no world needed).

Mouse: moving to the corners and centre, hover highlighting, left click with its reported target, a right click that a
button must ignore, the expected-position guard, and a separate press and release.
Keyboard: a key press that closes a screen, rejected invalid keys and empty text, and typed text appearing in the
world search box (seen as a change in a screenshot of the box).
"""

import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "python" / "tools"))

import checkout_paths  # noqa: F401
from container_suite import suite_main
from harness_driver import (KEY_ESCAPE, MAIN_MENU_SCREEN, clickable_buttons, element_center, expected_gui_size,
		gui_to_pixel, text_fields)
from testkit_harness.ttypes import (InvalidKeyboardInput, KeyAction, MouseButtonAction, MousePosition,
		MousePositionMismatch, MouseTargetType)

SINGLEPLAYER_INDEX = 0
OPTIONS_INDEX = 4
RIGHT_BUTTON = 1
INVALID_KEY = 100000
MOUSE_TOLERANCE = 0.6
SEARCH_TEXT = "zzz"


def button_region(button, window):
	start = gui_to_pixel(button.bounds.startX, button.bounds.startY, window)
	end = gui_to_pixel(button.bounds.endX, button.bounds.endY, window)
	return int(round(start[0])), int(round(start[1])), int(round(end[0])), int(round(end[1]))


def check_mouse(container, harness, driver, report):
	window = container.window
	gui_width, gui_height = expected_gui_size(*window)
	screen = driver.wait_for_screen(MAIN_MENU_SCREEN)

	points = ((0.0, 0.0), (gui_width - 1.0, 0.0), (0.0, gui_height - 1.0), (gui_width - 1.0, gui_height - 1.0),
			(gui_width / 2.0, gui_height / 2.0))
	for x, y in points:
		harness.setMousePosition(x, y)
		position = harness.getMousePosition()
		report.check("move to {:.0f},{:.0f}".format(x, y),
				abs(position.x - x) <= MOUSE_TOLERANCE and abs(position.y - y) <= MOUSE_TOLERANCE, (position.x, position.y))

	singleplayer = clickable_buttons(screen)[SINGLEPLAYER_INDEX]
	region = button_region(singleplayer, window)
	harness.setMousePosition(2.0, 2.0)
	time.sleep(0.5)
	_, plain_a = driver.screenshot("button_plain_a", region=region)
	_, plain_b = driver.screenshot("button_plain_b", region=region)
	driver.move_to(*element_center(singleplayer))
	time.sleep(0.5)
	_, hovered = driver.screenshot("button_hovered", region=region)
	report.check("an unhovered button looks the same twice", plain_a == plain_b)
	report.check("hovering highlights the button", hovered != plain_a)

	centre = element_center(singleplayer)
	result = driver.harness.clickMouseButton(RIGHT_BUTTON, MousePosition(x=centre[0], y=centre[1]))
	time.sleep(1.0)
	report.check("right click is reported at the button", result.target is not None
			and result.target.type == MouseTargetType.SCREEN_ELEMENT, result.target)
	report.check("a button ignores a right click", driver.screen_name() == MAIN_MENU_SCREEN, driver.screen_name())

	try:
		harness.clickMouseButton(0, MousePosition(x=centre[0] + 50.0, y=centre[1]))
		report.check("a click at the wrong expected position is refused", False, "no exception")
	except MousePositionMismatch as mismatch:
		report.check("a click at the wrong expected position is refused", True,
				"actual {:.1f},{:.1f}".format(mismatch.actual.x, mismatch.actual.y))
	report.check("nothing was pressed by the refused click", driver.screen_name() == MAIN_MENU_SCREEN)

	result = harness.clickMouseButton(0, MousePosition(x=centre[0], y=centre[1]))
	report.check("left click target is a screen element", result.target is not None
			and result.target.type == MouseTargetType.SCREEN_ELEMENT and result.target.identifier.endswith("Button"),
			result.target)
	report.check("cursor is not grabbed on a menu", not result.cursorGrabbed)
	opened = driver.wait_for_screen("WorldSelectionScreen", timeout=15)
	report.check("left click opens the world list", opened.screen == "WorldSelectionScreen", opened.screen)
	driver.press(KEY_ESCAPE)
	screen = driver.wait_for_screen(MAIN_MENU_SCREEN, timeout=15)

	options = clickable_buttons(screen)[OPTIONS_INDEX]
	options_centre = element_center(options)
	driver.move_to(*options_centre)
	harness.sendMouseButtonEvent(0, MouseButtonAction.PRESS, MousePosition(x=options_centre[0], y=options_centre[1]))
	time.sleep(0.3)
	harness.sendMouseButtonEvent(0, MouseButtonAction.RELEASE, None)
	time.sleep(1.0)
	report.check("separate press and release opens options", driver.screen_name() == "OptionsScreen", driver.screen_name())
	driver.press(KEY_ESCAPE)
	driver.wait_for_screen(MAIN_MENU_SCREEN, timeout=15)


def check_keyboard(container, harness, driver, report):
	driver.wait_for_screen(MAIN_MENU_SCREEN)
	driver.click_element(clickable_buttons(harness.getScreen())[OPTIONS_INDEX])
	driver.wait_for_screen("OptionsScreen", timeout=15)
	harness.clickKey(KEY_ESCAPE, 0)
	back = driver.wait_for_screen(MAIN_MENU_SCREEN, timeout=15)
	report.check("Escape closes the options screen", back.screen == MAIN_MENU_SCREEN, back.screen)

	harness.sendKeyEvent(KEY_ESCAPE, KeyAction.PRESS, 0)
	harness.sendKeyEvent(KEY_ESCAPE, KeyAction.RELEASE, 0)
	report.check("Escape on the main menu does nothing", driver.screen_name() == MAIN_MENU_SCREEN)

	for description, call in (
			("an out-of-range key is refused", lambda: harness.clickKey(INVALID_KEY, 0)),
			("empty text is refused", lambda: harness.typeText(""))):
		try:
			call()
			report.check(description, False, "no exception")
		except InvalidKeyboardInput as error:
			report.check(description, True, error.reason)

	driver.click_element(clickable_buttons(harness.getScreen())[SINGLEPLAYER_INDEX])
	selection = driver.wait_for_screen("WorldSelectionScreen", timeout=15)
	search = text_fields(selection)[0]
	region = button_region(search, container.window)
	driver.click_element(search)
	time.sleep(0.8)
	harness.setMousePosition(2.0, 2.0)
	time.sleep(0.5)
	_, before = driver.screenshot("search_empty", region=region)
	driver.type_text(SEARCH_TEXT)
	harness.setMousePosition(2.0, 2.0)
	time.sleep(0.8)
	_, typed = driver.screenshot("search_typed", region=region)
	report.check("typed text appears in the search box", typed != before)
	driver.press(KEY_ESCAPE)
	driver.wait_for_screen(MAIN_MENU_SCREEN, timeout=15)


def check_input(container, harness, driver, report):
	check_mouse(container, harness, driver, report)
	check_keyboard(container, harness, driver, report)


if __name__ == "__main__":
	sys.exit(suite_main("container_input", check_input))
