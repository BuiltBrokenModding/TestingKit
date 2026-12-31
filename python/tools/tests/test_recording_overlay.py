import re
import sys
import unittest
from pathlib import Path

from recording_overlay import OverlayLayout, auto_gui_scale, build_overlay_ass, format_ass_time, harness_mouse_events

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
            "error": "HarnessFailure: no client", "duration_ms": 1.0,
        }]

        _, dialogues = self.build(actions=actions)

        text = active_text(dialogues, "Actions", 3.5)
        self.assertIn("ERROR", text)
        self.assertIn("HarnessFailure", text)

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


class OffsetGameWindowTest(unittest.TestCase):
    def test_harness_cursor_is_placed_inside_a_window_that_is_smaller_than_the_video(self):
        actions = [{"t": 1.0, "method": "setMousePosition", "args": [50.0, 100.0]}]

        events = harness_mouse_events(actions, 800, 600, 2, origin=(240, 60))

        self.assertEqual((340.0, 260.0), (events[0]["x"], events[0]["y"]))

    def test_overlay_draws_the_cursor_relative_to_the_game_region(self):
        actions = [{"t": START + 1.0, "method": "setMousePosition", "args": [50.0, 100.0]}]

        script = build_overlay_ass(OverlayLayout(1280, 720), START, [], actions, 3.0, 2,
            game_region=(240, 60, 800, 600))

        self.assertIn("\\pos(340,260)", script)


def section(phase, seconds, identifier, title="", failed=False):
    record = {"t": START + seconds, "type": "section", "phase": phase, "id": identifier, "title": title}
    if phase == "end":
        record["failed"] = failed
    return record


def call(seconds, method):
    return {"t": START + seconds, "type": "thrift", "method": method, "args": []}


class SectionOverlayTest(unittest.TestCase):
    def setUp(self):
        self.layout = OverlayLayout(1280, 720, right_panel_width=480, bottom_panel_height=160)

    def build(self, actions, duration=10.0):
        return parse_dialogues(build_overlay_ass(self.layout, START, [], actions, duration))

    def test_nested_sections_indent_their_lines_and_calls(self):
        actions = [
            section("start", 1.0, "a", "World Setup"),
            section("start", 2.0, "b", "Open inventory"),
            call(3.0, "clickKey"),
            section("end", 4.0, "b", "Open inventory"),
            section("end", 5.0, "a", "World Setup"),
        ]

        lines = active_text(self.build(actions), "Actions", 6.0).split("\\N")

        self.assertIn("Start: World Setup", lines[0])
        self.assertNotIn("\\h", lines[0].split("}", 1)[1].split("Start")[0])
        self.assertIn("\\h\\hStart: Open inventory", lines[1])
        self.assertTrue(any("\\h\\h\\h\\h" in line and "clickKey" in line for line in lines))
        self.assertIn("\\h\\hEnd: Open inventory", lines[-2])
        self.assertIn("End: World Setup", lines[-1])

    def test_the_current_section_path_is_pinned_above_the_calls(self):
        actions = [
            section("start", 1.0, "a", "World Setup"),
            section("start", 2.0, "b", "Open inventory"),
            section("end", 4.0, "b", "Open inventory"),
            section("end", 5.0, "a", "World Setup"),
        ]

        dialogues = self.build(actions)

        self.assertIn("World Setup > Open inventory", active_text(dialogues, "Section", 3.0))
        self.assertNotIn("Open inventory", active_text(dialogues, "Section", 4.5))
        self.assertEqual([], active(dialogues, "Section", 6.0))
        self.assertLess(position(active_text(dialogues, "Section", 3.0))[1],
                        position(active_text(dialogues, "Actions", 3.0))[1])

    def test_failed_section_says_so(self):
        actions = [section("start", 1.0, "a", "Setup"), section("end", 2.0, "a", "Setup", failed=True)]

        self.assertIn("End: Setup (failed)", active_text(self.build(actions), "Actions", 3.0))

    def test_section_started_before_the_video_is_shown_from_the_first_frame(self):
        actions = [section("start", -5.0, "a", "Setup"), section("end", 2.0, "a", "Setup")]

        dialogues = self.build(actions)

        self.assertIn("Start: Setup", active_text(dialogues, "Actions", 0.0))
        self.assertIn("Setup", active_text(dialogues, "Section", 1.0))

    def test_section_finished_before_the_video_is_not_shown(self):
        actions = [section("start", -5.0, "a", "Old"), section("end", -4.0, "a", "Old"), call(1.0, "isReady")]

        dialogues = self.build(actions)

        self.assertFalse(any("Old" in item["text"] for item in dialogues))

    def test_section_without_an_end_stays_pinned_until_the_video_ends(self):
        dialogues = self.build([section("start", 1.0, "a", "Setup")])

        self.assertIn("Setup", active_text(dialogues, "Section", 9.9))

    def test_titles_cannot_inject_ass_tags(self):
        dialogues = self.build([section("start", 1.0, "a", "{\\b1}x")])

        self.assertFalse(any("\\b1" in item["text"] for item in dialogues))

    def test_a_log_without_annotations_has_no_section_line(self):
        dialogues = self.build([call(1.0, "isReady")])

        self.assertEqual([], [item for item in dialogues if item["style"] in ("Section", "Highlight")])


