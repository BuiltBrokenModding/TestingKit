"""Shared runner for container checks: start a container, run one check function, save the report, clean up.

A check function has the signature `check(container, harness, driver, report)`. Each check script calls `suite_main`
so it works as a command line tool:

	python src/test/python/check_container_main_menu.py --screen 1920x1080

The container is removed afterwards unless `--keep-running` is given; its log, screenshots, video, `report.json` and the
game's own folder (`game/logs`, `game/crash-reports`, saves) stay in the timestamped directory under `.tests`, because
that directory is mounted into the container. `--overrides FOLDER` copies a folder of options, config or mods over the
game folder before the game starts.
"""

import argparse
import os
import sys
import time
import traceback
from pathlib import Path

SOURCE_ROOT = Path(__file__).resolve().parents[3]
sys.path[:0] = [str(SOURCE_ROOT / "src" / "main" / "python"), str(SOURCE_ROOT / "src" / "generated" / "python"),
		str(SOURCE_ROOT / "src" / "test" / "python")]

from container_harness import (CONTAINER_HARNESS_PORT, DEFAULT_IMAGE, DEFAULT_SCREEN, TOKEN_ENVIRONMENT_VARIABLE,
		attach_container, start_container)
from harness_driver import CheckReport, HarnessDriver, log, validate_artifacts


def parse_size(text):
	"""Parse `WIDTHxHEIGHT` into a pair of whole numbers."""
	try:
		width, height = (int(part) for part in text.lower().split("x"))
	except ValueError as error:
		raise argparse.ArgumentTypeError("Expected WIDTHxHEIGHT, for example 1280x720") from error
	if width < 1 or height < 1:
		raise argparse.ArgumentTypeError("Sizes must be positive")
	return width, height


def check_artifacts(container, report):
	"""Record one check per file the run left behind: valid PNG and MP4 files, parseable JSON, and non-empty logs.

	The container log is saved first so it is part of the check, and a failure to save it is recorded rather than hidden.
	"""
	try:
		container.save_log()
	except Exception as error:
		report.fail_with_exception("container.log was saved", error)
	for result in validate_artifacts(container.output_directory, required=container.required_artifacts()):
		report.check("artifact {} is valid".format(result["path"]), result["ok"], result["detail"])


def run_check(name, check, screen=DEFAULT_SCREEN, window=None, block_os_input=False, image=DEFAULT_IMAGE, engine=None,
		pause=1.0, keep_running=False, ready_timeout=900, overrides=None, game_volume=True, attach=None):
	"""Start a container, run `check`, save `report.json` and return the report. The container is always removed.

	`attach` is `{"name", "port", "output_directory"}` of a container someone else started (Compose); the check then runs
	against it, the token comes from TESTKIT_HARNESS_TOKEN, and the container is left running.
	"""
	started = time.time()
	if attach is not None:
		token = os.environ.get(TOKEN_ENVIRONMENT_VARIABLE)
		if not token:
			raise SystemExit("Set {} to the token the container was started with".format(TOKEN_ENVIRONMENT_VARIABLE))
		log("attaching to container {} on port {} for {}".format(attach["name"], attach["port"], name))
		container = attach_container(attach["name"], token, attach["port"], attach["output_directory"], screen=screen,
				window=window, engine=engine, ready_timeout=ready_timeout, block_os_input=block_os_input)
	else:
		log("starting container for {} ({}x{} screen)".format(name, *screen))
		container = start_container(name, screen=screen, window=window, block_os_input=block_os_input, image=image,
				engine=engine, ready_timeout=ready_timeout, overrides=overrides, game_volume=game_volume)
	log("harness ready after {:.0f}s; output {}".format(time.time() - started, container.output_directory))
	report = CheckReport(name, container.output_directory)
	report.note("screen", list(screen))
	report.note("window", list(container.window))
	report.note("blockOsInput", block_os_input)
	try:
		with container.harness() as harness:
			driver = HarnessDriver(harness, container.output_directory, pause=pause)
			try:
				check(container, harness, driver, report)
			except Exception as error:
				traceback.print_exc()
				report.fail_with_exception("{} finished without an unexpected error".format(name), error)
				try:
					driver.screenshot("after_error")
				except Exception:
					pass
	finally:
		try:
			check_artifacts(container, report)
		finally:
			report.save()
			if not keep_running:
				container.stop()
	return report


def suite_main(name, check, argv=None, default_screen=DEFAULT_SCREEN, default_block_os_input=False):
	parser = argparse.ArgumentParser(description=sys.modules["__main__"].__doc__,
			formatter_class=argparse.RawDescriptionHelpFormatter)
	parser.add_argument("--screen", type=parse_size, default=default_screen, metavar="WxH",
			help="Virtual display size (default: %(default)s)")
	parser.add_argument("--window", type=parse_size, default=None, metavar="WxH",
			help="Game window size (default: the display size)")
	parser.add_argument("--block-os-input", action=argparse.BooleanOptionalAction, default=default_block_os_input,
			help="Start the client with operating system input blocked")
	parser.add_argument("--image", default=DEFAULT_IMAGE, help="Image to run (default: %(default)s)")
	parser.add_argument("--engine", choices=("podman", "docker"), help="Container engine (default: podman, then docker)")
	parser.add_argument("--pause", type=float, default=1.0, help="Seconds to wait after each click (default: %(default)s)")
	parser.add_argument("--keep-running", action="store_true", help="Leave the container running afterwards")
	parser.add_argument("--overrides", type=Path, default=None, metavar="FOLDER",
			help="Folder copied over the game folder before the game starts (options.txt, config/, mods/, saves/)")
	parser.add_argument("--game-volume", action=argparse.BooleanOptionalAction, default=True,
			help="Mount the game folder into the output directory so its logs and crash reports reach the host")
	parser.add_argument("--attach", default=None, metavar="CONTAINER",
			help="Run against this already running container (for example one started by Compose) instead of starting "
					"one; needs --output-directory and TESTKIT_HARNESS_TOKEN, and leaves the container running")
	parser.add_argument("--port", type=int, default=CONTAINER_HARNESS_PORT,
			help="Host port of the attached container's harness (default: %(default)s)")
	parser.add_argument("--output-directory", type=Path, default=None, metavar="FOLDER",
			help="With --attach: the host folder the container mounts at /artifacts (its game folder is FOLDER/game)")
	args = parser.parse_args(argv)
	attach = None
	if args.attach:
		if args.output_directory is None:
			parser.error("--attach needs --output-directory")
		attach = {"name": args.attach, "port": args.port, "output_directory": args.output_directory}
	report = run_check(name, check, screen=args.screen, window=args.window, block_os_input=args.block_os_input,
			image=args.image, engine=args.engine, pause=args.pause, keep_running=args.keep_running,
			overrides=args.overrides, game_volume=args.game_volume, attach=attach)
	return 0 if report.ok else 1
