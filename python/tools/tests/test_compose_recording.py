import json
import re
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import Mock

from compose_recording import (COMPOSED_FILE_NAME, OVERLAY_FILE_NAME, build_compose_command, compose,
                               select_thumbnail_frame)
from recording_overlay import OverlayLayout


def write_lines(path, records):
    path.write_text("".join(json.dumps(record) + "\n" for record in records), encoding="utf-8")


class ComposeCommandTest(unittest.TestCase):
    def test_pads_the_video_and_burns_in_the_overlay(self):
        layout = OverlayLayout(1280, 720)

        command = build_compose_command("ffmpeg", "recording.mkv", "overlay.ass", "composed.mp4", layout)

        filters = command[command.index("-vf") + 1]
        self.assertEqual("pad=1760:880:0:0:color=black,subtitles=overlay.ass", filters)
        self.assertEqual("composed.mp4", command[-1])
        self.assertEqual("recording.mkv", command[command.index("-i") + 1])


class ThumbnailFrameTest(unittest.TestCase):
    def test_annotation_records_are_not_the_first_action(self):
        events = [
            {"t": 1001.0, "type": "section", "phase": "start"},
            {"t": 1001.2, "type": "highlight", "phase": "start"},
            {"t": 1002.0, "type": "thrift", "method": "isReady"},
        ]

        self.assertEqual((2.0, "first_action", "isReady"), select_thumbnail_frame(events, 1000.0))


class ComposeTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.path = Path(self.directory.name)
        (self.path / "recording.json").write_text(json.dumps({
            "video": "recording.mkv", "width": 320, "height": 240, "start_epoch": 1000.0, "stop_epoch": 1003.0,
            "test_name": "test_composed_video", "recording_mode": "desktop",
        }), encoding="utf-8")
        write_lines(self.path / "inputs.jsonl", [
            {"t": 1000.5, "type": "mouse_move", "x": 100, "y": 100},
            {"t": 1001.0, "type": "key_down", "key": "W"},
        ])
        write_lines(self.path / "actions.jsonl", [
            {"t": 1002.0, "type": "thrift", "method": "laterAction", "args": []},
            {"t": 1001.5, "type": "thrift", "method": "isReady", "args": [], "result": "True", "duration_ms": 1.5},
        ])

    def test_writes_the_overlay_and_runs_ffmpeg_inside_the_recording_directory(self):
        run = Mock(return_value=subprocess.CompletedProcess([], 0))

        output = compose(self.path, run=run)

        self.assertEqual(self.path / COMPOSED_FILE_NAME, output)
        overlay = (self.path / OVERLAY_FILE_NAME).read_text(encoding="utf-8")
        self.assertIn("PlayResX: 800", overlay)
        self.assertIn("isReady()", overlay)
        self.assertEqual(str(self.path), str(run.call_args.kwargs["cwd"]))
        video_command = run.call_args_list[0].args[0]
        self.assertIn("pad=800:400:0:0:color=black,subtitles=overlay.ass", video_command)

    def test_writes_a_first_action_thumbnail_with_run_metadata(self):
        run = Mock(return_value=subprocess.CompletedProcess([], 0))

        compose(self.path, run=run)

        self.assertEqual(2, run.call_count)
        video_command = run.call_args_list[0].args[0]
        self.assertIn("title=test_composed_video", video_command)
        self.assertTrue(any(argument.startswith("creation_time=") for argument in video_command))
        self.assertTrue(any(argument.startswith("comment=Created by BuiltBroken MC Mod TestKit")
                            for argument in video_command))
        self.assertTrue(any("FFmpeg/libx264" in argument for argument in video_command))

        thumbnail_command = run.call_args_list[1].args[0]
        self.assertEqual("1.500", thumbnail_command[thumbnail_command.index("-ss") + 1])
        self.assertEqual("composed_thumbnail.jpg", thumbnail_command[-1])
        thumbnail_overlay = (self.path / "thumbnail.ass").read_text(encoding="utf-8")
        self.assertIn("test_composed_video", thumbnail_overlay)
        self.assertIn("1970-01-01 00:16 UTC", thumbnail_overlay)
        metadata = json.loads((self.path / "recording.json").read_text(encoding="utf-8"))
        self.assertEqual("BuiltBroken MC Mod TestKit", metadata["created_by"])
        self.assertEqual("first_action", metadata["thumbnail_source"])
        self.assertEqual("isReady", metadata["thumbnail_action"])
        self.assertEqual(1.5, metadata["thumbnail_time_seconds"])

    def test_missing_event_logs_still_produce_an_overlay(self):
        (self.path / "inputs.jsonl").unlink()
        (self.path / "actions.jsonl").unlink()

        run = Mock(return_value=subprocess.CompletedProcess([], 0))
        compose(self.path, run=run)

        self.assertTrue((self.path / OVERLAY_FILE_NAME).exists())
        thumbnail_command = run.call_args_list[1].args[0]
        self.assertEqual("0.000", thumbnail_command[thumbnail_command.index("-ss") + 1])
        metadata = json.loads((self.path / "recording.json").read_text(encoding="utf-8"))
        self.assertEqual("video_start", metadata["thumbnail_source"])

    def test_failed_ffmpeg_raises(self):
        run = Mock(return_value=subprocess.CompletedProcess([], 1))

        with self.assertRaises(RuntimeError):
            compose(self.path, run=run)

    def test_missing_recording_metadata_is_reported(self):
        (self.path / "recording.json").unlink()

        with self.assertRaises(FileNotFoundError):
            compose(self.path, run=Mock())