class HighlightOverlayTest(unittest.TestCase):
    def setUp(self):
        self.layout = OverlayLayout(1280, 720, right_panel_width=480, bottom_panel_height=160)

    def build(self, boxes=((10, 20, 26, 36),), label="Output", start=1.0, end=3.0, gui_scale=2, region=None):
        actions = [{"t": START + start, "type": "highlight", "phase": "start", "id": "h", "label": label,
                    "boxes": [list(box) for box in boxes]}]
        if end is not None:
            actions.append({"t": START + end, "type": "highlight", "phase": "end", "id": "h"})
        return parse_dialogues(build_overlay_ass(self.layout, START, [], actions, 10.0, gui_scale, region))

    def shapes(self, dialogues, seconds=2.0):
        return [item["text"] for item in active(dialogues, "Highlight", seconds) if "\\p1" in item["text"]]

    def test_box_is_scaled_from_gui_units_to_video_pixels(self):
        for scale, corner, size in ((2, (20, 40), "32"), (3, (30, 60), "48")):
            with self.subTest(scale=scale):
                shape = self.shapes(self.build(gui_scale=scale))[0]

                self.assertEqual(corner, position(shape))
                width = 1280 / -(-1280 // scale) * 16
                self.assertIn("l {} 0".format(round(width)), shape)

    def test_box_follows_an_offset_game_window(self):
        dialogues = self.build(region=(240, 60, 800, 600))

        self.assertEqual((260, 100), position(self.shapes(dialogues)[0]))

    def test_box_shows_only_between_its_start_and_end(self):
        dialogues = self.build()

        self.assertEqual([], self.shapes(dialogues, 0.9))
        self.assertEqual(1, len(self.shapes(dialogues, 2.9)))
        self.assertEqual([], self.shapes(dialogues, 3.1))

    def test_box_without_an_end_lasts_to_the_end_of_the_video(self):
        self.assertEqual(1, len(self.shapes(self.build(end=None), 9.9)))

    def test_box_started_before_the_video_is_shown_from_the_first_frame(self):
        self.assertEqual(1, len(self.shapes(self.build(start=-2.0), 0.0)))

    def test_label_is_drawn_once_above_the_first_box(self):
        dialogues = self.build(boxes=((10, 50, 26, 66), (40, 50, 56, 66)))

        labels = [item["text"] for item in active(dialogues, "Highlight", 2.0) if "\\p1" not in item["text"]]

        self.assertEqual(2, len(self.shapes(dialogues)))
        self.assertEqual(1, len(labels))
        self.assertIn("Output", labels[0])
        self.assertLess(position(labels[0])[1], 100)

    def test_boxes_are_kept_inside_the_video(self):
        shape = self.shapes(self.build(boxes=((-10, -10, 5000, 5000),), label=None))[0]

        self.assertEqual((0, 0), position(shape))
        self.assertIn("l 1279 0 l 1279 719", shape)


class GuiScaleTest(unittest.TestCase):
    def test_auto_scale_is_the_largest_that_keeps_320_by_240_gui_units(self):
        self.assertEqual(2, auto_gui_scale(854, 480))
        self.assertEqual(3, auto_gui_scale(1280, 720))
        self.assertEqual(4, auto_gui_scale(1920, 1080))
        self.assertEqual(6, auto_gui_scale(2560, 1440))

    def test_auto_scale_is_never_below_one(self):
        self.assertEqual(1, auto_gui_scale(200, 100))


class HarnessMouseEventsTest(unittest.TestCase):
    def convert(self, actions, scale=2):
        return harness_mouse_events(actions, 1280, 720, scale)

    def test_set_mouse_position_becomes_a_mouse_move_in_video_pixels(self):
        actions = [{"t": START + 1.0, "method": "setMousePosition", "args": [50.0, 100.0]}]

        events = self.convert(actions)

        self.assertEqual([{"t": START + 1.0, "type": "mouse_move", "x": 100.0, "y": 200.0}], events)

    def test_the_wait_argument_of_set_mouse_position_is_ignored(self):
        actions = [{"t": START + 1.0, "method": "setMousePosition", "args": [50.0, 100.0, 20000]}]

        events = self.convert(actions)

        self.assertEqual([{"t": START + 1.0, "type": "mouse_move", "x": 100.0, "y": 200.0}], events)

    def test_gui_size_rounds_up_so_the_far_edge_maps_to_the_video_edge(self):
        actions = [{"t": 1.0, "method": "setMousePosition", "args": [427.0, 240.0]}]

        events = self.convert(actions, scale=3)

        self.assertAlmostEqual(1280.0, events[0]["x"])
        self.assertAlmostEqual(720.0, events[0]["y"])

    def test_button_events_use_the_last_known_cursor_position(self):
        actions = [
            {"t": 1.0, "method": "setMousePosition", "args": [50.0, 100.0]},
            {"t": 2.0, "method": "sendMouseButtonEvent", "args": [0, 1, None]},
            {"t": 2.2, "method": "sendMouseButtonEvent", "args": [0, 2, None]},
            {"t": 3.0, "method": "sendMouseButtonEvent", "args": [1, 1, "MousePosition(x=50.0, y=100.0)"]},
        ]

        events = self.convert(actions)

        self.assertEqual(
            [("mouse_move", None), ("mouse_down", "left"), ("mouse_up", "left"), ("mouse_down", "right")],
            [(event["type"], event.get("button")) for event in events])
        self.assertEqual((100.0, 200.0), (events[1]["x"], events[1]["y"]))

    def test_click_becomes_a_press_and_a_release(self):
        actions = [
            {"t": 1.0, "method": "setMousePosition", "args": [50.0, 100.0]},
            {"t": 2.0, "method": "clickMouseButton", "args": [0, None], "duration_ms": 40.0},
        ]

        events = self.convert(actions)

        self.assertEqual(
            [(2.0, "mouse_down", "left"), (2.04, "mouse_up", "left")],
            [(event["t"], event["type"], event["button"]) for event in events[1:]])

    def test_a_refused_guarded_click_draws_nothing(self):
        actions = [
            {"t": 1.0, "method": "setMousePosition", "args": [50.0, 100.0]},
            {"t": 2.0, "method": "clickMouseButton", "args": [0, "MousePosition(x=1.0, y=1.0)"],
             "error": "error.input.position_mismatch: the cursor moved"},
        ]

        self.assertEqual(["mouse_move"], [event["type"] for event in self.convert(actions)])

    def test_calls_that_failed_are_ignored(self):
        actions = [{"t": 1.0, "method": "setMousePosition", "args": [50.0, 100.0], "error": "TApplicationException"}]

        self.assertEqual([], self.convert(actions))

    def test_button_events_before_any_position_are_ignored(self):
        actions = [{"t": 1.0, "method": "sendMouseButtonEvent", "args": [0, 1, None]}]

        self.assertEqual([], self.convert(actions))

    def test_other_calls_are_ignored(self):
        actions = [{"t": 1.0, "method": "getScreen", "args": []}]

        self.assertEqual([], self.convert(actions))


class HarnessMouseOverlayTest(unittest.TestCase):
    def setUp(self):
        self.layout = OverlayLayout(1280, 720, right_panel_width=480, bottom_panel_height=160)

    def build(self, inputs=(), actions=(), gui_scale=2):
        ass = build_overlay_ass(self.layout, START, list(inputs), list(actions), 10.0, gui_scale=gui_scale)
        return parse_dialogues(ass)

    def test_harness_cursor_moves_are_drawn_without_any_os_input(self):
        actions = [{"t": START + 1.0, "method": "setMousePosition", "args": [50.0, 100.0]}]

        dialogues = self.build(actions=actions)

        self.assertEqual((100, 200), position(active_text(dialogues, "Cursor", 1.5)))
        self.assertIn("100, 200", active_text(dialogues, "Keys", 1.5))

    def test_harness_click_adds_a_ring_and_lists_the_button(self):
        actions = [
            {"t": START + 1.0, "method": "setMousePosition", "args": [50.0, 100.0]},
            {"t": START + 2.0, "method": "sendMouseButtonEvent", "args": [0, 1, None]},
            {"t": START + 2.5, "method": "sendMouseButtonEvent", "args": [0, 2, None]},
        ]

        dialogues = self.build(actions=actions)

        rings = [item for item in dialogues if item["style"] == "Click"]
        self.assertEqual(1, len(rings))
        self.assertEqual((100, 200), position(rings[0]["text"]))
        self.assertIn("left", active_text(dialogues, "Keys", 2.2))

    def test_harness_calls_are_not_converted_when_no_gui_scale_is_given(self):
        actions = [{"t": START + 1.0, "method": "setMousePosition", "args": [50.0, 100.0]}]

        dialogues = self.build(actions=actions, gui_scale=None)

        self.assertEqual([], active(dialogues, "Cursor", 1.5))

    def test_harness_and_os_input_share_one_timeline(self):
        inputs = [{"t": START + 2.0, "type": "mouse_move", "x": 300, "y": 400}]
        actions = [{"t": START + 1.0, "method": "setMousePosition", "args": [50.0, 100.0]}]

        dialogues = self.build(inputs, actions)

        self.assertEqual((100, 200), position(active_text(dialogues, "Cursor", 1.5)))
        self.assertEqual((300, 400), position(active_text(dialogues, "Cursor", 2.5)))


if __name__ == "__main__":
    unittest.main()
