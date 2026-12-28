import socketserver
import struct
import tempfile
import threading
import unittest
import zlib
from contextlib import redirect_stdout
from datetime import datetime
from io import StringIO
from pathlib import Path
from unittest.mock import patch

import capture_harness_screenshot
from capture_harness_screenshot import HarnessScreenshotError, create_test_output_directory, download_screenshot, screenshot_output_path


def _read_exact(stream, size):
    data = stream.read(size)
    if len(data) != size:
        raise EOFError("unexpected end of request")
    return data


def _read_string(stream):
    length = struct.unpack(">i", _read_exact(stream, 4))[0]
    return _read_exact(stream, length)


def _write_string(value):
    return struct.pack(">i", len(value)) + value


def _png_chunk(name, data):
    return struct.pack(">I", len(data)) + name + data + struct.pack(">I", zlib.crc32(name + data) & 0xFFFFFFFF)


def _sample_png():
    ihdr = struct.pack(">IIBBBBB", 1, 1, 8, 2, 0, 0, 0)
    idat = zlib.compress(b"\x00\x33\x66\x99")
    return b"\x89PNG\r\n\x1a\n" + _png_chunk(b"IHDR", ihdr) + _png_chunk(b"IDAT", idat) + _png_chunk(b"IEND", b"")


class _ScreenshotHandler(socketserver.StreamRequestHandler):
    def handle(self):
        self.server.received_token = _read_string(self.rfile).decode("utf-8")
        message_word = struct.unpack(">I", _read_exact(self.rfile, 4))[0]
        self.server.request_type = message_word & 0xFF
        self.server.request_name = _read_string(self.rfile).decode("utf-8")
        sequence_id = struct.unpack(">i", _read_exact(self.rfile, 4))[0]
        self.server.request_sequence_id = sequence_id
        self.server.request_region = []
        expected_field_id = 1
        while True:
            field_type = _read_exact(self.rfile, 1)[0]
            if field_type == 0:
                break
            field_id = struct.unpack(">h", _read_exact(self.rfile, 2))[0]
            self.assert_field_type(field_type, 8)
            if field_id != expected_field_id:
                raise AssertionError("Unexpected Thrift argument field id: {}".format(field_id))
            self.server.request_region.append(struct.unpack(">i", _read_exact(self.rfile, 4))[0])
            expected_field_id += 1

        response = bytearray(struct.pack(">I", 0x80010002))
        response.extend(_write_string(self.server.request_name.encode("utf-8")))
        response.extend(struct.pack(">i", sequence_id))
        invalid_region_reason = getattr(self.server, "invalid_region_reason", None)
        if invalid_region_reason is None:
            response.extend(b"\x0b")
            response.extend(struct.pack(">h", 0))
            response.extend(_write_string(self.server.screenshot))
        else:
            response.extend(b"\x0c")
            response.extend(struct.pack(">h", 2))
            response.extend(b"\x0b")
            response.extend(struct.pack(">h", 1))
            response.extend(_write_string(invalid_region_reason.encode("utf-8")))
            response.extend(b"\x00")
        response.extend(b"\x00")
        self.wfile.write(response)
        self.wfile.flush()

    @staticmethod
    def assert_field_type(actual, expected):
        if actual != expected:
            raise AssertionError("Unexpected Thrift argument type: {}".format(actual))


