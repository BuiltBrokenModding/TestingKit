#!/usr/bin/env python3
"""Baby step 2: navigate the main menu items in a container and come back each time.

Clicks Singleplayer, Multiplayer, Mods, Options and the language button. For each one it confirms the active screen
changed, saves a screenshot and the element tree, then goes back once with the Escape key and once with the screen's
bottom-most button (Back, Cancel or Done), confirming the main menu returns both times.
"""

import sys
import time

from container_suite import suite_main
from harness_driver import KEY_ESCAPE, MAIN_MENU_SCREEN, clickable_buttons, clickable_widgets

# Reading-order index among the main menu's text buttons: Singleplayer, Multiplayer, Mods, Realms, Options, Quit.
MENU_ITEMS = (
	("singleplayer", "WorldSelectionScreen", "button", 0),
	("multiplayer", "MultiplayerScreen", "button", 1),
	("mods", "GuiModList", "button", 2),
	("options", "OptionsScreen", "button", 4),
	("language", "LanguageScreen", "icon", 0),
)


def menu_target(screen, kind, index):
	"""The clickable element for a menu item: a text button by reading order, or an icon button from the left."""
	if kind == "button":
		return clickable_buttons(screen)[index]
	icons = [element for element in clickable_widgets(screen) if element.className.endswith("ImageButton")]
	return sorted(icons, key=lambda element: element.bounds.startX)[index]


def bottom_button(screen):
	"""The rightmost clickable button of the bottom row; on the screens used here that is Back, Cancel or Done."""
	buttons = clickable_widgets(screen)
	bottom = max(button.bounds.startY for button in buttons)
	return max((button for button in buttons if button.bounds.startY == bottom), key=lambda b: b.bounds.startX)


def check_navigation(container, harness, driver, report):
	screen = driver.wait_for_screen(MAIN_MENU_SCREEN)
	report.check("starts on the main menu", screen.screen == MAIN_MENU_SCREEN)

	for name, expected, kind, index in MENU_ITEMS:
		for how in ("escape", "button"):
			screen = driver.wait_for_screen(MAIN_MENU_SCREEN)
			driver.click_element(menu_target(screen, kind, index))
			try:
				opened = driver.wait_for_screen(expected, timeout=15)
			except TimeoutError:
				opened = harness.getScreen()
			label = "{} ({})".format(name, how)
			report.check("{} opens {}".format(label, expected), opened.screen == expected, opened.screen)
			if how == "escape":
				driver.screenshot(name)
				driver.dump_screen(name + "_elements")
			if opened.screen == MAIN_MENU_SCREEN:
				continue
			if how == "escape":
				driver.press(KEY_ESCAPE)
			else:
				driver.click_element(bottom_button(opened))
			try:
				back = driver.wait_for_screen(MAIN_MENU_SCREEN, timeout=15)
			except TimeoutError:
				back = harness.getScreen()
			report.check("{} returns to the main menu".format(label), back.screen == MAIN_MENU_SCREEN, back.screen)
			if back.screen != MAIN_MENU_SCREEN:
				driver.press(KEY_ESCAPE)
				time.sleep(1)

	driver.screenshot("back_on_main_menu")


if __name__ == "__main__":
	sys.exit(suite_main("container_navigation", check_navigation))
