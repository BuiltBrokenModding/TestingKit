"""Builds the replay overlay (an ASS subtitle script) from logged input events and harness calls.

The recorded video sits in the top-left corner of a larger canvas. Key and mouse state is written in a
strip below it and harness calls in a panel to its right, so no text covers the game. Only the mouse
cursor and click rings are drawn over the video.
"""

import bisect
import json
import math
from dataclasses import dataclass
from pathlib import Path


KEY_MIN_DISPLAY_SECONDS = 0.4
CLICK_RING_SECONDS = 0.45
PANEL_MARGIN = 12
HEADING_HEIGHT = 34
ACTION_LINE_HEIGHT = 22
ACTION_CHARACTER_WIDTH = 9
MIN_SPAN_SECONDS = 0.005
BUTTON_COLOURS = {"left": "&H0080FF&", "right": "&HFF8000&", "middle": "&H00FF00&"}
DEFAULT_BUTTON_COLOUR = "&HFFFFFF&"
CURSOR_SHAPE = "m 0 0 l 0 17 l 4 13 l 8 21 l 11 20 l 7 12 l 12 12"
RING_SHAPE = "m 0 12 b 0 5 5 0 12 0 b 19 0 24 5 24 12 b 24 19 19 24 12 24 b 5 24 0 19 0 12"
MIN_GUI_WIDTH = 320
MIN_GUI_HEIGHT = 240
GLFW_BUTTON_NAMES = {0: "left", 1: "right", 2: "middle"}
THRIFT_PRESS = 1  # MouseButtonAction.PRESS; the action log stores enum arguments as integers


@dataclass(frozen=True)
class OverlayLayout:
	"""Sizes of the recorded video and of the panels added around it."""

	video_width: int
	video_height: int
	right_panel_width: int = 480
	bottom_panel_height: int = 160

	@property
	def canvas_width(self):
		return self.video_width + self.right_panel_width

	@property
	def canvas_height(self):
		return self.video_height + self.bottom_panel_height

	@property
	def pad_filter(self):
		return "pad={}:{}:0:0:color=black".format(self.canvas_width, self.canvas_height)


