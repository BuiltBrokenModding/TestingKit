#!/usr/bin/env python3
"""Render a recording into one annotated video: game on the left, input strip below, harness calls on the right."""

import argparse
import subprocess
import sys
import time
from datetime import datetime, timezone
from pathlib import Path

import checkout_paths  # noqa: F401

from recording_overlay import (ANNOTATION_TYPES, OverlayLayout, auto_gui_scale, build_overlay_ass,
	build_thumbnail_ass, read_events)
from recording_session import (ACTION_LOG_FILE_NAME, INPUT_LOG_FILE_NAME, METADATA_FILE_NAME, RECORDING_CREATOR,
	read_metadata, write_metadata)


COMPOSED_FILE_NAME = "composed.mp4"
OVERLAY_FILE_NAME = "overlay.ass"
THUMBNAIL_FILE_NAME = "composed_thumbnail.jpg"
THUMBNAIL_OVERLAY_FILE_NAME = "thumbnail.ass"
ENCODER_DESCRIPTION = "FFmpeg/libx264"


def format_utc_timestamp(epoch):
	"""Returns an epoch timestamp in the UTC format used by video metadata."""
	return datetime.fromtimestamp(epoch, timezone.utc).isoformat(timespec="seconds").replace("+00:00", "Z")


def format_utc_label(epoch):
	"""Returns a short, timezone-explicit timestamp for a thumbnail label."""
	return datetime.fromtimestamp(epoch, timezone.utc).strftime("%Y-%m-%d %H:%M UTC")


def select_thumbnail_frame(action_events, start_epoch, duration=None):
	"""Returns the earliest action's video offset, source label, and method; no actions select the first frame."""
	actions = [(float(event["t"]), event) for event in action_events
		if isinstance(event.get("t"), (int, float)) and not isinstance(event.get("t"), bool)
		and event.get("type") not in ANNOTATION_TYPES]
	if not actions:
		return 0.0, "video_start", None
	timestamp, action = min(actions, key=lambda item: item[0])
	seconds = max(0.0, timestamp - start_epoch)
	if duration is not None:
		seconds = min(seconds, max(0.0, duration))
	return seconds, "first_action", action.get("method")


def build_video_metadata(title, created_at, recording_mode, recorded_at, thumbnail_source, thumbnail_action=None):
	"""Returns portable MP4 tags describing the test, capture, and encoder."""
	thumbnail = thumbnail_source
	if thumbnail_action:
		thumbnail += ": " + str(thumbnail_action)
	comment = "Created by {} using {}; capture={}; test={}; recorded_at={}; thumbnail={}".format(
		RECORDING_CREATOR, ENCODER_DESCRIPTION, recording_mode, title, recorded_at, thumbnail)
	return {
		"title": title,
		"creation_time": created_at,
		"comment": comment,
	}


def build_compose_command(ffmpeg, video_name, overlay_name, output_name, layout, video_metadata=None):
	"""Returns the ffmpeg command. Names are relative: run it inside the recording directory.

	Relative names avoid escaping drive letters in the ``subtitles`` filter on Windows.
	"""
	command = [ffmpeg, "-y", "-hide_banner", "-loglevel", "error", "-i", video_name,
		"-vf", "{},subtitles={}".format(layout.pad_filter, overlay_name),
		"-c:v", "libx264", "-preset", "medium", "-crf", "20", "-pix_fmt", "yuv420p", "-map_metadata", "-1"]
	for key, value in (video_metadata or {}).items():
		command.extend(["-metadata", "{}={}".format(key, value)])
	command.append(output_name)
	return command


def build_thumbnail_command(ffmpeg, video_name, overlay_name, output_name, seconds):
	"""Returns the command that extracts and labels one frame from the composed video."""
	return [ffmpeg, "-y", "-hide_banner", "-loglevel", "error", "-ss", "{:.3f}".format(max(0.0, seconds)),
		"-i", video_name, "-frames:v", "1", "-vf", "setpts=PTS-STARTPTS,subtitles={}".format(overlay_name),
		"-q:v", "2", output_name]


def compose(directory, ffmpeg="ffmpeg", output_name=COMPOSED_FILE_NAME, right_panel_width=480,
		bottom_panel_height=160, run=subprocess.run, now=None):
	"""Writes the overlay, composed video, thumbnail, and metadata into the recording directory."""
	directory = Path(directory)
	metadata = read_metadata(directory / METADATA_FILE_NAME)
	layout = OverlayLayout(metadata["width"], metadata["height"], right_panel_width, bottom_panel_height)
	start_epoch = metadata["start_epoch"]
	duration = None
	if metadata.get("stop_epoch") is not None:
		duration = max(0.0, metadata["stop_epoch"] - start_epoch)
	gui_scale = metadata.get("gui_scale") or auto_gui_scale(metadata["width"], metadata["height"])
	action_events = read_events(directory / ACTION_LOG_FILE_NAME)
	thumbnail_time, thumbnail_source, thumbnail_action = select_thumbnail_frame(action_events, start_epoch, duration)
	overlay = build_overlay_ass(layout, start_epoch, read_events(directory / INPUT_LOG_FILE_NAME),
		action_events, duration, gui_scale)
	(directory / OVERLAY_FILE_NAME).write_text(overlay, encoding="utf-8")

	test_name = metadata.get("test_name") or directory.name
	recording_mode = metadata.get("recording_mode", "desktop")
	recorded_at = metadata.get("recorded_at") or format_utc_timestamp(start_epoch)
	created_at = format_utc_timestamp(time.time() if now is None else now)
	video_metadata = build_video_metadata(test_name, created_at, recording_mode, recorded_at,
		thumbnail_source, thumbnail_action)
	command = build_compose_command(ffmpeg, metadata["video"], OVERLAY_FILE_NAME, output_name, layout, video_metadata)
	result = run(command, cwd=str(directory), check=False)
	if result.returncode != 0:
		raise RuntimeError("ffmpeg failed with exit code {}".format(result.returncode))

	thumbnail_overlay = build_thumbnail_ass(layout, test_name, format_utc_label(start_epoch))
	thumbnail_overlay_path = directory / THUMBNAIL_OVERLAY_FILE_NAME
	thumbnail_overlay_path.write_text(thumbnail_overlay, encoding="utf-8")
	thumbnail_command = build_thumbnail_command(ffmpeg, output_name, THUMBNAIL_OVERLAY_FILE_NAME,
		THUMBNAIL_FILE_NAME, thumbnail_time)
	thumbnail_result = run(thumbnail_command, cwd=str(directory), check=False)
	if thumbnail_result.returncode != 0:
		raise RuntimeError("ffmpeg failed to create the thumbnail with exit code {}".format(thumbnail_result.returncode))

	metadata.update({
		"test_name": test_name,
		"recording_mode": recording_mode,
		"recorded_at": recorded_at,
		"created_at": created_at,
		"created_by": RECORDING_CREATOR,
		"created_with": ENCODER_DESCRIPTION,
		"composed_video": output_name,
		"thumbnail": THUMBNAIL_FILE_NAME,
		"thumbnail_source": thumbnail_source,
		"thumbnail_time_seconds": thumbnail_time,
	})
	if thumbnail_action:
		metadata["thumbnail_action"] = thumbnail_action
	write_metadata(directory / METADATA_FILE_NAME, metadata)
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
