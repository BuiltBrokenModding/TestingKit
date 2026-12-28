#!/usr/bin/env python3
"""Download a PNG screenshot from a running Minecraft TestKit harness."""

import argparse
import os
import re
import socket
import struct
import sys
import zlib
from datetime import datetime
from pathlib import Path


DEFAULT_HOST = "127.0.0.1"
DEFAULT_PORT = 9090
DEFAULT_TEST_NAME = "test_screenshot"
DEFAULT_TEST_OUTPUT_ROOT = Path(".tests")
SOCKET_TIMEOUT_SECONDS = 30
MAX_BINARY_LENGTH = 128 * 1024 * 1024
MAX_COLLECTION_SIZE = 1_000_000
PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"
THRIFT_VERSION_1 = 0x80010000

T_STOP = 0
T_BOOL = 2
T_BYTE = 3
T_DOUBLE = 4
T_I16 = 6
T_I32 = 8
T_I64 = 10
T_STRING = 11
T_STRUCT = 12
T_MAP = 13
T_SET = 14
T_LIST = 15

MESSAGE_REPLY = 2
MESSAGE_EXCEPTION = 3


class HarnessScreenshotError(Exception):
	"""Raised when the harness response cannot be saved as a PNG."""


def create_test_output_directory(test_name, output_root=DEFAULT_TEST_OUTPUT_ROOT, now=None):
	if not isinstance(test_name, str) or re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9_-]*", test_name) is None:
		raise ValueError("Screenshot test name must contain only letters, numbers, underscores, and hyphens")

	timestamp = datetime.now() if now is None else now
	output_root = Path(output_root).expanduser()
	output_root.mkdir(parents=True, exist_ok=True)
	base_name = "{}_{}".format(test_name, timestamp.strftime("%Y_%m_%d_%H%M"))
	output_directory = output_root / base_name
	suffix = 2
	while True:
		try:
			output_directory.mkdir()
			return output_directory
		except FileExistsError:
			output_directory = output_root / "{}_{}".format(base_name, suffix)
			suffix += 1


def screenshot_output_path(test_name=DEFAULT_TEST_NAME, output_directory=None, image_name="latest.png",
		output_root=DEFAULT_TEST_OUTPUT_ROOT, now=None):
	if not isinstance(image_name, str) or re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9_-]*(?:\.png)?", image_name,
			re.IGNORECASE) is None:
		raise ValueError("Screenshot image name must contain only letters, numbers, underscores, and hyphens, with an optional .png extension")
	if not image_name.lower().endswith(".png"):
		image_name += ".png"

	if output_directory is None:
		output_directory = create_test_output_directory(test_name, output_root, now)
	else:
		output_directory = Path(output_directory).expanduser()
		output_directory.mkdir(parents=True, exist_ok=True)
	return output_directory / image_name


def _read_exact(connection, size):
	if size < 0 or size > MAX_BINARY_LENGTH:
		raise HarnessScreenshotError("Harness response contains an invalid length")
	data = bytearray()
	while len(data) < size:
		chunk = connection.recv(size - len(data))
		if not chunk:
			raise HarnessScreenshotError("Harness closed the connection before completing its response")
		data.extend(chunk)
	return bytes(data)


def _read_i16(connection):
	return struct.unpack(">h", _read_exact(connection, 2))[0]


def _read_i32(connection):
	return struct.unpack(">i", _read_exact(connection, 4))[0]


def _read_binary(connection):
	length = _read_i32(connection)
	if length < 0 or length > MAX_BINARY_LENGTH:
		raise HarnessScreenshotError("Harness response contains an invalid binary length")
	return _read_exact(connection, length)


def _read_field_begin(connection):
	field_type = _read_exact(connection, 1)[0]
	if field_type == T_STOP:
		return field_type, None
	return field_type, _read_i16(connection)


def _skip(connection, field_type):
	if field_type in (T_BOOL, T_BYTE):
		_read_exact(connection, 1)
	elif field_type == T_DOUBLE or field_type == T_I64:
		_read_exact(connection, 8)
	elif field_type == T_I16:
		_read_exact(connection, 2)
	elif field_type == T_I32:
		_read_exact(connection, 4)
	elif field_type == T_STRING:
		_read_binary(connection)
	elif field_type == T_STRUCT:
		while True:
			child_type, _ = _read_field_begin(connection)
			if child_type == T_STOP:
				return
			_skip(connection, child_type)
	elif field_type == T_MAP:
		key_type, value_type = _read_exact(connection, 2)
		size = _read_i32(connection)
		if size < 0 or size > MAX_COLLECTION_SIZE:
			raise HarnessScreenshotError("Harness response contains an invalid map size")
		for _ in range(size):
			_skip(connection, key_type)
			_skip(connection, value_type)
	elif field_type in (T_SET, T_LIST):
		element_type = _read_exact(connection, 1)[0]
		size = _read_i32(connection)
		if size < 0 or size > MAX_COLLECTION_SIZE:
			raise HarnessScreenshotError("Harness response contains an invalid collection size")
		for _ in range(size):
			_skip(connection, element_type)
	else:
		raise HarnessScreenshotError("Harness response contains an unknown Thrift field type")


