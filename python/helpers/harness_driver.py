"""Reusable building blocks for live harness checks: screen waiting, clicking, screenshots and a pass/fail report.

These helpers only talk to the harness, so they work against a local `runClient` and against the container started by
`container_harness`.
"""

import json
import struct
import time
import zlib
from pathlib import Path

if __package__:
	from ..client.harness_client import ACTION_WAIT_MILLIS, require_success
	from ..client.testkit_harness.ttypes import MousePosition
else:
	from harness_client import ACTION_WAIT_MILLIS, require_success
	from testkit_harness.ttypes import MousePosition


KEY_BACKSPACE = 259
KEY_ENTER = 257
KEY_ESCAPE = 256
KEY_E = 69
KEY_T = 84
MAIN_MENU_SCREEN = "MainMenuScreen"
PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"
MINIMUM_GUI_WIDTH = 320
MINIMUM_GUI_HEIGHT = 240


def log(message):
	print("[{}] {}".format(time.strftime("%H:%M:%S"), message), flush=True)


def png_size(data):
	"""(width, height) of PNG bytes; raises ValueError when the bytes are not a PNG."""
	data = bytes(data)
	if len(data) < 24 or data[:8] != PNG_SIGNATURE:
		raise ValueError("Not a PNG image")
	return struct.unpack(">II", data[16:24])


def png_has_content(data, minimum_distinct_values=16):
	"""True when the image data holds more than a flat colour; a blank frame has only a handful of byte values."""
	data = bytes(data)
	png_size(data)
	compressed = bytearray()
	offset = 8
	while offset + 8 <= len(data):
		length, kind = struct.unpack(">I4s", data[offset:offset + 8])
		if kind == b"IDAT":
			compressed += data[offset + 8:offset + 8 + length]
		offset += 12 + length
	return len(set(zlib.decompress(bytes(compressed)))) >= minimum_distinct_values


def expected_gui_scale(width, height, setting=0):
	"""Minecraft 1.14.4's GUI scale for a framebuffer size; a setting of 0 means automatic (the largest that fits)."""
	maximum = 1
	while width // (maximum + 1) >= MINIMUM_GUI_WIDTH and height // (maximum + 1) >= MINIMUM_GUI_HEIGHT:
		maximum += 1
	return maximum if setting == 0 else min(setting, maximum)


