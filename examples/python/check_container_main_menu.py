#!/usr/bin/env python3
"""Baby step 1: start the client in a container and confirm the main menu.

Checks that the harness reports ready, the lifecycle reached MAIN_MENU on the client, every client endpoint is usable,
the active screen is the main menu with its buttons, and that a screenshot is a real image of the game window. It also
captures the virtual display from outside the game (ffmpeg x11grab) so the two views can be compared.
"""

import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "python" / "tools"))

import checkout_paths  # noqa: F401
from container_suite import suite_main
from harness_client import ACTION_WAIT_MILLIS, require_success
from harness_driver import MAIN_MENU_SCREEN, clickable_buttons, png_has_content, png_size

MINIMUM_MAIN_MENU_BUTTONS = 5


def check_main_menu(container, harness, driver, report):
	report.check("isReady is true", harness.isReady())

	status = harness.getStatus()
	report.check("phase is MAIN_MENU", status.phase == "MAIN_MENU", status.phase)
	report.check("side is CLIENT", status.side == "CLIENT", status.side)
	report.check("mod loading did not fail", not status.loadingFailed)

	catalog = harness.getEndpoints()
	report.check("CLIENT environment is active", "CLIENT" in catalog.activeEnvironments, catalog.activeEnvironments)
	unavailable = [endpoint.name for endpoint in catalog.endpoints if not endpoint.available]
	report.check("every endpoint is available", not unavailable, unavailable)

	screen = harness.getScreen()
	driver.dump_screen("main_menu_elements")
	report.check("active screen is the main menu", screen.screen == MAIN_MENU_SCREEN, screen.screen)
	buttons = clickable_buttons(screen)
	report.check("main menu has its buttons", len(buttons) >= MINIMUM_MAIN_MENU_BUTTONS, len(buttons))

	_, image = driver.screenshot("main_menu")
	report.check("screenshot is the window size", png_size(image) == container.window, png_size(image))
	report.check("screenshot is not blank", png_has_content(image))

	_, region = driver.screenshot("main_menu_corner", region=(0, 0, 200, 100))
	report.check("region screenshot has the requested size", png_size(region) == (200, 100), png_size(region))

	x11_path = container.x11_screenshot(container.output_directory / "x11_display.png")
	x11_image = x11_path.read_bytes()
	report.check("X11 capture is the display size", png_size(x11_image) == container.screen, png_size(x11_image))
	report.check("X11 capture is not blank", png_has_content(x11_image))

	require_success(harness.setMousePosition(100.0, 50.0, ACTION_WAIT_MILLIS), "setMousePosition")
	position = harness.getMousePosition()
	report.check("mouse position round-trips", abs(position.x - 100.0) < 1 and abs(position.y - 50.0) < 1,
			(position.x, position.y))


if __name__ == "__main__":
	sys.exit(suite_main("container_main_menu", check_main_menu))
