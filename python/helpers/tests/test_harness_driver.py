import json
import struct
import tempfile
import unittest
import zlib
from pathlib import Path
from types import SimpleNamespace

from harness_driver import (CheckReport, clickable_buttons, clickable_widgets, describe_screen, element_center,
		expected_gui_scale, expected_gui_size, gui_to_pixel, png_has_content, png_size, text_fields, validate_artifacts)


def make_png(width, height, pixel_rows):
	"""A minimal 8-bit grayscale PNG from rows of byte values."""
	def chunk(kind, data):
		body = kind + data
		return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xffffffff)

	raw = b"".join(b"\x00" + bytes(row) for row in pixel_rows)
	header = struct.pack(">IIBBBBB", width, height, 8, 0, 0, 0, 0)
	return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b"")


def element(class_name, bounds=None, clickable=True, content=None):
	box = None if bounds is None else SimpleNamespace(startX=bounds[0], startY=bounds[1], endX=bounds[2], endY=bounds[3])
	return SimpleNamespace(className=class_name, bounds=box, clickable=clickable, content=content)


class GuiScaleTest(unittest.TestCase):

	def test_automatic_scale_matches_known_window_sizes(self):
		self.assertEqual(2, expected_gui_scale(854, 480))
		self.assertEqual(3, expected_gui_scale(1280, 720))
		self.assertEqual(4, expected_gui_scale(1920, 1080))
		self.assertEqual(2, expected_gui_scale(800, 600))

	def test_explicit_setting_is_capped_by_what_fits(self):
		self.assertEqual(1, expected_gui_scale(1280, 720, 1))
		self.assertEqual(3, expected_gui_scale(1280, 720, 5))

	def test_gui_size_rounds_up(self):
		self.assertEqual((427, 240), expected_gui_size(1280, 720))
		self.assertEqual((400, 300), expected_gui_size(800, 600))
		self.assertEqual((854, 480), expected_gui_size(854, 480, 1))
		self.assertEqual((427, 240), expected_gui_size(854, 480, 3))

	def test_gui_to_pixel_uses_the_scaled_size(self):
		x, y = gui_to_pixel(213.5, 120.0, (1280, 720))

		self.assertAlmostEqual(640.0, x, delta=1.0)
		self.assertAlmostEqual(720 / 2, y, delta=1.0)


class PngTest(unittest.TestCase):

	def test_size_is_read_from_the_header(self):
		self.assertEqual((3, 2), png_size(make_png(3, 2, [[0, 1, 2], [3, 4, 5]])))

	def test_non_png_data_is_rejected(self):
		with self.assertRaises(ValueError):
			png_size(b"not an image at all, but long enough to read a header")

	def test_flat_image_has_no_content(self):
		self.assertFalse(png_has_content(make_png(8, 8, [[7] * 8] * 8)))

	def test_varied_image_has_content(self):
		rows = [[(x * 8 + y) * 4 % 256 for x in range(8)] for y in range(8)]

		self.assertTrue(png_has_content(make_png(8, 8, rows)))


class ScreenHelperTest(unittest.TestCase):

	def setUp(self):
		self.screen = SimpleNamespace(screen="Test", elements=[
				element("net.minecraft.client.gui.widget.button.Button", (10, 50, 30, 70)),
				element("net.minecraft.client.gui.widget.button.Button", (10, 20, 30, 40)),
				element("net.minecraft.client.gui.widget.button.Button", (40, 20, 60, 40), clickable=False),
				element("net.minecraft.client.gui.widget.button.ImageButton", (70, 20, 90, 40)),
				element("net.minecraft.client.gui.widget.TextFieldWidget", (0, 0, 20, 10), clickable=False),
				element("net.minecraft.client.gui.screen.Something")])

	def test_buttons_are_clickable_text_buttons_in_reading_order(self):
		buttons = clickable_buttons(self.screen)

		self.assertEqual([(10, 20), (10, 50)], [(b.bounds.startX, b.bounds.startY) for b in buttons])

	def test_widgets_include_image_buttons_but_not_unbounded_elements(self):
		self.assertEqual(3, len(clickable_widgets(self.screen)))

	def test_text_fields_are_found_by_class_name(self):
		self.assertEqual(1, len(text_fields(self.screen)))

	def test_element_center_is_the_middle_of_the_bounds(self):
		self.assertEqual((20.0, 30.0), element_center(element("x", (10, 20, 30, 40))))

	def test_describe_screen_is_json_friendly(self):
		description = describe_screen(self.screen)

		self.assertEqual("Test", description["screen"])
		self.assertEqual("Button", description["elements"][0]["class"])
		json.dumps(description)

	def test_describe_screen_includes_content_that_is_set(self):
		save = SimpleNamespace(id="New World", label="First world", selected=True)
		screen = SimpleNamespace(screen="Test", elements=[
				element("a.TextFieldWidget", content=SimpleNamespace(text="", entries=None)),
				element("a.WorldSelectionList", content=SimpleNamespace(text=None, entries=[save])),
				element("a.WorldSelectionList", content=SimpleNamespace(text=None, entries=[])),
				element("a.Other")])

		elements = describe_screen(screen)["elements"]

		self.assertEqual([
				{"class": "TextFieldWidget", "clickable": True, "text": ""},
				{"class": "WorldSelectionList", "clickable": True,
						"entries": [{"id": "New World", "label": "First world", "selected": True}]},
				{"class": "WorldSelectionList", "clickable": True, "entries": []},
				{"class": "Other", "clickable": True}], elements)