def expected_gui_size(width, height, setting=0):
	"""GUI-scaled (width, height) for a framebuffer size."""
	scale = expected_gui_scale(width, height, setting)
	return -(-width // scale), -(-height // scale)


def gui_to_pixel(x, y, window, setting=0):
	"""Convert GUI-scaled coordinates to window pixels (what the operating system pointer uses)."""
	gui_width, gui_height = expected_gui_size(window[0], window[1], setting)
	return x * window[0] / gui_width, y * window[1] / gui_height


def validate_artifacts(directory, required=()):
	"""Check the files a run left in `directory`; returns a list of `{"path", "ok", "detail"}` dictionaries.

	Every PNG must have a valid header, every MP4 an `ftyp` box, every JSON file must parse and every log must hold
	text. Only the top level is scanned, so the game's own folder (saves, resource packs) is left alone. Each path in
	`required` (relative, with forward slashes) must exist and not be empty.
	"""
	directory = Path(directory)
	results = []

	def record(path, ok, detail=""):
		results.append({"path": path, "ok": bool(ok), "detail": str(detail)})

	for path in sorted(directory.iterdir()):
		if not path.is_file():
			continue
		suffix = path.suffix.lower()
		if suffix not in (".png", ".mp4", ".json", ".log"):
			continue
		data = path.read_bytes()
		if suffix == ".png":
			try:
				record(path.name, True, "{}x{}".format(*png_size(data)))
			except ValueError as error:
				record(path.name, False, error)
		elif suffix == ".mp4":
			record(path.name, len(data) >= 12 and data[4:8] == b"ftyp", "{} bytes".format(len(data)))
		elif suffix == ".json":
			try:
				json.loads(data.decode("utf-8"))
				record(path.name, True, "{} bytes".format(len(data)))
			except ValueError as error:
				record(path.name, False, error)
		else:
			record(path.name, len(data) > 0, "{} bytes".format(len(data)))

	scanned = {result["path"] for result in results}
	for relative in required:
		if relative in scanned:
			continue
		path = directory.joinpath(*relative.split("/"))
		size = path.stat().st_size if path.is_file() else None
		record(relative, size is not None and size > 0, "missing" if size is None else "{} bytes".format(size))
	return results


def clickable_buttons(screen):
	"""Clickable buttons of a screen in reading order (top to bottom, then left to right)."""
	found = [element for element in screen.elements
			if element.bounds is not None and element.clickable and element.className.endswith(".Button")]
	return sorted(found, key=lambda element: (element.bounds.startY, element.bounds.startX))


def clickable_widgets(screen):
	return [element for element in screen.elements if element.bounds is not None and element.clickable]


def text_fields(screen):
	return [element for element in screen.elements
			if element.bounds is not None and element.className.endswith("TextFieldWidget")]


def element_center(element):
	bounds = element.bounds
	return (bounds.startX + bounds.endX) / 2.0, (bounds.startY + bounds.endY) / 2.0


def describe_screen(screen):
	"""A JSON-friendly summary of a `ScreenInfo`, for reports and for working out what a screen offers."""
	elements = []
	for element in screen.elements:
		entry = {"class": element.className.rsplit(".", 1)[-1], "clickable": bool(element.clickable)}
		if element.bounds is not None:
			entry["bounds"] = [element.bounds.startX, element.bounds.startY, element.bounds.endX, element.bounds.endY]
		content = element.content
		if content is not None:
			if content.text is not None:
				entry["text"] = content.text
			if content.entries is not None:
				entry["entries"] = [{"id": item.id, "label": item.label, "selected": item.selected}
						for item in content.entries]
		elements.append(entry)
	return {"screen": screen.screen, "elements": elements}


class CheckReport:
	"""Collects named checks, prints each result as it happens, and saves them as `report.json`."""

	def __init__(self, name, output_directory):
		self.name = name
		self.output_directory = Path(output_directory)
		self.results = []
		self.notes = {}
		self.started = time.time()

	def check(self, description, condition, detail=""):
		passed = bool(condition)
		self.results.append({"check": description, "passed": passed, "detail": str(detail)})
		log("{} {}{}".format("PASS" if passed else "FAIL", description, " ({})".format(detail) if detail != "" else ""))
		return passed

	def note(self, key, value):
		self.notes[key] = value

	def fail_with_exception(self, description, error):
		self.check(description, False, "{}: {}".format(type(error).__name__, error))

	@property
	def ok(self):
		return bool(self.results) and all(result["passed"] for result in self.results)

	def save(self):
		path = self.output_directory / "report.json"
		path.write_text(json.dumps({"name": self.name, "ok": self.ok, "seconds": round(time.time() - self.started, 1),
				"notes": self.notes, "results": self.results}, indent=2), encoding="utf-8")
		failed = [result for result in self.results if not result["passed"]]
		log("{}: {} checks, {} failed; report {}".format(self.name, len(self.results), len(failed), path))
		return path


class HarnessDriver:
	"""Drives one connected `HarnessClient`: navigate screens, click, type, and save screenshots."""

	def __init__(self, harness, output_directory, pause=1.0):
		self.harness = harness
		self.output_directory = Path(output_directory)
		self.pause = pause
		self.screenshot_count = 0

	def screen_name(self):
		return self.harness.getScreen().screen

	def wait_for_screen(self, names, timeout=60, prefix=False):
		"""Wait until the active screen's class name is one of `names` (or starts with `names` when `prefix`)."""
		if isinstance(names, str):
			names = (names,)
		names = tuple(names)
		deadline = time.time() + timeout
		screen = None
		while time.time() < deadline:
			screen = self.harness.getScreen()
			if (screen.screen.startswith(names) if prefix else screen.screen in names):
				return screen
			time.sleep(0.5)
		raise TimeoutError("Never reached {}; the screen is {!r}".format(names, None if screen is None else screen.screen))

	def move_to(self, x, y):
		require_success(self.harness.setMousePosition(x, y, ACTION_WAIT_MILLIS), "setMousePosition")
		time.sleep(0.2)

	def click_at(self, x, y, button=0):
		self.move_to(x, y)
		return self.click(x, y, button)

	def click(self, x, y, button=0):
		"""Click where the pointer already is, which has to be (x, y); returns the `MouseButtonResult`."""
		result = self.harness.clickMouseButton(button, MousePosition(x=x, y=y), ACTION_WAIT_MILLIS)
		payload = require_success(result, "clickMouseButton")
		time.sleep(self.pause)
		return payload.mouseButton

	def click_element(self, element, button=0):
		return self.click_at(*element_center(element), button=button)

	def click_button(self, index, screen=None):
		"""Click the `index`-th clickable button in reading order and return the button's bounds."""
		screen = self.harness.getScreen() if screen is None else screen
		buttons = clickable_buttons(screen)
		self.click_element(buttons[index])
		return buttons[index].bounds

	def press(self, key, modifiers=0):
		require_success(self.harness.clickKey(key, modifiers, ACTION_WAIT_MILLIS), "clickKey")
		time.sleep(0.4)

	def type_text(self, text):
		require_success(self.harness.typeText(text, ACTION_WAIT_MILLIS), "typeText")
		time.sleep(0.4)

	def screenshot(self, image_name, region=None):
		"""Save a screenshot (or a region of it) as `<output>/<n>_<image_name>.png` and return (path, bytes)."""
		self.screenshot_count += 1
		path = self.output_directory / "{:02d}_{}.png".format(self.screenshot_count, image_name)
		if region is None:
			data = bytes(self.harness.takeScreenshot())
		else:
			data = bytes(self.harness.takeScreenshotRegion(*region))
		path.write_bytes(data)
		log("saved {}".format(path))
		return path, data

	def screenshot_size(self):
		"""Size of a screenshot without saving it."""
		return png_size(bytes(self.harness.takeScreenshot()))

	def dump_screen(self, name):
		"""Save the element tree of the active screen as `<name>.json`; handy for discovering what a screen offers."""
		path = self.output_directory / "{}.json".format(name)
		path.write_text(json.dumps(describe_screen(self.harness.getScreen()), indent=2), encoding="utf-8")
		return path
