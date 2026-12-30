"""Records the Minecraft client window with ffmpeg and logs the input sent to it.

A session writes these files into its output directory:

* ``recording.mkv``: video of the Minecraft window.
* ``inputs.jsonl``: keys, mouse buttons, and cursor positions while that window was focused.
* ``actions.jsonl``: harness calls made by Python clients in this process (see ``harness_action_log``).
* ``recording.json``: capture region and the epoch time of the first video frame.

``compose_recording`` turns them into one annotated video.
"""

import json
import os
import subprocess
import sys
import threading
import time
from dataclasses import dataclass
from datetime import datetime, timezone
from pathlib import Path

import checkout_paths  # noqa: F401

from harness_action_log import ACTION_LOG_ENVIRONMENT_VARIABLE


VIDEO_FILE_NAME = "recording.mkv"
METADATA_FILE_NAME = "recording.json"
INPUT_LOG_FILE_NAME = "inputs.jsonl"
ACTION_LOG_FILE_NAME = "actions.jsonl"
DEFAULT_FRAMERATE = 30
DEFAULT_POLL_INTERVAL = 0.01
FFMPEG_QUIT_TIMEOUT = 15
RECORDING_CREATOR = "BuiltBroken MC Mod TestKit"
MOUSE_BUTTONS = {0x01: "left", 0x02: "right", 0x04: "middle", 0x05: "x1", 0x06: "x2"}
GENERIC_MODIFIERS = frozenset((0x10, 0x11, 0x12))
KEY_NAMES = {
	0x08: "Backspace", 0x09: "Tab", 0x0D: "Enter", 0x13: "Pause", 0x14: "CapsLock", 0x1B: "Esc", 0x20: "Space",
	0x21: "PgUp", 0x22: "PgDn", 0x23: "End", 0x24: "Home", 0x25: "Left", 0x26: "Up", 0x27: "Right", 0x28: "Down",
	0x2C: "PrtSc", 0x2D: "Insert", 0x2E: "Delete", 0x5B: "LWin", 0x5C: "RWin", 0x6A: "Num*", 0x6B: "Num+",
	0x6D: "Num-", 0x6E: "Num.", 0x6F: "Num/", 0x90: "NumLock", 0x91: "ScrollLock", 0xA0: "LShift", 0xA1: "RShift",
	0xA2: "LCtrl", 0xA3: "RCtrl", 0xA4: "LAlt", 0xA5: "RAlt", 0xBA: ";", 0xBB: "=", 0xBC: ",", 0xBD: "-",
	0xBE: ".", 0xBF: "/", 0xC0: "`", 0xDB: "[", 0xDC: "Backslash", 0xDD: "]", 0xDE: "'",
}


@dataclass(frozen=True)
class CaptureRegion:
	"""A rectangle of the screen, in physical pixels."""

	x: int
	y: int
	width: int
	height: int

	def even(self):
		"""Returns the region with its size rounded down to even numbers, which H.264 requires."""
		return CaptureRegion(self.x, self.y, self.width - self.width % 2, self.height - self.height % 2)


def key_name(virtual_key):
	"""Returns a readable name for a Windows virtual-key code."""
	if virtual_key in KEY_NAMES:
		return KEY_NAMES[virtual_key]
	if 0x30 <= virtual_key <= 0x39 or 0x41 <= virtual_key <= 0x5A:
		return chr(virtual_key)
	if 0x60 <= virtual_key <= 0x69:
		return "Num{}".format(virtual_key - 0x60)
	if 0x70 <= virtual_key <= 0x87:
		return "F{}".format(virtual_key - 0x6F)
	return "VK_{:02X}".format(virtual_key)


def title_matches(title, prefix):
	"""True when the title is the prefix or the prefix followed by a space or '*', as in 'Minecraft* 1.14.4'.

	This keeps an IDE window titled 'MinecraftJUnit - ...' from being mistaken for the game.
	"""
	return title.startswith(prefix) and (len(title) == len(prefix) or title[len(prefix)] in " *")


