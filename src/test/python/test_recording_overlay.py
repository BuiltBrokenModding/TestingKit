import re
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from recording_overlay import OverlayLayout, build_overlay_ass, format_ass_time

START = 10.0


def parse_ass_time(text):
    hours, minutes, seconds = text.split(":")
    return int(hours) * 3600 + int(minutes) * 60 + float(seconds)


def parse_dialogues(ass):
    dialogues = []
    for line in ass.splitlines():
        if line.startswith("Dialogue:"):
            fields = line[len("Dialogue:"):].strip().split(",", 9)
            dialogues.append({
                "start": parse_ass_time(fields[1]),
                "end": parse_ass_time(fields[2]),
                "style": fields[3],
                "text": fields[9],
            })
    return dialogues


def active(dialogues, style, seconds):
    return [item for item in dialogues if item["style"] == style and item["start"] <= seconds < item["end"]]


def active_text(dialogues, style, seconds):
    return "\n".join(item["text"] for item in active(dialogues, style, seconds))


def position(text):
    match = re.search(r"\\pos\((-?\d+),(-?\d+)\)", text)
    return int(match.group(1)), int(match.group(2))


class OverlayLayoutTest(unittest.TestCase):
    def test_canvas_adds_a_right_panel_and_a_bottom_strip_around_the_video(self):
        layout = OverlayLayout(1280, 720, right_panel_width=480, bottom_panel_height=160)

        self.assertEqual(1760, layout.canvas_width)
        self.assertEqual(880, layout.canvas_height)
        self.assertEqual("pad=1760:880:0:0:color=black", layout.pad_filter)

    def test_formats_ass_times_as_hours_minutes_and_centiseconds(self):
        self.assertEqual("0:00:01.50", format_ass_time(1.5))
        self.assertEqual("1:02:05.25", format_ass_time(3725.25))
        self.assertEqual("0:00:00.00", format_ass_time(-3.0))


