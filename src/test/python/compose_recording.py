#!/usr/bin/env python3
"""Render a recording into one annotated video: game on the left, input strip below, harness calls on the right."""

import argparse
import subprocess
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from recording_overlay import OverlayLayout, auto_gui_scale, build_overlay_ass, read_events
from recording_session import ACTION_LOG_FILE_NAME, INPUT_LOG_FILE_NAME, METADATA_FILE_NAME, read_metadata


COMPOSED_FILE_NAME = "composed.mp4"
OVERLAY_FILE_NAME = "overlay.ass"


def build_compose_command(ffmpeg, video_name, overlay_name, output_name, layout):
	"""Returns the ffmpeg command. Names are relative: run it inside the recording directory.

	Relative names avoid escaping drive letters in the ``subtitles`` filter on Windows.
	"""
	return [ffmpeg, "-y", "-hide_banner", "-loglevel", "error", "-i", video_name,
		"-vf", "{},subtitles={}".format(layout.pad_filter, overlay_name),
		"-c:v", "libx264", "-preset", "medium", "-crf", "20", "-pix_fmt", "yuv420p", output_name]


def compose(directory, ffmpeg="ffmpeg", output_name=COMPOSED_FILE_NAME, right_panel_width=480,
		bottom_panel_height=160, run=subprocess.run):
	"""Writes overlay.ass and the composed video into the recording directory and returns the video path."""
	directory = Path(directory)
	metadata = read_metadata(directory / METADATA_FILE_NAME)
	layout = OverlayLayout(metadata["width"], metadata["height"], right_panel_width, bottom_panel_height)
	start_epoch = metadata["start_epoch"]
	duration = None
	if metadata.get("stop_epoch") is not None:
		duration = max(0.0, metadata["stop_epoch"] - start_epoch)
	gui_scale = metadata.get("gui_scale") or auto_gui_scale(metadata["width"], metadata["height"])
	overlay = build_overlay_ass(layout, start_epoch, read_events(directory / INPUT_LOG_FILE_NAME),
		read_events(directory / ACTION_LOG_FILE_NAME), duration, gui_scale)
	(directory / OVERLAY_FILE_NAME).write_text(overlay, encoding="utf-8")

	command = build_compose_command(ffmpeg, metadata["video"], OVERLAY_FILE_NAME, output_name, layout)
	result = run(command, cwd=str(directory), check=False)
	if result.returncode != 0:
		raise RuntimeError("ffmpeg failed with exit code {}".format(result.returncode))
	return directory / output_name


def main(argv=None):
	parser = argparse.ArgumentParser(description=__doc__)
	parser.add_argument("directory", type=Path, help="Recording directory created by record_session.py")
	parser.add_argument("--output-name", default=COMPOSED_FILE_NAME, help="Video file name (default: %(default)s)")
	parser.add_argument("--ffmpeg", default="ffmpeg", help="ffmpeg executable (default: %(default)s)")
	parser.add_argument("--right-panel-width", type=int, default=480, help="Width in pixels of the harness call panel")
	parser.add_argument("--bottom-height", type=int, default=160, help="Height in pixels of the input strip")
	args = parser.parse_args(argv)
	try:
		output = compose(args.directory, args.ffmpeg, args.output_name, args.right_panel_width, args.bottom_height)
	except (OSError, RuntimeError, KeyError, ValueError) as error:
		parser.exit(1, "Error: {}\n".format(error))
	print("Saved annotated video to {}".format(output))
	return 0


if __name__ == "__main__":
	sys.exit(main())