class Win32Api:
	"""The Windows calls needed to find the game window and read its input."""

	def __init__(self):
		import ctypes
		from ctypes import wintypes
		self._ctypes = ctypes
		self._wintypes = wintypes
		self._user32 = ctypes.windll.user32
		try:
			self._user32.SetProcessDPIAware()
		except (AttributeError, OSError):
			pass
		user32 = self._user32
		user32.GetForegroundWindow.restype = wintypes.HWND
		user32.IsWindowVisible.argtypes = [wintypes.HWND]
		user32.GetWindowTextLengthW.argtypes = [wintypes.HWND]
		user32.GetWindowTextW.argtypes = [wintypes.HWND, wintypes.LPWSTR, ctypes.c_int]
		user32.GetClientRect.argtypes = [wintypes.HWND, ctypes.POINTER(wintypes.RECT)]
		user32.ClientToScreen.argtypes = [wintypes.HWND, ctypes.POINTER(wintypes.POINT)]
		user32.GetAsyncKeyState.argtypes = [ctypes.c_int]
		user32.GetAsyncKeyState.restype = ctypes.c_short
		user32.SetWindowPos.argtypes = [wintypes.HWND, wintypes.HWND, ctypes.c_int, ctypes.c_int, ctypes.c_int,
			ctypes.c_int, wintypes.UINT]

	def find_window(self, title_prefix):
		ctypes = self._ctypes
		wintypes = self._wintypes
		user32 = self._user32
		matches = []

		def callback(window, _):
			if user32.IsWindowVisible(window):
				length = user32.GetWindowTextLengthW(window)
				if length:
					buffer = ctypes.create_unicode_buffer(length + 1)
					user32.GetWindowTextW(window, buffer, length + 1)
					if title_matches(buffer.value, title_prefix):
						matches.append(window)
			return True

		callback_type = ctypes.WINFUNCTYPE(wintypes.BOOL, wintypes.HWND, wintypes.LPARAM)
		user32.EnumWindows(callback_type(callback), 0)
		return matches[0] if matches else None

	def client_region(self, window):
		wintypes = self._wintypes
		rectangle = wintypes.RECT()
		origin = wintypes.POINT(0, 0)
		self._user32.GetClientRect(window, self._ctypes.byref(rectangle))
		self._user32.ClientToScreen(window, self._ctypes.byref(origin))
		return origin.x, origin.y, rectangle.right - rectangle.left, rectangle.bottom - rectangle.top

	def foreground_window(self):
		return self._user32.GetForegroundWindow()

	def set_topmost(self, window, topmost):
		"""Keeps the window above all others (or stops doing so), so a desktop capture of its area shows it."""
		insert_after = self._wintypes.HWND(-1 if topmost else -2)
		no_size_no_move_show = 0x0001 | 0x0002 | 0x0040
		self._user32.SetWindowPos(window, insert_after, 0, 0, 0, 0, no_size_no_move_show)

	def cursor_position(self):
		point = self._wintypes.POINT()
		self._user32.GetCursorPos(self._ctypes.byref(point))
		return point.x, point.y

	def pressed_inputs(self):
		return {code for code in range(1, 255) if self._user32.GetAsyncKeyState(code) & 0x8000}


def find_window_region(api, title_prefix):
	"""Returns (window, CaptureRegion) for the first window whose title starts with the prefix, or None."""
	window = api.find_window(title_prefix)
	if window is None:
		return None
	x, y, width, height = api.client_region(window)
	region = CaptureRegion(x, y, width, height).even()
	if region.width < 2 or region.height < 2:
		return None
	return window, region


def wait_for_window(api, title_prefix, timeout, sleep=time.sleep, clock=time.monotonic, interval=0.5):
	"""Waits for the window to appear and returns (window, CaptureRegion); raises TimeoutError otherwise."""
	deadline = clock() + timeout
	while True:
		found = find_window_region(api, title_prefix)
		if found is not None:
			return found
		if clock() >= deadline:
			raise TimeoutError("No window with a title starting with '{}' appeared within {} seconds".format(
				title_prefix, timeout))
		sleep(interval)


def build_ffmpeg_command(ffmpeg, region, output, framerate=DEFAULT_FRAMERATE, platform=os.name, display=None,
		draw_mouse=False):
	"""Returns the ffmpeg command that records the region of the screen to the output file."""
	command = [ffmpeg, "-y", "-hide_banner", "-loglevel", "warning", "-f"]
	size = "{}x{}".format(region.width, region.height)
	if platform == "nt":
		command += ["gdigrab", "-framerate", str(framerate), "-draw_mouse", "1" if draw_mouse else "0",
			"-offset_x", str(region.x), "-offset_y", str(region.y), "-video_size", size, "-i", "desktop"]
	else:
		display = display or os.environ.get("DISPLAY", ":0")
		command += ["x11grab", "-framerate", str(framerate), "-draw_mouse", "1" if draw_mouse else "0",
			"-video_size", size, "-i", "{}+{},{}".format(display, region.x, region.y)]
	command += ["-c:v", "libx264", "-preset", "ultrafast", "-crf", "23", "-pix_fmt", "yuv420p",
		"-progress", "pipe:1", "-nostats", "-stats_period", "0.1", str(output)]
	return command


