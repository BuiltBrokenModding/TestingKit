"""Shared runner for checks against a local Forge client: start it, run one check function, save the report, stop it.

A check function has the signature `check(client, harness, driver, report)`: the `StartedClient`, a connected harness,
a `HarnessDriver` and a `CheckReport`. Build the steps from `harness_steps` inside it:

	steps = HarnessSteps(harness, driver, report, game_directory=client.game_directory)

A check script calls `suite_main`, which makes it a command line tool:

	python check_my_mod.py --port 9092 --gradle-arg=-PmcWidth=1280

A script that needs options of its own builds the parser with `build_parser`, adds them, parses, and passes the result to
`run_from_args`.

The runner starts `runClient` through the repository's Gradle wrapper (a fresh launch token per run, operating system
input blocked), sets `tutorialStep:none` and `pauseOnLostFocus:false` in the game's `options.txt` for the run and puts
the original file back afterwards, writes `report.json` and screenshots into a timestamped folder under `.tests`, and
stops the client unless `--keep-running` is given. The container equivalent is `container_suite`.
"""

import argparse
import sys
import time
import traceback
from pathlib import Path

if __package__:
	from .harness_driver import CheckReport, HarnessDriver, log
	from .harness_test_utils import (CLIENT_GAME_DIRECTORY, DEFAULT_CLIENT_PORT, DEFAULT_TEST_OUTPUT_ROOT, PROJECT_ROOT,
		start_client)
	from .harness_worlds import temporary_options
else:
	from harness_driver import CheckReport, HarnessDriver, log
	from harness_test_utils import (CLIENT_GAME_DIRECTORY, DEFAULT_CLIENT_PORT, DEFAULT_TEST_OUTPUT_ROOT, PROJECT_ROOT,
		start_client)
	from harness_worlds import temporary_options


# The tutorial hint would otherwise cover screenshots, and a window that lost focus would pause the world.
DEFAULT_OPTIONS = {"tutorialStep": "none", "pauseOnLostFocus": "false"}


def run_client_check(name, check, port=DEFAULT_CLIENT_PORT, game_directory=None, repository_root=PROJECT_ROOT,
		options=None, pause=1.0, keep_running=False, ready_timeout=600, gradle_arguments=(),
		output_root=DEFAULT_TEST_OUTPUT_ROOT, start=start_client):
	"""Start a client, run `check`, save `report.json` and return the report. The client is stopped unless `keep_running`.

	`game_directory` is the client's game folder (default: `.tests/client` under `repository_root`, where `runClient`
	runs). `options` are `options.txt` values applied over `DEFAULT_OPTIONS` for the run. A client that never becomes
	ready is stopped and the error is raised after a failed report is saved. `start` replaces `start_client` in tests.
	"""
	if repository_root is None:
		raise ValueError("repository_root is required to start a client from an installed Python package")
	game_directory = Path(repository_root) / CLIENT_GAME_DIRECTORY if game_directory is None else Path(game_directory)
	with temporary_options(game_directory, **dict(DEFAULT_OPTIONS, **(options or {}))):
		started = time.time()
		log("starting the client for {} on port {}".format(name, port))
		client = start(name, port=port, gradle_arguments=gradle_arguments, output_root=output_root,
				repository_root=repository_root, game_directory=game_directory)
		report = CheckReport(name, client.output_directory)
		try:
			try:
				client.wait_until_ready(timeout=ready_timeout)
			except Exception as error:
				report.fail_with_exception("the harness became ready", error)
				report.save()
				raise
			log("harness ready after {:.0f}s; output {}".format(time.time() - started, client.output_directory))
			with client.harness() as harness:
				driver = HarnessDriver(harness, client.output_directory, pause=pause)
				try:
					check(client, harness, driver, report)
				except Exception as error:
					traceback.print_exc()
					report.fail_with_exception("{} finished without an unexpected error".format(name), error)
					try:
						driver.screenshot("after_error")
					except Exception:
						pass
			report.save()
		finally:
			if not keep_running:
				client.stop()
	return report


def build_parser(description=None):
	"""The standard command line of a check script; add options of your own before parsing."""
	parser = argparse.ArgumentParser(description=sys.modules["__main__"].__doc__ if description is None else description,
			formatter_class=argparse.RawDescriptionHelpFormatter)
	parser.add_argument("--port", type=int, default=DEFAULT_CLIENT_PORT,
			help="Harness port of the client (default: %(default)s)")
	parser.add_argument("--game-directory", type=Path, default=None, metavar="FOLDER",
			help="The client's game folder (default: .tests/client under the repository)")
	parser.add_argument("--repository-root", type=Path, default=PROJECT_ROOT, metavar="FOLDER",
			help="Folder holding the Gradle wrapper that starts the client (default: %(default)s)")
	parser.add_argument("--output-root", type=Path, default=DEFAULT_TEST_OUTPUT_ROOT, metavar="FOLDER",
			help="Folder that receives the timestamped output folder (default: %(default)s)")
	parser.add_argument("--pause", type=float, default=1.0, help="Seconds to wait after each click (default: %(default)s)")
	parser.add_argument("--ready-timeout", type=float, default=600,
			help="Seconds to wait for the harness (default: %(default)s)")
	parser.add_argument("--gradle-arg", action="append", default=[], metavar="ARG",
			help="Extra Gradle argument for runClient, for example --gradle-arg=-PmcWidth=1280 (repeatable)")
	parser.add_argument("--keep-running", action="store_true", help="Leave the client running afterwards")
	return parser


def run_from_args(name, check, args):
	"""Run `check` with the options parsed by `build_parser`; returns 0 when every check passed and 1 otherwise."""
	report = run_client_check(name, check, port=args.port, game_directory=args.game_directory,
			repository_root=args.repository_root, pause=args.pause, keep_running=args.keep_running,
			ready_timeout=args.ready_timeout, gradle_arguments=tuple(args.gradle_arg), output_root=args.output_root)
	return 0 if report.ok else 1


def suite_main(name, check, argv=None):
	"""Command line entry point for a check script; returns 0 when every check passed and 1 otherwise."""
	return run_from_args(name, check, build_parser().parse_args(argv))