def _read_message_begin(connection):
	word = struct.unpack(">I", _read_exact(connection, 4))[0]
	if word & 0xFFFF0000 == THRIFT_VERSION_1:
		message_type = word & 0xFF
		method = _read_binary(connection).decode("utf-8")
		sequence_id = _read_i32(connection)
	else:
		if word > MAX_BINARY_LENGTH:
			raise HarnessScreenshotError("Harness response contains an invalid method name length")
		method = _read_exact(connection, word).decode("utf-8")
		message_type = _read_exact(connection, 1)[0]
		sequence_id = _read_i32(connection)
	return method, message_type, sequence_id


def _read_application_exception(connection):
	message = ""
	exception_type = None
	while True:
		field_type, field_id = _read_field_begin(connection)
		if field_type == T_STOP:
			break
		if field_id == 1 and field_type == T_STRING:
			message = _read_binary(connection).decode("utf-8", errors="replace")
		elif field_id == 2 and field_type == T_I32:
			exception_type = _read_i32(connection)
		else:
			_skip(connection, field_type)
	if message:
		return message
	return "Thrift application exception {}".format(exception_type)


def _read_endpoint_unavailable(connection, endpoint):
	reason = "endpoint is unavailable"
	while True:
		field_type, field_id = _read_field_begin(connection)
		if field_type == T_STOP:
			break
		if field_type == T_STRING and field_id in (1, 2):
			value = _read_binary(connection).decode("utf-8", errors="replace")
			if field_id == 1:
				endpoint = value
			else:
				reason = value
		else:
			_skip(connection, field_type)
	return "{} is unavailable: {}".format(endpoint, reason)


def _read_invalid_screenshot_region(connection):
	reason = "coordinates are outside the active framebuffer"
	while True:
		field_type, field_id = _read_field_begin(connection)
		if field_type == T_STOP:
			break
		if field_id == 1 and field_type == T_STRING:
			reason = _read_binary(connection).decode("utf-8", errors="replace")
		else:
			_skip(connection, field_type)
	return "Invalid screenshot region: {}".format(reason)


def _request_screenshot(host, port, token, region=None):
	token_bytes = token.encode("utf-8")
	if len(token_bytes) > MAX_BINARY_LENGTH:
		raise ValueError("Harness token is too long")
	method = b"takeScreenshot" if region is None else b"takeScreenshotRegion"
	sequence_id = 1
	request = bytearray(struct.pack(">i", len(token_bytes)))
	request.extend(token_bytes)
	request.extend(struct.pack(">I", THRIFT_VERSION_1 | 1))
	request.extend(struct.pack(">i", len(method)))
	request.extend(method)
	request.extend(struct.pack(">i", sequence_id))
	if region is not None:
		for field_id, coordinate in enumerate(region, start=1):
			request.append(T_I32)
			request.extend(struct.pack(">h", field_id))
			request.extend(struct.pack(">i", coordinate))
	request.append(T_STOP)

	with socket.create_connection((host, port), SOCKET_TIMEOUT_SECONDS) as connection:
		connection.settimeout(SOCKET_TIMEOUT_SECONDS)
		connection.sendall(request)
		response_method, message_type, response_sequence_id = _read_message_begin(connection)
		if response_method != method.decode("ascii") or response_sequence_id != sequence_id:
			raise HarnessScreenshotError("Harness returned a mismatched Thrift response")
		if message_type == MESSAGE_EXCEPTION:
			raise HarnessScreenshotError(_read_application_exception(connection))
		if message_type != MESSAGE_REPLY:
			raise HarnessScreenshotError("Harness returned an unexpected Thrift message type")

		screenshot = None
		unavailable = None
		invalid_region = None
		while True:
			field_type, field_id = _read_field_begin(connection)
			if field_type == T_STOP:
				break
			if field_id == 0 and field_type == T_STRING:
				screenshot = _read_binary(connection)
			elif field_id == 1 and field_type == T_STRUCT:
				unavailable = _read_endpoint_unavailable(connection, response_method)
			elif field_id == 2 and field_type == T_STRUCT:
				invalid_region = _read_invalid_screenshot_region(connection)
			else:
				_skip(connection, field_type)
		if unavailable is not None:
			raise HarnessScreenshotError(unavailable)
		if invalid_region is not None:
			raise HarnessScreenshotError(invalid_region)
		if screenshot is None:
			raise HarnessScreenshotError("Harness response did not contain screenshot bytes")
		return screenshot