class ProgressStartEstimator:
	"""Finds when the first video frame was captured from ffmpeg's ``-progress`` output.

	The first progress block that reports an encoded frame was received ``out_time`` after the video
	began, so the start is the receive time minus ``out_time``. The error is about one progress period.
	"""

	def __init__(self):
		self.start_epoch = None
		self._frame = 0
		self._out_time_us = None

	def feed(self, line, received_epoch):
		key, separator, value = line.strip().partition("=")
		if not separator:
			return
		if key == "frame" and value.isdigit():
			self._frame = int(value)
		elif key == "out_time_us":
			try:
				self._out_time_us = int(value)
			except ValueError:
				self._out_time_us = None
		elif key == "progress":
			if self.start_epoch is None and self._frame >= 1 and self._out_time_us is not None:
				self.start_epoch = received_epoch - self._out_time_us / 1_000_000
			self._frame = 0
			self._out_time_us = None


class InputPoller:
	"""Turns polled keyboard and mouse state into events, but only while the game window is focused.

	Positions are relative to the capture region, so they match the recorded video. Nothing is logged
	while another window has focus.
	"""

	def __init__(self, api, window, region, emit, clock=time.time):
		self._api = api
		self._window = window
		self._region = region
		self._emit = emit
		self._clock = clock
		self._keys = set()
		self._buttons = set()
		self._visible = False
		self._position = None

	def poll_once(self):
		now = self._clock()
		focused = self._api.foreground_window() == self._window
		pressed = self._api.pressed_inputs() if focused else set()
		x = y = None
		visible = False
		if focused:
			cursor_x, cursor_y = self._api.cursor_position()
			x, y = cursor_x - self._region.x, cursor_y - self._region.y
			visible = 0 <= x < self._region.width and 0 <= y < self._region.height
		keys = {code for code in pressed if code not in MOUSE_BUTTONS and code not in GENERIC_MODIFIERS}
		buttons = {MOUSE_BUTTONS[code] for code in pressed if code in MOUSE_BUTTONS} if visible else set()

		for code in sorted(keys - self._keys):
			self._emit({"t": now, "type": "key_down", "key": key_name(code)})
		for code in sorted(self._keys - keys):
			self._emit({"t": now, "type": "key_up", "key": key_name(code)})

		if visible:
			if (x, y) != self._position:
				self._emit({"t": now, "type": "mouse_move", "x": x, "y": y})
				self._position = (x, y)
			for button in sorted(buttons - self._buttons):
				self._emit({"t": now, "type": "mouse_down", "button": button, "x": x, "y": y})
			for button in sorted(self._buttons - buttons):
				self._emit({"t": now, "type": "mouse_up", "button": button, "x": x, "y": y})
		else:
			for button in sorted(self._buttons):
				self._emit({"t": now, "type": "mouse_up", "button": button, "x": self._position[0],
					"y": self._position[1]})
			if self._visible:
				self._emit({"t": now, "type": "mouse_hidden"})
			self._position = None

		self._visible = visible
		self._buttons = buttons
		self._keys = keys


class JsonlWriter:
	"""Appends one JSON object per line to a file."""

	def __init__(self, path):
		self._path = Path(path)
		self._lock = threading.Lock()

	def __call__(self, event):
		line = json.dumps(event, separators=(",", ":")) + "\n"
		with self._lock:
			with self._path.open("a", encoding="utf-8") as output:
				output.write(line)


def write_metadata(path, metadata):
	Path(path).write_text(json.dumps(metadata, indent=2) + "\n", encoding="utf-8")


def read_metadata(path):
	return json.loads(Path(path).read_text(encoding="utf-8"))


