import json
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import Mock

from harness_action_log import ACTION_LOG_ENVIRONMENT_VARIABLE
from recording_session import (
    CaptureRegion, InputPoller, ProgressStartEstimator, RecordingSession, build_ffmpeg_command, find_window_region,
    key_name, read_metadata, title_matches, wait_for_window,
)

WINDOW = 4242


def has_pair(command, flag, value):
    return any(command[index] == flag and command[index + 1] == value for index in range(len(command) - 1))


class FakeWindowApi:
    def __init__(self, window=WINDOW, client=(100, 50, 1280, 720)):
        self.window = window
        self.client = client

    def find_window(self, title_prefix):
        self.searched_for = title_prefix
        return self.window

    def client_region(self, window):
        return self.client


class TitleMatchTest(unittest.TestCase):
    def test_matches_the_game_window_titles(self):
        self.assertTrue(title_matches("Minecraft 1.14.4", "Minecraft"))
        self.assertTrue(title_matches("Minecraft* 1.14.4", "Minecraft"))
        self.assertTrue(title_matches("Minecraft", "Minecraft"))

    def test_rejects_other_windows_that_merely_start_with_the_text(self):
        self.assertFalse(title_matches("MinecraftJUnit - harness_test_utils.py", "Minecraft"))
        self.assertFalse(title_matches("Notes about Minecraft", "Minecraft"))


class CaptureRegionTest(unittest.TestCase):
    def test_odd_sizes_are_rounded_down_to_even_for_h264(self):
        region = find_window_region(FakeWindowApi(client=(101, 51, 1281, 721)), "Minecraft")[1]

        self.assertEqual(CaptureRegion(101, 51, 1280, 720), region)

    def test_returns_the_window_handle_with_its_region(self):
        window, region = find_window_region(FakeWindowApi(), "Minecraft")

        self.assertEqual(WINDOW, window)
        self.assertEqual(CaptureRegion(100, 50, 1280, 720), region)

    def test_returns_none_when_no_window_matches(self):
        self.assertIsNone(find_window_region(FakeWindowApi(window=None), "Minecraft"))

    def test_waits_for_the_window_to_appear(self):
        api = FakeWindowApi()
        results = [None, None, WINDOW]
        api.find_window = lambda title_prefix: results.pop(0)
        sleeps = []

        window, region = wait_for_window(api, "Minecraft", timeout=30, sleep=sleeps.append, clock=iter(range(100)).__next__)

        self.assertEqual(WINDOW, window)
        self.assertEqual(2, len(sleeps))

    def test_times_out_when_the_window_never_appears(self):
        api = FakeWindowApi(window=None)

        with self.assertRaises(TimeoutError):
            wait_for_window(api, "Minecraft", timeout=3, sleep=lambda seconds: None, clock=iter(range(100)).__next__)


class FfmpegCommandTest(unittest.TestCase):
    def setUp(self):
        self.region = CaptureRegion(100, 50, 1280, 720)

    def test_windows_captures_the_window_region_of_the_desktop(self):
        command = build_ffmpeg_command("ffmpeg", self.region, "out.mkv", platform="nt")

        self.assertEqual("ffmpeg", command[0])
        self.assertTrue(has_pair(command, "-f", "gdigrab"))
        self.assertTrue(has_pair(command, "-offset_x", "100"))
        self.assertTrue(has_pair(command, "-offset_y", "50"))
        self.assertTrue(has_pair(command, "-video_size", "1280x720"))
        self.assertTrue(has_pair(command, "-framerate", "30"))
        self.assertTrue(has_pair(command, "-i", "desktop"))
        self.assertEqual("out.mkv", command[-1])

    def test_linux_captures_the_region_of_the_x_display(self):
        command = build_ffmpeg_command("ffmpeg", self.region, "out.mkv", platform="posix", display=":99")

        self.assertTrue(has_pair(command, "-f", "x11grab"))
        self.assertTrue(has_pair(command, "-video_size", "1280x720"))
        self.assertTrue(has_pair(command, "-i", ":99+100,50"))
        self.assertNotIn("gdigrab", command)

    def test_the_system_cursor_is_not_drawn_because_the_overlay_draws_it(self):
        command = build_ffmpeg_command("ffmpeg", self.region, "out.mkv", platform="nt")

        self.assertTrue(has_pair(command, "-draw_mouse", "0"))

    def test_streams_progress_to_stdout_and_encodes_h264(self):
        command = build_ffmpeg_command("ffmpeg", self.region, "out.mkv", platform="nt")

        self.assertTrue(has_pair(command, "-progress", "pipe:1"))
        self.assertTrue(has_pair(command, "-c:v", "libx264"))
        self.assertTrue(has_pair(command, "-pix_fmt", "yuv420p"))