def _validate_png(image):
	if not image.startswith(PNG_SIGNATURE):
		raise HarnessScreenshotError("Harness response is not a PNG image")

	offset = len(PNG_SIGNATURE)
	seen_header = False
	seen_image_data = False
	image_data_ended = False
	while offset < len(image):
		if len(image) - offset < 12:
			raise HarnessScreenshotError("PNG response ends inside a chunk")
		chunk_length = struct.unpack(">I", image[offset:offset + 4])[0]
		chunk_type = image[offset + 4:offset + 8]
		chunk_start = offset + 8
		chunk_end = chunk_start + chunk_length
		crc_end = chunk_end + 4
		if chunk_length > MAX_BINARY_LENGTH or crc_end > len(image):
			raise HarnessScreenshotError("PNG response contains an invalid chunk length")
		chunk_data = image[chunk_start:chunk_end]
		actual_crc = zlib.crc32(chunk_type + chunk_data) & 0xFFFFFFFF
		expected_crc = struct.unpack(">I", image[chunk_end:crc_end])[0]
		if actual_crc != expected_crc:
			raise HarnessScreenshotError("PNG response contains an invalid chunk checksum")

		if not seen_header:
			if chunk_type != b"IHDR" or chunk_length != 13:
				raise HarnessScreenshotError("PNG response does not start with a valid IHDR chunk")
			width, height = struct.unpack(">II", chunk_data[:8])
			if width == 0 or height == 0:
				raise HarnessScreenshotError("PNG response has invalid image dimensions")
			seen_header = True
		elif chunk_type == b"IHDR":
			raise HarnessScreenshotError("PNG response contains multiple IHDR chunks")

		if chunk_type == b"IDAT":
			if image_data_ended:
				raise HarnessScreenshotError("PNG response has non-consecutive IDAT chunks")
			seen_image_data = True
		elif seen_image_data and chunk_type != b"IEND":
			image_data_ended = True

		offset = crc_end
		if chunk_type == b"IEND":
			if chunk_length != 0 or not seen_image_data or offset != len(image):
				raise HarnessScreenshotError("PNG response has an invalid IEND chunk")
			return

	raise HarnessScreenshotError("PNG response is missing its IEND chunk")


def download_screenshot(host, port, token, output_file, region=None):
	if not isinstance(host, str) or not host.strip():
		raise ValueError("Harness host must not be empty")
	if not isinstance(port, int) or port < 1 or port > 65535:
		raise ValueError("Harness port must be between 1 and 65535")
	if not isinstance(token, str) or not token.strip():
		raise ValueError("Harness launch token must not be empty")
	if output_file is None:
		raise ValueError("Screenshot output path must not be null")
	if region is not None:
		if not isinstance(region, (tuple, list)) or len(region) != 4 \
				or any(type(coordinate) is not int for coordinate in region):
			raise ValueError("Screenshot region must contain four integer framebuffer coordinates")
		if region[0] < 0 or region[1] < 0 or region[2] <= region[0] or region[3] <= region[1]:
			raise ValueError("Screenshot region must be a non-empty rectangle with non-negative coordinates")

	try:
		png = _request_screenshot(host, port, token, region)
	except (OSError, UnicodeDecodeError, struct.error) as error:
		raise HarnessScreenshotError("Could not read screenshot from harness: {}".format(error)) from error
	_validate_png(png)

	absolute_output = Path(output_file).expanduser().resolve()
	absolute_output.parent.mkdir(parents=True, exist_ok=True)
	absolute_output.write_bytes(png)
	return absolute_output


def main(argv=None):
	parser = argparse.ArgumentParser(description=__doc__)
	parser.add_argument("--host", default=DEFAULT_HOST, help="Harness host (default: %(default)s)")
	parser.add_argument("--port", type=int, default=DEFAULT_PORT, help="Harness port (default: %(default)s)")
	parser.add_argument("--test-name", default=DEFAULT_TEST_NAME,
			help="Name for a new timestamped directory under .tests when --output-dir is omitted (default: %(default)s)")
	output_target = parser.add_mutually_exclusive_group()
	output_target.add_argument("--output-dir", type=Path,
			help="Directory to reuse for captures; overrides the timestamped directory selected by --test-name")
	output_target.add_argument("--output", type=Path,
			help="Exact PNG destination; cannot be combined with --image-name")
	parser.add_argument("--image-name",
			help="PNG file name for the capture (default: latest.png; .png is added when omitted)")
	parser.add_argument("--region", type=int, nargs=4,
			metavar=("START_X", "START_Y", "END_X", "END_Y"),
			help="Capture this framebuffer-pixel rectangle; end coordinates are exclusive")
	args = parser.parse_args(argv)
	token = os.environ.get("TESTKIT_HARNESS_TOKEN")
	if token is None or not token.strip():
		parser.error("TESTKIT_HARNESS_TOKEN is not set or is empty")
	try:
		output_file = args.output
		if output_file is not None and args.image_name is not None:
			parser.error("--image-name cannot be combined with --output")
		if output_file is None:
			image_name = "latest.png" if args.image_name is None else args.image_name
			output_file = screenshot_output_path(args.test_name, args.output_dir, image_name)
		saved_file = download_screenshot(args.host, args.port, token, output_file, args.region)
	except (HarnessScreenshotError, OSError, ValueError) as error:
		parser.exit(1, "Error: {}\n".format(error))
	print("Saved PNG screenshot to {}".format(saved_file))
	return 0


if __name__ == "__main__":
	sys.exit(main())