class ValidateArtifactsTest(unittest.TestCase):

	def setUp(self):
		self._directory = tempfile.TemporaryDirectory()
		self.addCleanup(self._directory.cleanup)
		self.root = Path(self._directory.name)

	def results(self, **options):
		return {result["path"]: result for result in validate_artifacts(self.root, **options)}

	def test_valid_files_pass(self):
		(self.root / "a.png").write_bytes(make_png(2, 2, [[0, 1], [2, 3]]))
		(self.root / "v.mp4").write_bytes(b"\x00\x00\x00\x18ftypisom" + b"\x00" * 20)
		(self.root / "container.log").write_text("started", encoding="utf-8")
		(self.root / "report.json").write_text("{}", encoding="utf-8")

		results = self.results()

		self.assertEqual({"a.png", "v.mp4", "container.log", "report.json"}, set(results))
		self.assertTrue(all(result["ok"] for result in results.values()), results)

	def test_broken_files_fail(self):
		(self.root / "bad.png").write_bytes(b"not a png")
		(self.root / "empty.mp4").write_bytes(b"")
		(self.root / "cut.mp4").write_bytes(b"\x00\x00\x00\x18junk")
		(self.root / "container.log").write_text("", encoding="utf-8")
		(self.root / "bad.json").write_text("{", encoding="utf-8")

		results = self.results()

		self.assertFalse(any(result["ok"] for result in results.values()), results)

	def test_required_files_must_exist_and_not_be_empty(self):
		(self.root / "empty.log").write_text("", encoding="utf-8")

		results = self.results(required=("missing.log", "empty.log"))

		self.assertFalse(results["missing.log"]["ok"])
		self.assertFalse(results["empty.log"]["ok"])

	def test_required_files_in_subfolders_use_forward_slashes(self):
		(self.root / "game" / "logs").mkdir(parents=True)
		(self.root / "game" / "logs" / "latest.log").write_text("line", encoding="utf-8")

		results = self.results(required=("game/logs/latest.log",))

		self.assertTrue(results["game/logs/latest.log"]["ok"])

	def test_a_required_file_that_was_already_scanned_is_listed_once(self):
		(self.root / "container.log").write_text("started", encoding="utf-8")

		results = validate_artifacts(self.root, required=("container.log",))

		self.assertEqual(["container.log"], [result["path"] for result in results])

	def test_the_game_folder_is_not_scanned_for_media(self):
		(self.root / "game" / "saves").mkdir(parents=True)
		(self.root / "game" / "saves" / "level.png").write_bytes(b"junk")

		self.assertEqual({}, self.results())


class CheckReportTest(unittest.TestCase):

	def test_report_passes_only_when_every_check_passed(self):
		with tempfile.TemporaryDirectory() as directory:
			report = CheckReport("example", directory)
			self.assertFalse(report.ok)
			report.check("first", True)
			self.assertTrue(report.ok)
			report.check("second", False, "detail")
			self.assertFalse(report.ok)

	def test_report_is_saved_as_json(self):
		with tempfile.TemporaryDirectory() as directory:
			report = CheckReport("example", directory)
			report.check("works", True)
			report.note("key", "value")

			saved = json.loads(report.save().read_text(encoding="utf-8"))

			self.assertEqual(Path(directory) / "report.json", report.save())
			self.assertTrue(saved["ok"])
			self.assertEqual("value", saved["notes"]["key"])
			self.assertEqual("works", saved["results"][0]["check"])

	def test_exception_is_recorded_as_a_failed_check(self):
		with tempfile.TemporaryDirectory() as directory:
			report = CheckReport("example", directory)

			report.fail_with_exception("step", RuntimeError("boom"))

			self.assertFalse(report.ok)
			self.assertIn("RuntimeError: boom", report.results[0]["detail"])


if __name__ == "__main__":
	unittest.main()