class ProgressStartEstimatorTest(unittest.TestCase):
    def test_start_is_the_receive_time_minus_the_encoded_duration(self):
        estimator = ProgressStartEstimator()

        for line in ("frame=3", "out_time_us=100000", "progress=continue"):
            estimator.feed(line, 500.0)

        self.assertAlmostEqual(499.9, estimator.start_epoch)

    def test_blocks_without_frames_are_ignored(self):
        estimator = ProgressStartEstimator()

        for line in ("frame=0", "out_time_us=N/A", "progress=continue"):
            estimator.feed(line, 500.0)

        self.assertIsNone(estimator.start_epoch)

    def test_first_usable_block_wins(self):
        estimator = ProgressStartEstimator()

        for line in ("frame=1", "out_time_us=0", "progress=continue", "frame=9", "out_time_us=900000", "progress=continue"):
            estimator.feed(line, 500.0 if line == "progress=continue" else 501.0)

        self.assertAlmostEqual(500.0, estimator.start_epoch)


class KeyNameTest(unittest.TestCase):
    def test_names_common_keys(self):
        self.assertEqual("W", key_name(0x57))
        self.assertEqual("1", key_name(0x31))
        self.assertEqual("Esc", key_name(0x1B))
        self.assertEqual("Space", key_name(0x20))
        self.assertEqual("F1", key_name(0x70))
        self.assertEqual("LShift", key_name(0xA0))

    def test_unknown_keys_get_a_hexadecimal_name(self):
        self.assertEqual("VK_E9", key_name(0xE9))


class FakeInputApi:
    def __init__(self):
        self.foreground = WINDOW
        self.cursor = (0, 0)
        self.pressed = set()

    def foreground_window(self):
        return self.foreground

    def cursor_position(self):
        return self.cursor

    def pressed_inputs(self):
        return set(self.pressed)


class InputPollerTest(unittest.TestCase):
    def setUp(self):
        self.api = FakeInputApi()
        self.events = []
        self.region = CaptureRegion(100, 50, 1280, 720)
        self.times = iter(range(1000, 2000))
        self.poller = InputPoller(self.api, WINDOW, self.region, self.events.append, clock=lambda: next(self.times))

    def types(self):
        return [(event["type"], event.get("key") or event.get("button")) for event in self.events]

    def test_logs_key_press_and_release_while_the_window_is_focused(self):
        self.api.cursor = (140, 90)
        self.api.pressed = {0x57}
        self.poller.poll_once()
        self.api.pressed = set()
        self.poller.poll_once()

        self.assertIn(("key_down", "W"), self.types())
        self.assertIn(("key_up", "W"), self.types())

    def test_events_carry_the_clock_time(self):
        self.api.pressed = {0x57}

        self.poller.poll_once()

        self.assertTrue(all(isinstance(event["t"], int) for event in self.events))

    def test_ignores_keys_while_another_window_is_focused(self):
        self.api.foreground = 1
        self.api.pressed = {0x57}

        self.poller.poll_once()

        self.assertEqual([], [event for event in self.events if event["type"].startswith("key")])

    def test_releases_held_keys_when_focus_is_lost(self):
        self.api.pressed = {0x57}
        self.poller.poll_once()
        self.api.foreground = 1

        self.poller.poll_once()

        self.assertEqual(("key_up", "W"), self.types()[-1])

    def test_generic_modifier_codes_are_not_logged_twice(self):
        self.api.pressed = {0x10, 0xA0}

        self.poller.poll_once()

        self.assertEqual([("key_down", "LShift")], [item for item in self.types() if item[0] == "key_down"])

    def test_mouse_position_is_relative_to_the_capture_region(self):
        self.api.cursor = (740, 410)

        self.poller.poll_once()

        self.assertEqual({"type": "mouse_move", "x": 640, "y": 360}, {key: self.events[0][key] for key in ("type", "x", "y")})

    def test_unchanged_position_is_not_logged_again(self):
        self.api.cursor = (740, 410)

        self.poller.poll_once()
        self.poller.poll_once()

        self.assertEqual(1, len([event for event in self.events if event["type"] == "mouse_move"]))

    def test_logs_mouse_buttons_with_the_cursor_position(self):
        self.api.cursor = (140, 90)
        self.api.pressed = {0x01}
        self.poller.poll_once()
        self.api.pressed = set()
        self.poller.poll_once()

        down = [event for event in self.events if event["type"] == "mouse_down"][0]
        up = [event for event in self.events if event["type"] == "mouse_up"][0]
        self.assertEqual(("left", 40, 40), (down["button"], down["x"], down["y"]))
        self.assertEqual(("left", 40, 40), (up["button"], up["x"], up["y"]))

    def test_names_right_and_middle_buttons(self):
        self.api.cursor = (140, 90)
        self.api.pressed = {0x02, 0x04}

        self.poller.poll_once()

        self.assertEqual({"right", "middle"}, {event["button"] for event in self.events if event["type"] == "mouse_down"})

    def test_cursor_leaving_the_window_hides_it_once(self):
        self.api.cursor = (140, 90)
        self.poller.poll_once()
        self.api.cursor = (5, 5)

        self.poller.poll_once()
        self.poller.poll_once()

        self.assertEqual(1, len([event for event in self.events if event["type"] == "mouse_hidden"]))

    def test_clicks_outside_the_window_are_not_logged(self):
        self.api.cursor = (5, 5)
        self.api.pressed = {0x01}

        self.poller.poll_once()

        self.assertEqual([], [event for event in self.events if event["type"].startswith("mouse_d")])

    def test_losing_focus_hides_the_cursor_and_releases_buttons(self):
        self.api.cursor = (140, 90)
        self.api.pressed = {0x01}
        self.poller.poll_once()
        self.api.foreground = 1

        self.poller.poll_once()

        kinds = [event["type"] for event in self.events]
        self.assertIn("mouse_up", kinds)
        self.assertEqual("mouse_hidden", kinds[-1])