class OverlayAssTest(unittest.TestCase):
    def setUp(self):
        self.layout = OverlayLayout(1280, 720, right_panel_width=480, bottom_panel_height=160)

    def build(self, inputs=(), actions=(), duration=10.0):
        ass = build_overlay_ass(self.layout, START, list(inputs), list(actions), duration)
        return ass, parse_dialogues(ass)

    def test_script_resolution_matches_the_padded_canvas(self):
        ass, _ = self.build()

        self.assertIn("PlayResX: 1760", ass)
        self.assertIn("PlayResY: 880", ass)

    def test_tapped_key_stays_visible_briefly_after_release(self):
        inputs = [
            {"t": START + 1.0, "type": "key_down", "key": "W"},
            {"t": START + 1.05, "type": "key_up", "key": "W"},
        ]

        _, dialogues = self.build(inputs)

        self.assertIn("W", active_text(dialogues, "Keys", 1.3))
        self.assertNotIn("W", active_text(dialogues, "Keys", 1.6))

    def test_held_key_stays_visible_until_released(self):
        inputs = [
            {"t": START + 1.0, "type": "key_down", "key": "Shift"},
            {"t": START + 3.0, "type": "key_up", "key": "Shift"},
        ]

        _, dialogues = self.build(inputs)

        self.assertIn("Shift", active_text(dialogues, "Keys", 2.9))
        self.assertNotIn("Shift", active_text(dialogues, "Keys", 3.5))

    def test_pressed_mouse_button_and_coordinates_are_listed_in_the_bottom_strip(self):
        inputs = [
            {"t": START + 1.0, "type": "mouse_move", "x": 100, "y": 200},
            {"t": START + 2.0, "type": "mouse_down", "button": "left", "x": 100, "y": 200},
            {"t": START + 2.5, "type": "mouse_up", "button": "left", "x": 100, "y": 200},
        ]

        _, dialogues = self.build(inputs)

        text = active_text(dialogues, "Keys", 2.2)
        self.assertIn("left", text)
        self.assertIn("100, 200", text)
        self.assertNotIn("left", active_text(dialogues, "Keys", 3.5))

    def test_bottom_strip_and_right_panel_text_stays_outside_the_video(self):
        inputs = [{"t": START + 1.0, "type": "key_down", "key": "A"}]
        actions = [{"t": START + 1.0, "method": "isReady", "args": [], "result": "True", "duration_ms": 2.0}]

        _, dialogues = self.build(inputs, actions)

        for item in dialogues:
            if item["style"] == "Keys":
                self.assertGreaterEqual(position(item["text"])[1], self.layout.video_height)
            elif item["style"] in ("Actions", "Heading"):
                self.assertGreaterEqual(position(item["text"])[0], self.layout.video_width)

    def test_cursor_follows_mouse_samples_in_video_coordinates(self):
        inputs = [
            {"t": START + 1.0, "type": "mouse_move", "x": 100, "y": 200},
            {"t": START + 2.0, "type": "mouse_move", "x": 300, "y": 400},
        ]

        _, dialogues = self.build(inputs)

        self.assertEqual((100, 200), position(active_text(dialogues, "Cursor", 1.5)))
        self.assertEqual((300, 400), position(active_text(dialogues, "Cursor", 2.5)))
        self.assertEqual([], active(dialogues, "Cursor", 0.5))

    def test_cursor_is_hidden_after_the_mouse_leaves_the_window(self):
        inputs = [
            {"t": START + 1.0, "type": "mouse_move", "x": 100, "y": 200},
            {"t": START + 3.0, "type": "mouse_hidden"},
        ]

        _, dialogues = self.build(inputs)

        self.assertEqual(1, len(active(dialogues, "Cursor", 2.5)))
        self.assertEqual([], active(dialogues, "Cursor", 3.5))

    def test_click_adds_a_ring_at_the_click_position_when_the_button_goes_down(self):
        inputs = [
            {"t": START + 1.0, "type": "mouse_move", "x": 50, "y": 60},
            {"t": START + 2.0, "type": "mouse_down", "button": "left", "x": 50, "y": 60},
        ]

        _, dialogues = self.build(inputs)

        rings = [item for item in dialogues if item["style"] == "Click"]
        self.assertEqual(1, len(rings))
        self.assertAlmostEqual(2.0, rings[0]["start"], places=2)
        self.assertEqual((50, 60), position(rings[0]["text"]))

    def test_cursor_changes_appearance_while_a_button_is_held(self):
        inputs = [
            {"t": START + 1.0, "type": "mouse_move", "x": 50, "y": 60},
            {"t": START + 2.0, "type": "mouse_down", "button": "left", "x": 50, "y": 60},
            {"t": START + 3.0, "type": "mouse_up", "button": "left", "x": 50, "y": 60},
        ]

        _, dialogues = self.build(inputs)

        self.assertNotEqual(active_text(dialogues, "Cursor", 1.5), active_text(dialogues, "Cursor", 2.5))
        self.assertEqual(active_text(dialogues, "Cursor", 1.5), active_text(dialogues, "Cursor", 3.5))

    def test_thrift_call_appears_in_the_right_panel_from_the_time_it_was_made(self):
        actions = [{
            "t": START + 3.0, "method": "setMousePosition", "args": [120.5, 64.0],
            "duration_ms": 12.0,
        }]

        _, dialogues = self.build(actions=actions)

        self.assertNotIn("setMousePosition", active_text(dialogues, "Actions", 2.9))
        text = active_text(dialogues, "Actions", 3.2)
        self.assertIn("setMousePosition(120.5, 64.0)", text)
        self.assertIn("12 ms", text)

    def test_failed_thrift_call_shows_its_error(self):
        actions = [{
            "t": START + 3.0, "method": "takeScreenshot", "args": [],
            "error": "EndpointUnavailable: no client", "duration_ms": 1.0,
        }]

        _, dialogues = self.build(actions=actions)

        text = active_text(dialogues, "Actions", 3.5)
        self.assertIn("ERROR", text)
        self.assertIn("EndpointUnavailable", text)

    def test_right_panel_keeps_only_the_most_recent_calls(self):
        actions = [{"t": START + 0.1 * index, "method": "call{}".format(index), "args": []} for index in range(60)]

        _, dialogues = self.build(actions=actions, duration=20.0)

        text = active_text(dialogues, "Actions", 15.0)
        self.assertIn("call59", text)
        self.assertNotIn("call0(", text)

    def test_override_braces_in_logged_text_cannot_inject_ass_tags(self):
        actions = [{"t": START + 1.0, "method": "m", "args": ["{\\b1}x"]}]

        _, dialogues = self.build(actions=actions)

        text = active_text(dialogues, "Actions", 1.5)
        self.assertNotIn("{\\b1}", text)
        self.assertNotIn("\\b1", text)

    def test_events_before_the_video_started_are_ignored(self):
        inputs = [{"t": START - 5.0, "type": "key_down", "key": "Q"}]

        _, dialogues = self.build(inputs)

        self.assertEqual([], [item for item in dialogues if "Q" in item["text"] and item["style"] == "Keys"])


if __name__ == "__main__":
    unittest.main()
