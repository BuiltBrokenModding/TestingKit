#!/usr/bin/env python3
"""Run the container checks in order, from the simplest to the most involved, and print one summary.

The order is the recommended one for a new machine or container engine: if an early step fails, later ones would only
repeat the same problem. Each step starts its own fresh container. Build the image first:

	podman build -t testkit-harness .

Use `--only main_menu navigation` to run some steps, or `--list` to see the step names. Reports and screenshots go to a
timestamped directory per step under `.tests`.
"""

import argparse
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "python" / "tools"))

import checkout_paths  # noqa: F401
from container_suite import SOURCE_ROOT, run_check  # noqa: F401  (also puts the Python source folders on the path)
import check_container_input
import check_container_main_menu
import check_container_navigation
import check_container_os_input
import check_container_screen_sizes
import check_container_video
import check_container_world
from container_harness import DEFAULT_IMAGE, DEFAULT_SCREEN
from harness_driver import log


def run_single(name, check, **options):
	return [run_check(name, check, **options)]


def run_os_input(**options):
	return [run_check(name, check_container_os_input.make_check(blocked), block_os_input=blocked, **options)
			for name, blocked in (("container_os_input_control", False), ("container_os_input_blocked", True))]


def run_screen_sizes(**options):
	reports = []
	for screen_size, window_size in check_container_screen_sizes.DEFAULT_CONFIGS:
		name = "container_size_{}x{}".format(*screen_size) + ("_window_{}x{}".format(*window_size) if window_size else "")
		reports.append(run_check(name, check_container_screen_sizes.make_check(screen_size, window_size),
				screen=screen_size, window=window_size, **{key: value for key, value in options.items() if key != "screen"}))
	return reports


STEPS = (
	("main_menu", lambda **o: run_single("container_main_menu", check_container_main_menu.check_main_menu, **o)),
	("navigation", lambda **o: run_single("container_navigation", check_container_navigation.check_navigation, **o)),
	("input", lambda **o: run_single("container_input", check_container_input.check_input, **o)),
	("os_input", run_os_input),
	("screen_sizes", run_screen_sizes),
	("video", lambda **o: run_single("container_video", check_container_video.check_video, block_os_input=True, **o)),
	("world", lambda **o: run_single("container_world", check_container_world.check_world, **o)),
)


def main(argv=None):
	names = [name for name, _ in STEPS]
	parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
	parser.add_argument("--only", nargs="+", choices=names, help="Run only these steps")
	parser.add_argument("--list", action="store_true", help="List the step names and exit")
	parser.add_argument("--image", default=DEFAULT_IMAGE, help="Image to run (default: %(default)s)")
	parser.add_argument("--engine", choices=("podman", "docker"), help="Container engine (default: podman, then docker)")
	parser.add_argument("--stop-on-failure", action="store_true", help="Stop after the first failing step")
	parser.add_argument("--overrides", type=Path, default=None, metavar="FOLDER",
			help="Folder copied over the game folder before each game starts (options.txt, config/, mods/, saves/)")
	parser.add_argument("--game-volume", action=argparse.BooleanOptionalAction, default=True,
			help="Mount the game folder into the output directory so its logs and crash reports reach the host")
	args = parser.parse_args(argv)
	if args.list:
		print("\n".join(names))
		return 0

	options = {"screen": DEFAULT_SCREEN, "image": args.image, "engine": args.engine, "overrides": args.overrides,
			"game_volume": args.game_volume}
	summary = []
	started = time.time()
	for name, step in STEPS:
		if args.only and name not in args.only:
			continue
		log("=== step {} ===".format(name))
		try:
			reports = step(**options)
			ok = all(report.ok for report in reports)
			detail = "{} checks".format(sum(len(report.results) for report in reports))
		except Exception as error:
			ok, detail = False, "{}: {}".format(type(error).__name__, error)
		summary.append((name, ok, detail))
		if not ok and args.stop_on_failure:
			break

	log("=== summary ({:.0f}s) ===".format(time.time() - started))
	for name, ok, detail in summary:
		log("{:<13} {}  {}".format(name, "PASS" if ok else "FAIL", detail))
	return 0 if summary and all(ok for _, ok, _ in summary) else 1


if __name__ == "__main__":
	sys.exit(main())
