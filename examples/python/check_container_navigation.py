#!/usr/bin/env python3
"""Baby step 2: navigate the main menu items in a container and come back each time.

Clicks Singleplayer, Multiplayer, Mods, Options and the language button. For each one it confirms the active screen
changed, saves a screenshot and the element tree, then goes back once with the Escape key and once with the screen's
bottom-most button (Back, Cancel or Done), confirming the main menu returns both times.

The clicking and confirming is done by the reusable steps in `harness_steps`.
"""

import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "python" / "tools"))

import checkout_paths  # noqa: F401
from container_suite import suite_main
from harness_driver import MAIN_MENU_SCREEN
from harness_steps import HarnessSteps

MENU_ITEMS = ("singleplayer", "multiplayer", "mods", "options", "language")


def check_navigation(container, harness, driver, report):
	steps = HarnessSteps(harness, driver, report)
	steps.wait_for_main_menu()

	for name in MENU_ITEMS:
		for how in ("escape", "button"):
			steps.wait_for_main_menu()
			opened = steps.open_main_menu_item(name)
			if how == "escape":
				driver.screenshot(name)
				driver.dump_screen(name + "_elements")
			if opened.screen != MAIN_MENU_SCREEN:
				steps.return_to_main_menu(how)

	driver.screenshot("back_on_main_menu")


if __name__ == "__main__":
	sys.exit(suite_main("container_navigation", check_navigation))
