#!/usr/bin/env python3
"""Confirm the client behaves at several screen and window sizes, each in a fresh container.

For every size it checks that screenshots match the window, the outside capture matches the virtual display, widgets
stay inside the expected GUI-scaled area, mouse positions round-trip at several points, a region crop has the size of
the widget it covers, and a harness click on Singleplayer lands on the right pixel and opens the world list.

Sizes are `SCREEN` or `SCREEN:WINDOW`, for example `1280x720` or `1280x720:800x600`. The default set covers a small,
a standard and a large display and a window that is smaller than its display.
"""

import argparse
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "python" / "tools"))

import checkout_paths  # noqa: F401
from container_suite import parse_size, run_check
from container_harness import DEFAULT_IMAGE
from harness_client import ACTION_WAIT_MILLIS, require_success
from harness_driver import (KEY_ESCAPE, MAIN_MENU_SCREEN, clickable_buttons, clickable_widgets, element_center,
		expected_gui_scale, expected_gui_size, gui_to_pixel, png_has_content, png_size)

DEFAULT_CONFIGS = (
	((854, 480), None),
	((1280, 720), None),
	((1920, 1080), None),
	((1280, 720), (800, 600)),
)
SINGLEPLAYER_INDEX = 0
MOUSE_TOLERANCE = 0.6


def parse_config(text):
	parts = text.split(":")
	if len(parts) > 2:
		raise argparse.ArgumentTypeError("Expected SCREEN or SCREEN:WINDOW")
	return parse_size(parts[0]), (parse_size(parts[1]) if len(parts) == 2 else None)


def make_check(screen_size, window_size):
	window = window_size or screen_size
	scale = expected_gui_scale(*window)
	gui_width, gui_height = expected_gui_size(*window)

	def check(container, harness, driver, report):
		report.note("expectedGuiScale", scale)
		report.note("expectedGuiSize", [gui_width, gui_height])
		screen = driver.wait_for_screen(MAIN_MENU_SCREEN)

		_, image = driver.screenshot("main_menu")
		report.check("screenshot matches the window {}x{}".format(*window), png_size(image) == window, png_size(image))
		report.check("screenshot is not blank", png_has_content(image))

		x11_path = container.x11_screenshot(container.output_directory / "x11_display.png")
		x11_image = x11_path.read_bytes()
		report.check("X11 capture matches the display {}x{}".format(*screen_size), png_size(x11_image) == screen_size,
				png_size(x11_image))

		widgets = clickable_widgets(screen)
		right = max(widget.bounds.endX for widget in widgets)
		bottom = max(widget.bounds.endY for widget in widgets)
		report.check("widgets fit the {}x{} GUI area (scale {})".format(gui_width, gui_height, scale),
				right <= gui_width and bottom <= gui_height, "extent {}x{}".format(right, bottom))
		centre_x = (min(widget.bounds.startX for widget in widgets) + right) / 2.0
		report.check("menu is centred horizontally", abs(centre_x - gui_width / 2.0) <= 25, "centre {:.1f} of {}".format(
				centre_x, gui_width))

		for fraction_x, fraction_y in ((0.05, 0.05), (0.5, 0.5), (0.95, 0.95), (0.25, 0.75)):
			x, y = gui_width * fraction_x, gui_height * fraction_y
			require_success(harness.setMousePosition(x, y, ACTION_WAIT_MILLIS), "setMousePosition")
			position = harness.getMousePosition()
			report.check("mouse round-trips at {:.0f},{:.0f}".format(x, y),
					abs(position.x - x) <= MOUSE_TOLERANCE and abs(position.y - y) <= MOUSE_TOLERANCE,
					(position.x, position.y))

		button = clickable_buttons(screen)[SINGLEPLAYER_INDEX]
		start_x, start_y = gui_to_pixel(button.bounds.startX, button.bounds.startY, window)
		end_x, end_y = gui_to_pixel(button.bounds.endX, button.bounds.endY, window)
		region = (int(round(start_x)), int(round(start_y)), int(round(end_x)), int(round(end_y)))
		_, crop = driver.screenshot("singleplayer_button", region=region)
		expected = (region[2] - region[0], region[3] - region[1])
		report.check("button region crop is {}x{}".format(*expected), png_size(crop) == expected, png_size(crop))
		report.check("button region crop is not blank", png_has_content(crop, 8))

		result = driver.click_element(button)
		clicked = (result.position.x, result.position.y)
		centre = element_center(button)
		report.check("click lands on the button centre", abs(clicked[0] - centre[0]) <= 1 and abs(clicked[1] - centre[1]) <= 1,
				clicked)
		opened = driver.wait_for_screen("WorldSelectionScreen", timeout=15)
		report.check("click opens the world list", opened.screen == "WorldSelectionScreen", opened.screen)
		driver.screenshot("world_list")
		driver.press(KEY_ESCAPE)
		driver.wait_for_screen(MAIN_MENU_SCREEN, timeout=15)

	return check


def main(argv=None):
	parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
	parser.add_argument("sizes", nargs="*", type=parse_config, help="SCREEN or SCREEN:WINDOW sizes to test")
	parser.add_argument("--image", default=DEFAULT_IMAGE)
	parser.add_argument("--engine", choices=("podman", "docker"))
	args = parser.parse_args(argv)
	success = True
	for screen_size, window_size in (args.sizes or DEFAULT_CONFIGS):
		name = "container_size_{}x{}".format(*screen_size) + ("_window_{}x{}".format(*window_size) if window_size else "")
		report = run_check(name, make_check(screen_size, window_size), screen=screen_size, window=window_size,
				image=args.image, engine=args.engine)
		success = success and report.ok
	return 0 if success else 1


if __name__ == "__main__":
	sys.exit(main())
