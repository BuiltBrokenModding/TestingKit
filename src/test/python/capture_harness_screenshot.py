#!/usr/bin/env python3
"""Download a PNG screenshot from a running Minecraft TestKit harness."""

import argparse
import os
import re
import struct
import sys
import zlib
from pathlib import Path

# Allow this repository example to run directly from a checkout.
SOURCE_ROOT = Path(__file__).resolve().parents[3]
sys.path[:0] = [str(SOURCE_ROOT / 'src' / 'main' / 'python'), str(SOURCE_ROOT / 'src' / 'generated' / 'python')]

from thrift.Thrift import TException
from harness_client import HarnessClient
from harness_test_utils import DEFAULT_TEST_OUTPUT_ROOT, create_test_output_directory
from testkit_harness.ttypes import EndpointUnavailable, InvalidScreenshotRegion


DEFAULT_HOST = "127.0.0.1"
DEFAULT_PORT = 9090
DEFAULT_TEST_NAME = "test_screenshot"
MAX_BINARY_LENGTH = 128 * 1024 * 1024
PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"


class HarnessScreenshotError(Exception):
	"""Raised when the harness response cannot be saved as a PNG."""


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
	if output_file is None:
		raise ValueError("Screenshot output path must not be null")
	if region is not None:
		if not isinstance(region, (tuple, list)) or len(region) != 4 \
				or any(type(coordinate) is not int for coordinate in region):
			raise ValueError("Screenshot region must contain four integer framebuffer coordinates")
		if region[0] < 0 or region[1] < 0 or region[2] <= region[0] or region[3] <= region[1]:
			raise ValueError("Screenshot region must be a non-empty rectangle with non-negative coordinates")

	try:
		with HarnessClient(host, port, token) as client:
			png = client.takeScreenshot() if region is None else client.takeScreenshotRegion(*region)
	except EndpointUnavailable as error:
		raise HarnessScreenshotError("{} is unavailable: {}".format(error.endpoint, error.reason)) from error
	except InvalidScreenshotRegion as error:
		raise HarnessScreenshotError("Invalid screenshot region: {}".format(error.reason)) from error
	except (OSError, TException) as error:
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