import socketserver
import struct
import tempfile
import threading
import unittest
import zlib
from pathlib import Path

from capture_harness_screenshot import HarnessScreenshotError, download_screenshot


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
        self.server.empty_args = _read_exact(self.rfile, 1) == b"\x00"

        response = bytearray(struct.pack(">I", 0x80010002))
        response.extend(_write_string(b"takeScreenshot"))
        response.extend(struct.pack(">i", sequence_id))
        response.extend(b"\x0b")
        response.extend(struct.pack(">h", 0))
        response.extend(_write_string(self.server.screenshot))
        response.extend(b"\x00")
        self.wfile.write(response)
        self.wfile.flush()


class HarnessScreenshotClientTest(unittest.TestCase):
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
                self.assertTrue(server.empty_args)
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