def format_ass_time(seconds):
	"""Formats seconds as the H:MM:SS.cc time used by ASS scripts; negative values become zero."""
	centiseconds = max(0, round(seconds * 100))
	hours, remainder = divmod(centiseconds, 360000)
	minutes, remainder = divmod(remainder, 6000)
	return "{}:{:02d}:{:02d}.{:02d}".format(hours, minutes, remainder // 100, remainder % 100)


def read_events(path):
	"""Reads a JSON Lines event file, skipping blank or damaged lines; a missing file has no events."""
	path = Path(path)
	if not path.exists():
		return []
	events = []
	for line in path.read_text(encoding="utf-8").splitlines():
		try:
			event = json.loads(line)
		except ValueError:
			continue
		if isinstance(event, dict) and isinstance(event.get("t"), (int, float)):
			events.append(event)
	return events


def auto_gui_scale(width, height):
	"""Returns the GUI scale Minecraft picks when its GUI scale option is Auto for a window of this size."""
	scale = 1
	while width // (scale + 1) >= MIN_GUI_WIDTH and height // (scale + 1) >= MIN_GUI_HEIGHT:
		scale += 1
	return scale


def _button_event(seconds, kind, button, position):
	name = GLFW_BUTTON_NAMES.get(button, str(button))
	return {"t": seconds, "type": kind, "button": name, "x": position[0], "y": position[1]}


def harness_mouse_events(action_events, window_width, window_height, gui_scale, origin=(0, 0)):
	"""Turns logged setMousePosition, sendMouseButtonEvent and clickMouseButton calls into input events in video pixels.

	The harness moves the game's own cursor and sends in-game clicks, so the operating system sees neither and
	the input log has nothing for them. Failed calls (including a press refused by the expected-position guard)
	are skipped, and so are button events before the first move, because their position is unknown. A click
	becomes a press followed by a release when the call finished. The origin is the game window's top left corner
	in the video, for videos that show more than the window.
	"""
	gui_width = math.ceil(window_width / gui_scale)
	gui_height = math.ceil(window_height / gui_scale)
	events = []
	position = None
	for action in sorted(action_events, key=lambda item: item.get("t", 0)):
		if action.get("error"):
			continue
		args = action.get("args") or []
		method = action.get("method")
		if method == "setMousePosition" and len(args) == 2:
			position = (origin[0] + args[0] * window_width / gui_width,
				origin[1] + args[1] * window_height / gui_height)
			events.append({"t": action["t"], "type": "mouse_move", "x": position[0], "y": position[1]})
		elif method == "sendMouseButtonEvent" and len(args) >= 2 and position is not None:
			kind = "mouse_down" if args[1] == THRIFT_PRESS else "mouse_up"
			events.append(_button_event(action["t"], kind, args[0], position))
		elif method == "clickMouseButton" and len(args) >= 1 and position is not None:
			release = action["t"] + (action.get("duration_ms") or 0) / 1000
			events.append(_button_event(action["t"], "mouse_down", args[0], position))
			events.append(_button_event(release, "mouse_up", args[0], position))
	return events


def _sanitize(text):
	text = str(text).replace("{", "(").replace("}", ")").replace("\\", "/")
	return " ".join(text.split())


def _truncate(text, limit):
	return text if len(text) <= limit else text[:max(0, limit - 3)] + "..."


def _dialogue(layer, start, end, style, text):
	return "Dialogue: {},{},{},{},,0,0,0,,{}".format(layer, format_ass_time(start), format_ass_time(end), style, text)


def _header(layout):
	return "\n".join([
		"[Script Info]",
		"ScriptType: v4.00+",
		"PlayResX: {}".format(layout.canvas_width),
		"PlayResY: {}".format(layout.canvas_height),
		"WrapStyle: 2",
		"ScaledBorderAndShadow: yes",
		"",
		"[V4+ Styles]",
		"Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, "
		"Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, "
		"MarginR, MarginV, Encoding",
		"Style: Keys,Consolas,24,&H00FFFFFF,&H00FFFFFF,&H00000000,&H00000000,0,0,0,0,100,100,0,0,1,0,0,7,0,0,0,1",
		"Style: Actions,Consolas,17,&H00E0E0E0,&H00E0E0E0,&H00000000,&H00000000,0,0,0,0,100,100,0,0,1,0,0,7,0,0,0,1",
		"Style: Heading,Consolas,20,&H0000D7FF,&H0000D7FF,&H00000000,&H00000000,1,0,0,0,100,100,0,0,1,0,0,7,0,0,0,1",
		"Style: Cursor,Arial,20,&H00FFFFFF,&H00FFFFFF,&H00000000,&H00000000,0,0,0,0,100,100,0,0,1,0,0,7,0,0,0,1",
		"Style: Click,Arial,20,&H00FFFFFF,&H00FFFFFF,&H00000000,&H00000000,0,0,0,0,100,100,0,0,1,0,0,5,0,0,0,1",
		"",
		"[Events]",
		"Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text",
	])


def build_thumbnail_ass(layout, title, recorded_at):
	"""Returns a static ASS label for the right panel of a thumbnail."""
	limit = (layout.right_panel_width - 2 * PANEL_MARGIN) // ACTION_CHARACTER_WIDTH
	title = _truncate(_sanitize(title), limit)
	text = "{}\\NRecorded: {}".format(title, _sanitize(recorded_at))
	origin = "{{\\an7\\pos({},{})\\fs22\\bord2\\shad1}}".format(
		layout.video_width + PANEL_MARGIN, PANEL_MARGIN)
	return _header(layout) + "\n" + _dialogue(0, 0, 86400, "Heading", origin + text) + "\n"


def _relative(events, start_epoch):
	"""Returns (seconds since the video started, event) pairs for events at or after the start, in order."""
	shifted = [(event["t"] - start_epoch, event) for event in events]
	return sorted(((seconds, event) for seconds, event in shifted if seconds >= 0), key=lambda pair: pair[0])


def _held_intervals(pairs, down_type, up_type, name_field, duration):
	"""Returns (name, start, end) for each press; a press shows for at least KEY_MIN_DISPLAY_SECONDS."""
	intervals = []
	pressed = {}
	for seconds, event in pairs:
		name = event.get(name_field)
		if event.get("type") == down_type and name not in pressed:
			pressed[name] = seconds
		elif event.get("type") == up_type and name in pressed:
			started = pressed.pop(name)
			intervals.append((name, started, max(seconds, started + KEY_MIN_DISPLAY_SECONDS)))
	for name, started in pressed.items():
		intervals.append((name, started, max(duration, started + KEY_MIN_DISPLAY_SECONDS)))
	return sorted(intervals, key=lambda interval: interval[1])


def _mouse_samples(pairs):
	"""Returns (seconds, x, y, held) cursor samples; x and y are None while the cursor is hidden."""
	samples = []
	held = set()
	for seconds, event in pairs:
		kind = event.get("type")
		if kind == "mouse_hidden":
			held.clear()
			samples.append((seconds, None, None, False))
			continue
		if kind not in ("mouse_move", "mouse_down", "mouse_up"):
			continue
		if kind == "mouse_down":
			held.add(event.get("button"))
		elif kind == "mouse_up":
			held.discard(event.get("button"))
		samples.append((seconds, event.get("x"), event.get("y"), bool(held)))
	return samples


def _clamp(value, upper):
	return int(min(max(round(value), 0), upper - 1))


def _cursor_dialogues(layout, samples, duration):
	dialogues = []
	for index, (seconds, x, y, held) in enumerate(samples):
		end = samples[index + 1][0] if index + 1 < len(samples) else duration
		if x is None or y is None or end - seconds < MIN_SPAN_SECONDS:
			continue
		colour = "&H0000FF&" if held else "&H00FFFF&"
		text = "{{\\an7\\pos({},{})\\p1\\bord1.5\\1c{}\\3c&H000000&}}{}".format(
			_clamp(x, layout.video_width), _clamp(y, layout.video_height), colour, CURSOR_SHAPE)
		dialogues.append(_dialogue(3, seconds, end, "Cursor", text))
	return dialogues


def _click_dialogues(layout, pairs):
	dialogues = []
	for seconds, event in pairs:
		if event.get("type") != "mouse_down" or event.get("x") is None or event.get("y") is None:
			continue
		colour = BUTTON_COLOURS.get(event.get("button"), DEFAULT_BUTTON_COLOUR)
		text = ("{{\\an5\\pos({},{})\\p1\\bord4\\1a&HFF&\\3c{}\\t(0,{},\\fscx300\\fscy300\\3a&HFF&)}}{}"
			.format(_clamp(event["x"], layout.video_width), _clamp(event["y"], layout.video_height), colour,
				round(CLICK_RING_SECONDS * 1000), RING_SHAPE))
		dialogues.append(_dialogue(2, seconds, seconds + CLICK_RING_SECONDS, "Click", text))
	return dialogues


def _bottom_dialogues(layout, pairs, samples, duration):
	keys = _held_intervals(pairs, "key_down", "key_up", "key", duration)
	buttons = _held_intervals(pairs, "mouse_down", "mouse_up", "button", duration)
	sample_times = [sample[0] for sample in samples]
	boundaries = {0.0, duration}
	for _, started, ended in keys + buttons:
		boundaries.update((started, ended))
	boundaries.update(sample_times)
	ordered = sorted(boundary for boundary in boundaries if 0 <= boundary <= duration)

	def active_names(intervals, seconds):
		return [name for name, started, ended in intervals if started <= seconds < ended]

	def mouse_text(seconds):
		index = bisect.bisect_right(sample_times, seconds) - 1
		if index < 0:
			return "-"
		_, x, y, _ = samples[index]
		return "outside window" if x is None else "{}, {}".format(round(x), round(y))

	origin = "{{\\an7\\pos({},{})}}".format(PANEL_MARGIN, layout.video_height + PANEL_MARGIN)
	merged = []
	for start, end in zip(ordered, ordered[1:]):
		if end - start < MIN_SPAN_SECONDS:
			continue
		text = "Keys: {}\\NMouse: {}   Buttons: {}".format(
			" + ".join(_sanitize(name) for name in active_names(keys, start)) or "-",
			mouse_text(start),
			" + ".join(_sanitize(name) for name in active_names(buttons, start)) or "-")
		if merged and merged[-1][2] == text and abs(merged[-1][1] - start) < MIN_SPAN_SECONDS:
			merged[-1][1] = end
		else:
			merged.append([start, end, text])
	return [_dialogue(0, start, end, "Keys", origin + text) for start, end, text in merged]


def _action_lines(layout, seconds, action):
	limit = (layout.right_panel_width - 2 * PANEL_MARGIN) // ACTION_CHARACTER_WIDTH
	arguments = ", ".join(repr(argument) for argument in action.get("args", []))
	lines = [_truncate(_sanitize("{:6.2f}s {}({})".format(seconds, action.get("method", "?"), arguments)), limit)]
	details = []
	if action.get("duration_ms") is not None:
		details.append("[{:g} ms]".format(action["duration_ms"]))
	if action.get("error"):
		details.append("-> ERROR " + str(action["error"]))
	elif action.get("result") is not None:
		details.append("-> " + str(action["result"]))
	if details:
		lines.append(_truncate(_sanitize("       " + " ".join(details)), limit))
	return lines


def _action_dialogues(layout, action_pairs, duration):
	x = layout.video_width + PANEL_MARGIN
	max_lines = max(1, (layout.canvas_height - HEADING_HEIGHT - 2 * PANEL_MARGIN) // ACTION_LINE_HEIGHT)
	entries = [_action_lines(layout, seconds, action) for seconds, action in action_pairs]
	dialogues = [_dialogue(0, 0, duration, "Heading", "{{\\an7\\pos({},{})}}Harness calls".format(x, PANEL_MARGIN))]
	origin = "{{\\an7\\pos({},{})}}".format(x, PANEL_MARGIN + HEADING_HEIGHT)
	for index, (seconds, _) in enumerate(action_pairs):
		end = action_pairs[index + 1][0] if index + 1 < len(action_pairs) else duration
		if end - seconds < MIN_SPAN_SECONDS:
			continue
		visible = []
		used = 0
		for entry in reversed(entries[:index + 1]):
			if used + len(entry) > max_lines:
				break
			visible.append(entry)
			used += len(entry)
		lines = [line for entry in reversed(visible) for line in entry]
		dialogues.append(_dialogue(0, seconds, end, "Actions", origin + "\\N".join(lines)))
	return dialogues


def build_overlay_ass(layout, start_epoch, input_events, action_events, duration=None, gui_scale=None,
		game_region=None):
	"""Returns the ASS script for a recording whose first frame was captured at start_epoch (epoch seconds).

	With a gui_scale, the harness's mouse calls are drawn too, merged into the cursor and click timeline. The game
	window fills the video unless game_region gives its (x, y, width, height) inside it.
	"""
	if gui_scale:
		x, y, width, height = game_region or (0, 0, layout.video_width, layout.video_height)
		input_events = list(input_events) + harness_mouse_events(action_events, width, height, gui_scale, (x, y))
	input_pairs = _relative(input_events, start_epoch)
	action_pairs = _relative(action_events, start_epoch)
	if duration is None:
		last = max((seconds for seconds, _ in input_pairs + action_pairs), default=0.0)
		duration = last + 2.0
	samples = _mouse_samples(input_pairs)
	dialogues = []
	dialogues += _bottom_dialogues(layout, input_pairs, samples, duration)
	dialogues += _action_dialogues(layout, action_pairs, duration)
	dialogues += _cursor_dialogues(layout, samples, duration)
	dialogues += _click_dialogues(layout, input_pairs)
	return _header(layout) + "\n" + "\n".join(dialogues) + "\n"