@unittest.skipUnless(shutil.which("ffmpeg"), "ffmpeg is not installed")
class ComposeWithFfmpegTest(unittest.TestCase):
    def test_renders_a_video_with_room_for_the_panels(self):
        with tempfile.TemporaryDirectory() as name:
            path = Path(name)
            subprocess.run(
                ["ffmpeg", "-y", "-loglevel", "error", "-f", "lavfi", "-i", "testsrc=size=320x240:rate=10:duration=2",
                 "-pix_fmt", "yuv420p", str(path / "recording.mkv")], check=True)
            (path / "recording.json").write_text(json.dumps({
                "video": "recording.mkv", "width": 320, "height": 240, "start_epoch": 1000.0, "stop_epoch": 1002.0,
                "test_name": "test_ffmpeg_thumbnail", "recording_mode": "desktop",
            }), encoding="utf-8")
            write_lines(path / "inputs.jsonl", [
                {"t": 1000.2, "type": "mouse_move", "x": 100, "y": 100},
                {"t": 1000.8, "type": "mouse_down", "button": "left", "x": 100, "y": 100},
                {"t": 1001.0, "type": "key_down", "key": "W"},
            ])
            write_lines(path / "actions.jsonl", [
                {"t": 1000.3, "type": "section", "phase": "start", "id": "a", "title": "World Setup"},
                {"t": 1000.4, "type": "highlight", "phase": "start", "id": "b", "label": "Output",
                 "boxes": [[10, 20, 26, 36]]},
                {"t": 1000.5, "type": "thrift", "method": "isReady", "args": [], "result": "True", "duration_ms": 1.5},
            ])

            output = compose(path)

            info = subprocess.run(["ffmpeg", "-hide_banner", "-i", str(output)], capture_output=True, text=True).stderr
            self.assertIsNotNone(re.search(r"\b800x400\b", info), info)
            self.assertRegex(info, r"title\s*:\s*test_ffmpeg_thumbnail")
            self.assertIn("creation_time", info)
            self.assertIn("Created by BuiltBroken MC Mod TestKit", info)
            self.assertIn("encoder", info)
            self.assertIn("libx264", info)
            thumbnail = path / "composed_thumbnail.jpg"
            self.assertTrue(thumbnail.is_file())
            self.assertGreater(thumbnail.stat().st_size, 0)


if __name__ == "__main__":
    unittest.main()