class RecordingSession:
	"""Records video and input for the Minecraft window until stopped; usable as a context manager."""

	def __init__(self, output_directory, region, window=None, input_api=None, ffmpeg="ffmpeg",
			framerate=DEFAULT_FRAMERATE, popen=subprocess.Popen, clock=time.time, platform=os.name, display=None,
			poll_interval=DEFAULT_POLL_INTERVAL, test_name=None):
		self.output_directory = Path(output_directory)
		self.test_name = test_name or self.output_directory.name
		self.region = region
		self._window = window
		self._input_api = input_api
		self._ffmpeg = ffmpeg
		self._framerate = framerate
		self._popen = popen
		self._clock = clock
		self._platform = platform
		self._display = display
		self._poll_interval = poll_interval
		self._process = None
		self._estimator = ProgressStartEstimator()
		self._stop_polling = threading.Event()
		self._threads = []
		self._launch_epoch = None
		self._previous_action_log = None

	@property
	def metadata_path(self):
		return self.output_directory / METADATA_FILE_NAME

	def _metadata(self, start_epoch, stop_epoch=None):
		metadata = {
			"video": VIDEO_FILE_NAME,
			"width": self.region.width,
			"height": self.region.height,
			"offset_x": self.region.x,
			"offset_y": self.region.y,
			"framerate": self._framerate,
			"launch_epoch": self._launch_epoch,
			"start_epoch": start_epoch,
			"recorded_at": datetime.fromtimestamp(start_epoch, timezone.utc).isoformat(timespec="seconds").replace(
				"+00:00", "Z"),
			"test_name": self.test_name,
			"recording_mode": "desktop",
			"created_by": RECORDING_CREATOR,
			"created_with": "FFmpeg",
		}
		if stop_epoch is not None:
			metadata["stop_epoch"] = stop_epoch
		return metadata

	def start(self):
		if self._process is not None:
			raise RuntimeError("Recording already started")
		self.output_directory.mkdir(parents=True, exist_ok=True)
		command = build_ffmpeg_command(self._ffmpeg, self.region, self.output_directory / VIDEO_FILE_NAME,
			self._framerate, self._platform, self._display)
		self._launch_epoch = self._clock()
		write_metadata(self.metadata_path, self._metadata(self._launch_epoch))
		self._process = self._popen(command, stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True)
		self._previous_action_log = os.environ.get(ACTION_LOG_ENVIRONMENT_VARIABLE)
		os.environ[ACTION_LOG_ENVIRONMENT_VARIABLE] = str(self.output_directory / ACTION_LOG_FILE_NAME)
		self._start_thread(self._read_progress)
		if self._input_api is not None and self._window is not None:
			poller = InputPoller(self._input_api, self._window, self.region,
				JsonlWriter(self.output_directory / INPUT_LOG_FILE_NAME), self._clock)
			self._start_thread(lambda: self._poll_inputs(poller))

	def _start_thread(self, target):
		thread = threading.Thread(target=target, daemon=True)
		thread.start()
		self._threads.append(thread)

	def _read_progress(self):
		for line in self._process.stdout:
			self._estimator.feed(line, self._clock())

	def _poll_inputs(self, poller):
		while not self._stop_polling.is_set():
			poller.poll_once()
			self._stop_polling.wait(self._poll_interval)

	def stop(self):
		"""Stops recording: asks ffmpeg to finish the video file, then writes the final metadata."""
		if self._process is None:
			return
		process, self._process = self._process, None
		self._stop_polling.set()
		try:
			process.stdin.write("q\n")
			process.stdin.flush()
			process.stdin.close()
		except (OSError, ValueError):
			pass
		try:
			process.wait(timeout=FFMPEG_QUIT_TIMEOUT)
		except subprocess.TimeoutExpired:
			process.terminate()
			try:
				process.wait(timeout=5)
			except subprocess.TimeoutExpired:
				process.kill()
				process.wait()
		for thread in self._threads:
			thread.join(timeout=5)
		start_epoch = self._estimator.start_epoch if self._estimator.start_epoch is not None else self._launch_epoch
		write_metadata(self.metadata_path, self._metadata(start_epoch, self._clock()))
		if self._previous_action_log is None:
			os.environ.pop(ACTION_LOG_ENVIRONMENT_VARIABLE, None)
		else:
			os.environ[ACTION_LOG_ENVIRONMENT_VARIABLE] = self._previous_action_log

	def __enter__(self):
		self.start()
		return self

	def __exit__(self, exception_type, exception, traceback):
		self.stop()