class FakeProcess:
    def __init__(self, lines=(), wait_results=(0,)):
        self.stdin = Mock()
        self.stdout = iter(lines)
        self.wait = Mock(side_effect=list(wait_results))
        self.terminate = Mock()
        self.kill = Mock()

    def poll(self):
        return None


class RecordingSessionTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.output = Path(self.directory.name)
        self.region = CaptureRegion(100, 50, 1280, 720)
        self.process = FakeProcess(["frame=1\n", "out_time_us=100000\n", "progress=continue\n"])
        self.commands = []
        self.previous_log_variable = os.environ.pop(ACTION_LOG_ENVIRONMENT_VARIABLE, None)
        self.addCleanup(self.restore_environment)

    def restore_environment(self):
        os.environ.pop(ACTION_LOG_ENVIRONMENT_VARIABLE, None)
        if self.previous_log_variable is not None:
            os.environ[ACTION_LOG_ENVIRONMENT_VARIABLE] = self.previous_log_variable

    def popen(self, command, **options):
        self.commands.append((command, options))
        return self.process

    def create_session(self, **options):
        return RecordingSession(self.output, self.region, popen=self.popen, clock=lambda: 1000.0, platform="nt", **options)

    def test_start_launches_ffmpeg_with_the_capture_region_and_video_path(self):
        session = self.create_session()

        session.start()
        session.stop()

        command = self.commands[0][0]
        self.assertTrue(has_pair(command, "-video_size", "1280x720"))
        self.assertEqual(str(self.output / "recording.mkv"), command[-1])

    def test_stop_asks_ffmpeg_to_quit_so_the_video_is_finalised(self):
        session = self.create_session()

        session.start()
        session.stop()

        self.process.stdin.write.assert_called_with("q\n")
        self.process.stdin.close.assert_called()

    def test_stop_terminates_ffmpeg_that_does_not_exit(self):
        self.process = FakeProcess(wait_results=[subprocess.TimeoutExpired("ffmpeg", 1), 0])
        session = self.create_session()

        session.start()
        session.stop()

        self.process.terminate.assert_called_once_with()

    def test_metadata_records_the_start_estimated_from_ffmpeg_progress(self):
        session = self.create_session()

        session.start()
        session.stop()

        metadata = read_metadata(self.output / "recording.json")
        self.assertAlmostEqual(999.9, metadata["start_epoch"])
        self.assertEqual(
            {"video": "recording.mkv", "width": 1280, "height": 720, "offset_x": 100, "offset_y": 50},
            {key: metadata[key] for key in ("video", "width", "height", "offset_x", "offset_y")})

    def test_metadata_identifies_the_test_and_recording_tool(self):
        session = self.create_session(test_name="test_recording_metadata")

        session.start()
        session.stop()

        metadata = read_metadata(self.output / "recording.json")
        self.assertEqual("test_recording_metadata", metadata["test_name"])
        self.assertEqual("desktop", metadata["recording_mode"])
        self.assertEqual("BuiltBroken MC Mod TestKit", metadata["created_by"])
        self.assertEqual("1970-01-01T00:16:39Z", metadata["recorded_at"])

    def test_metadata_falls_back_to_the_launch_time_without_progress(self):
        self.process = FakeProcess()
        session = self.create_session()

        session.start()
        session.stop()

        self.assertEqual(1000.0, read_metadata(self.output / "recording.json")["start_epoch"])

    def test_harness_calls_are_logged_next_to_the_video_while_recording(self):
        session = self.create_session()

        session.start()
        during = os.environ.get(ACTION_LOG_ENVIRONMENT_VARIABLE)
        session.stop()

        self.assertEqual(str(self.output / "actions.jsonl"), during)
        self.assertNotIn(ACTION_LOG_ENVIRONMENT_VARIABLE, os.environ)

    def test_context_manager_stops_the_recording(self):
        with self.create_session():
            pass

        self.process.stdin.write.assert_called_with("q\n")

    def test_metadata_is_valid_json_on_disk(self):
        session = self.create_session()

        session.start()
        session.stop()

        self.assertIsInstance(json.loads((self.output / "recording.json").read_text(encoding="utf-8")), dict)


if __name__ == "__main__":
    unittest.main()