class HarnessScreenshotClientTest(unittest.TestCase):
    def test_uses_requested_directory_and_image_name(self):
        with tempfile.TemporaryDirectory() as temp_directory:
            output_directory = Path(temp_directory) / "test_main_menu_2026_12_28_0743"

            first_capture = screenshot_output_path("test_main_menu", output_directory, "title.png")
            second_capture = screenshot_output_path("test_main_menu", output_directory, "singleplayer")

            self.assertEqual(output_directory / "title.png", first_capture)
            self.assertEqual(output_directory / "singleplayer.png", second_capture)
            self.assertEqual(first_capture.parent, second_capture.parent)
            self.assertTrue(output_directory.is_dir())

    def test_rejects_image_names_that_are_not_simple_png_names(self):
        with tempfile.TemporaryDirectory() as temp_directory:
            with self.assertRaisesRegex(ValueError, "image name"):
                screenshot_output_path("test_main_menu", temp_directory, "../outside.png")

    def test_cli_writes_named_captures_into_the_requested_directory(self):
        with tempfile.TemporaryDirectory() as temp_directory:
            output_directory = Path(temp_directory) / "test_main_menu"
            saved_paths = []

            def record_output(host, port, token, output_file, region=None):
                saved_paths.append(Path(output_file))
                return Path(output_file)

            with patch.dict("os.environ", {"TESTKIT_HARNESS_TOKEN": "test-token"}):
                with patch.object(capture_harness_screenshot, "download_screenshot", side_effect=record_output):
                    with redirect_stdout(StringIO()):
                        capture_harness_screenshot.main([
                            "--output-dir", str(output_directory), "--image-name", "main-menu-title"
                        ])
                        capture_harness_screenshot.main([
                            "--output-dir", str(output_directory), "--image-name", "singleplayer.png"
                        ])

            self.assertEqual([
                output_directory / "main-menu-title.png",
                output_directory / "singleplayer.png",
            ], saved_paths)

    def test_creates_timestamped_test_output_directory(self):
        timestamp = datetime(2026, 12, 28, 7, 43)
        with tempfile.TemporaryDirectory() as temp_directory:
            output_root = Path(temp_directory) / ".tests"

            output_directory = create_test_output_directory("test_main_menu", output_root, timestamp)

            self.assertEqual("test_main_menu_2026_12_28_0743", output_directory.name)
            self.assertTrue(output_directory.is_dir())

    def test_uses_a_new_directory_when_test_name_and_minute_repeat(self):
        timestamp = datetime(2026, 12, 28, 7, 43)
        with tempfile.TemporaryDirectory() as temp_directory:
            output_root = Path(temp_directory) / ".tests"

            first_directory = create_test_output_directory("test_main_menu", output_root, timestamp)
            second_directory = create_test_output_directory("test_main_menu", output_root, timestamp)

            self.assertEqual("test_main_menu_2026_12_28_0743", first_directory.name)
            self.assertEqual("test_main_menu_2026_12_28_0743_2", second_directory.name)
            self.assertTrue(second_directory.is_dir())

    def test_rejects_test_names_that_could_escape_output_root(self):
        with tempfile.TemporaryDirectory() as temp_directory:
            with self.assertRaisesRegex(ValueError, "test name"):
                create_test_output_directory("../outside", Path(temp_directory) / ".tests")

    def test_download_authenticates_and_saves_a_valid_png(self):
        server = socketserver.ThreadingTCPServer(("127.0.0.1", 0), _ScreenshotHandler)
        server.daemon_threads = True
        server.screenshot = _sample_png()
        server_thread = threading.Thread(target=server.serve_forever)
        server_thread.start()
        try:
            with tempfile.TemporaryDirectory() as temp_directory:
                output_file = Path(temp_directory) / "screenshots" / "capture.png"
                saved_file = download_screenshot("127.0.0.1", server.server_address[1], "test-token", output_file)

                self.assertEqual(output_file, saved_file)
                self.assertEqual(server.screenshot, saved_file.read_bytes())
                self.assertEqual("test-token", server.received_token)
                self.assertEqual("takeScreenshot", server.request_name)
                self.assertEqual(1, server.request_type)
                self.assertEqual(1, server.request_sequence_id)
                self.assertEqual([], server.request_region)
        finally:
            server.shutdown()
            server.server_close()
            server_thread.join()

    def test_downloads_requested_region_with_exclusive_end_coordinates(self):
        server = socketserver.ThreadingTCPServer(("127.0.0.1", 0), _ScreenshotHandler)
        server.daemon_threads = True
        server.screenshot = _sample_png()
        server_thread = threading.Thread(target=server.serve_forever)
        server_thread.start()
        try:
            with tempfile.TemporaryDirectory() as temp_directory:
                output_file = Path(temp_directory) / "screenshots" / "region.png"
                saved_file = download_screenshot("127.0.0.1", server.server_address[1], "test-token", output_file,
                        region=(4, 7, 10, 12))

                self.assertEqual(output_file, saved_file)
                self.assertEqual("takeScreenshotRegion", server.request_name)
                self.assertEqual([4, 7, 10, 12], server.request_region)
                self.assertEqual(server.screenshot, saved_file.read_bytes())
        finally:
            server.shutdown()
            server.server_close()
            server_thread.join()

    def test_reports_invalid_region_without_creating_output_file(self):
        server = socketserver.ThreadingTCPServer(("127.0.0.1", 0), _ScreenshotHandler)
        server.daemon_threads = True
        server.screenshot = b""
        server.invalid_region_reason = "Region exceeds framebuffer dimensions"
        server_thread = threading.Thread(target=server.serve_forever)
        server_thread.start()
        try:
            with tempfile.TemporaryDirectory() as temp_directory:
                output_file = Path(temp_directory) / "screenshots" / "region.png"
                with self.assertRaisesRegex(HarnessScreenshotError, "Region exceeds framebuffer dimensions"):
                    download_screenshot("127.0.0.1", server.server_address[1], "test-token", output_file,
                            region=(4, 7, 10, 12))
                self.assertFalse(output_file.exists())
        finally:
            server.shutdown()
            server.server_close()
            server_thread.join()

    def test_rejects_invalid_png_without_creating_output_file(self):
        server = socketserver.ThreadingTCPServer(("127.0.0.1", 0), _ScreenshotHandler)
        server.daemon_threads = True
        server.screenshot = b"not a PNG"
        server_thread = threading.Thread(target=server.serve_forever)
        server_thread.start()
        try:
            with tempfile.TemporaryDirectory() as temp_directory:
                output_file = Path(temp_directory) / "screenshots" / "capture.png"
                with self.assertRaises(HarnessScreenshotError):
                    download_screenshot("127.0.0.1", server.server_address[1], "test-token", output_file)
                self.assertFalse(output_file.exists())
        finally:
            server.shutdown()
            server.server_close()
            server_thread.join()


if __name__ == "__main__":
    unittest.main()