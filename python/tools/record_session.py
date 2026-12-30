#!/usr/bin/env python3
"""Record the Minecraft client window and log the input sent to it, until Ctrl+C or --duration."""

import argparse
import os
import sys
import time
from pathlib import Path

import checkout_paths  # noqa: F401

from compose_recording import compose
from harness_test_utils import create_test_output_directory
from recording_session import CaptureRegion, RecordingSession, Win32Api, wait_for_window


DEFAULT_TEST_NAME = "test_recording"
DEFAULT_WINDOW_TITLE = "Minecraft"
DEFAULT_WAIT_SECONDS = 300


def main(argv=None):
	parser = argparse.ArgumentParser(description=__doc__)
	parser.add_argument("--test-name", default=DEFAULT_TEST_NAME,
			help="Name for a new timestamped directory under .tests when --output-dir is omitted (default: %(default)s)")
	parser.add_argument("--output-dir", type=Path, help="Directory to write the recording files into")
	parser.add_argument("--window-title", default=DEFAULT_WINDOW_TITLE,
			help="Record the window whose title starts with this text (Windows; default: %(default)s)")
	parser.add_argument("--wait-timeout", type=float, default=DEFAULT_WAIT_SECONDS,
			help="Seconds to wait for the window to appear (default: %(default)s)")
	parser.add_argument("--region", type=int, nargs=4, metavar=("X", "Y", "WIDTH", "HEIGHT"),
			help="Screen rectangle to record; required on Linux, where the window is not searched for")
	parser.add_argument("--display", help="X display to record on Linux (default: $DISPLAY or :0)")
	parser.add_argument("--framerate", type=int, default=30, help="Frames per second (default: %(default)s)")
	parser.add_argument("--duration", type=float, help="Stop after this many seconds instead of waiting for Ctrl+C")
	parser.add_argument("--no-input", action="store_true", help="Do not log keys, clicks, or cursor position")
	parser.add_argument("--compose", action="store_true", help="Render the annotated video when recording stops")
	parser.add_argument("--ffmpeg", default="ffmpeg", help="ffmpeg executable (default: %(default)s)")
	args = parser.parse_args(argv)

	input_api = None
	window = None
	if os.name == "nt":
		api = Win32Api()
		print("Waiting for a window titled '{}...'".format(args.window_title), flush=True)
		try:
			window, region = wait_for_window(api, args.window_title, args.wait_timeout)
		except TimeoutError as error:
			parser.exit(1, "Error: {}\n".format(error))
		if not args.no_input:
			input_api = api
	else:
		if args.region is None:
			parser.error("--region is required on this platform")
		region = CaptureRegion(*args.region).even()
		if not args.no_input:
			print("Input logging is only supported on Windows; recording video only.")

	output_directory = args.output_dir or create_test_output_directory(args.test_name)
	session = RecordingSession(output_directory, region, window, input_api, args.ffmpeg, args.framerate,
		display=args.display, test_name=args.test_name)
	session.start()
	print("Recording {}x{} to {}".format(region.width, region.height, Path(output_directory).resolve()))
	print("Press Ctrl+C to stop." if args.duration is None else "Stopping in {} seconds.".format(args.duration),
		flush=True)
	try:
		deadline = None if args.duration is None else time.monotonic() + args.duration
		while deadline is None or time.monotonic() < deadline:
			time.sleep(0.25)
	except KeyboardInterrupt:
		pass
	finally:
		session.stop()
	print("Recording saved. Render it with: python python/tools/compose_recording.py \"{}\"".format(output_directory))
	if args.compose:
		print("Saved annotated video to {}".format(compose(output_directory, args.ffmpeg)))
	return 0


if __name__ == "__main__":
	sys.exit(main())
