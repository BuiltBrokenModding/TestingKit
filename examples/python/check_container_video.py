#!/usr/bin/env python3
"""Baby step 4: record a video of the virtual display in a container while navigating menus.

ffmpeg records the display (x11grab) inside the container, so the host needs no screen recorder. The script opens the
options and multiplayer screens while recording, then checks the video's size, length and frame count with ffprobe,
and saves frames from the start, the options screen and the end for a quick look.

Operating system input is blocked by default, so the only cursor is the harness's. The display does not show it;
`video_composed` is the annotated copy that does.
"""

import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "python" / "tools"))

import checkout_paths  # noqa: F401
from container_suite import suite_main
from harness_driver import (KEY_ESCAPE, MAIN_MENU_SCREEN, clickable_buttons, png_has_content, png_size)

OPTIONS_INDEX = 4
MULTIPLAYER_INDEX = 1
FRAME_RATE = 15
MINIMUM_FRAME_FRACTION = 0.3
HOLD_SECONDS = 2.0


def check_video(container, harness, driver, report):
	driver.wait_for_screen(MAIN_MENU_SCREEN)
	container.start_video("menu_tour", frame_rate=FRAME_RATE)
	began = time.time()
	time.sleep(HOLD_SECONDS)

	driver.click_element(clickable_buttons(harness.getScreen())[OPTIONS_INDEX])
	driver.wait_for_screen("OptionsScreen", timeout=15)
	options_at = time.time() - began
	time.sleep(HOLD_SECONDS)
	driver.press(KEY_ESCAPE)
	driver.wait_for_screen(MAIN_MENU_SCREEN, timeout=15)

	driver.click_element(clickable_buttons(harness.getScreen())[MULTIPLAYER_INDEX])
	driver.wait_for_screen("MultiplayerScreen", timeout=15)
	time.sleep(HOLD_SECONDS)
	driver.press(KEY_ESCAPE)
	driver.wait_for_screen(MAIN_MENU_SCREEN, timeout=15)
	time.sleep(HOLD_SECONDS)
	recorded_for = time.time() - began

	video = container.stop_video()
	report.check("video file was copied out", video.is_file() and video.stat().st_size > 0, video)
	composed = container.last_composed_video
	report.check("annotated video was rendered", composed.is_file() and composed.stat().st_size > 0, composed)

	info = container.probe_video()
	report.note("video", info)
	report.check("video size matches the display", (info["width"], info["height"]) == container.screen,
			(info["width"], info["height"]))
	report.check("video is about as long as the recording", info["duration"] >= recorded_for * 0.7,
			"{:.1f}s of {:.1f}s".format(info["duration"], recorded_for))
	expected_frames = info["duration"] * FRAME_RATE * MINIMUM_FRAME_FRACTION
	report.check("video has enough frames", info["frames"] >= expected_frames,
			"{} frames, wanted at least {:.0f}".format(info["frames"], expected_frames))

	frames = {}
	for label, seconds in (("start", 0.5), ("options", options_at + 1.0), ("end", max(0.5, info["duration"] - 0.7))):
		path = container.extract_video_frame(seconds, container.output_directory / "frame_{}.png".format(label))
		frames[label] = path.read_bytes()
		report.check("{} frame is a real image".format(label),
				png_size(frames[label]) == container.screen and png_has_content(frames[label]))
	report.check("the options frame differs from the start frame", frames["options"] != frames["start"])


if __name__ == "__main__":
	sys.exit(suite_main("container_video", check_video, default_block_os_input=True))
