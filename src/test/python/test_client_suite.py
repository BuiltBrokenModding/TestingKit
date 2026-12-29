import itertools
import json
import tempfile
import unittest
from pathlib import Path
from types import SimpleNamespace
from unittest import mock

import harness_test_utils
from client_suite import run_client_check, suite_main
from fake_game import FakeGame
from harness_test_utils import StartedClient
from harness_worlds import read_option


class Connection:
	"""Wraps the fake game so it can be used as a `with` block like a real `HarnessClient`."""

	def __init__(self, game):
		self.game = game

	def __enter__(self):
		return self.game

	def __exit__(self, exception_type, exception, traceback):
		return False


class FakeClient:
	"""A started client whose harness is a `FakeGame`; records whether it was waited for and stopped."""

	def __init__(self, output_directory, game_directory, wait_error=None):
		self.output_directory = Path(output_directory)
		self.game_directory = Path(game_directory)
		self.game = FakeGame()
		self.wait_error = wait_error
		self.stopped = 0
		self.waited_for = None

	def wait_until_ready(self, timeout=600):
		self.waited_for = timeout
		if self.wait_error is not None:
			raise self.wait_error

	def harness(self, timeout_ms=60_000):
		return Connection(self.game)

	def stop(self):
		self.stopped += 1


class ReadinessTest(unittest.TestCase):

	def started(self, exit_codes):
		process = mock.Mock()
		process.poll.side_effect = itertools.chain(exit_codes, itertools.repeat(None))
		return StartedClient(process, "token", 9090, Path("."), game_directory=Path("."))

	def probe(self, ready):
		probe = mock.MagicMock()
		probe.__enter__.return_value = probe
		probe.isReady.side_effect = ready
		return probe

	def test_returns_as_soon_as_the_harness_reports_ready(self):
		client = self.started([None] * 5)
		probes = [self.probe([False]), self.probe([True])]

		with mock.patch.object(harness_test_utils, "HarnessClient", side_effect=probes) as connect, \
				mock.patch("time.sleep"):
			client.wait_until_ready(timeout=60)

		self.assertEqual(2, connect.call_count)
		self.assertEqual(("127.0.0.1", 9090, "token"), connect.call_args.args)

	def test_connection_errors_are_retried(self):
		client = self.started([None] * 5)
		with mock.patch.object(harness_test_utils, "HarnessClient",
				side_effect=[ConnectionRefusedError("not yet"), self.probe([True])]) as connect, \
				mock.patch("time.sleep"):
			client.wait_until_ready(timeout=60)

		self.assertEqual(2, connect.call_count)

	def test_a_client_that_exited_fails_fast_with_its_exit_code(self):
		client = self.started([None, 3])

		with mock.patch.object(harness_test_utils, "HarnessClient", side_effect=ConnectionRefusedError()), \
				mock.patch("time.sleep"):
			with self.assertRaisesRegex(RuntimeError, "exit code 3"):
				client.wait_until_ready(timeout=60)

	def test_never_becoming_ready_times_out(self):
		client = self.started([None] * 50)

		with mock.patch.object(harness_test_utils, "HarnessClient", side_effect=ConnectionRefusedError()), \
				mock.patch("time.sleep"):
			with self.assertRaises(TimeoutError):
				client.wait_until_ready(timeout=0.05, interval=0.01)

	def test_game_directory_is_kept_on_the_client(self):
		self.assertEqual(Path("saves-here"), StartedClient(mock.Mock(), "t", 1, Path("."), game_directory=Path("saves-here")).game_directory)


class RunClientCheckTest(unittest.TestCase):

	def setUp(self):
		patcher = mock.patch("time.sleep")
		patcher.start()
		self.addCleanup(patcher.stop)
		self._directory = tempfile.TemporaryDirectory()
		self.addCleanup(self._directory.cleanup)
		self.root = Path(self._directory.name)
		self.output = self.root / "output"
		self.output.mkdir()
		self.game_directory = self.root / "game"
		self.client = FakeClient(self.output, self.game_directory)
		self.started_with = {}

	def start(self, name, **arguments):
		self.started_with = dict(arguments, name=name)
		return self.client

	def run_check(self, check, **options):
		return run_client_check("example", check, game_directory=self.game_directory, start=self.start,
				pause=0, **options)

	def test_the_check_runs_against_the_started_client_and_the_report_is_saved(self):
		seen = {}

		def check(client, harness, driver, report):
			seen.update(client=client, harness=harness)
			report.check("ran", True)

		report = self.run_check(check)

		self.assertTrue(report.ok)
		self.assertIs(self.client, seen["client"])
		self.assertIs(self.client.game, seen["harness"])
		saved = json.loads((self.output / "report.json").read_text(encoding="utf-8"))
		self.assertTrue(saved["ok"])
		self.assertEqual(1, self.client.stopped)

	def test_start_arguments_are_passed_through(self):
		self.run_check(lambda client, harness, driver, report: report.check("ran", True), port=9123,
				gradle_arguments=("-PmcWidth=800",))

		self.assertEqual("example", self.started_with["name"])
		self.assertEqual(9123, self.started_with["port"])
		self.assertEqual(("-PmcWidth=800",), self.started_with["gradle_arguments"])
		self.assertEqual(self.game_directory, self.started_with["game_directory"])

	def test_the_client_is_waited_for_with_the_ready_timeout(self):
		self.run_check(lambda client, harness, driver, report: report.check("ran", True), ready_timeout=42)

		self.assertEqual(42, self.client.waited_for)

	def test_an_exception_in_the_check_fails_the_report_and_still_stops_the_client(self):
		def check(client, harness, driver, report):
			raise RuntimeError("boom")

		with mock.patch("traceback.print_exc"):
			report = self.run_check(check)

		self.assertFalse(report.ok)
		self.assertIn("RuntimeError: boom", report.results[-1]["detail"])
		self.assertTrue((self.output / "report.json").is_file())
		self.assertEqual(1, self.client.stopped)

	def test_a_screenshot_is_taken_after_an_error(self):
		def check(client, harness, driver, report):
			raise RuntimeError("boom")

		with mock.patch("traceback.print_exc"):
			self.run_check(check)

		self.assertEqual(1, len(list(self.output.glob("*after_error.png"))))

	def test_the_client_keeps_running_when_asked(self):
		self.run_check(lambda client, harness, driver, report: report.check("ran", True), keep_running=True)

		self.assertEqual(0, self.client.stopped)

	def test_a_client_that_never_gets_ready_is_stopped_and_the_error_propagates(self):
		self.client.wait_error = TimeoutError("never ready")

		with self.assertRaises(TimeoutError):
			self.run_check(lambda client, harness, driver, report: report.check("ran", True))

		self.assertEqual(1, self.client.stopped)

	def test_options_are_set_for_the_run_and_restored_afterwards(self):
		self.game_directory.mkdir()
		options = self.game_directory / "options.txt"
		options.write_text("fov:70\n", encoding="utf-8")
		seen = {}

		def check(client, harness, driver, report):
			seen["tutorial"] = read_option(options.read_text(encoding="utf-8"), "tutorialStep")
			seen["pause"] = read_option(options.read_text(encoding="utf-8"), "pauseOnLostFocus")
			report.check("ran", True)

		self.run_check(check)

		self.assertEqual("none", seen["tutorial"])
		self.assertEqual("false", seen["pause"])
		self.assertEqual("fov:70\n", options.read_text(encoding="utf-8"))

	def test_extra_options_can_be_added_or_overridden(self):
		seen = {}
		options = self.game_directory / "options.txt"

		def check(client, harness, driver, report):
			text = options.read_text(encoding="utf-8")
			seen["lang"] = read_option(text, "lang")
			seen["tutorial"] = read_option(text, "tutorialStep")
			report.check("ran", True)

		self.run_check(check, options={"lang": "en_us", "tutorialStep": "movement"})

		self.assertEqual({"lang": "en_us", "tutorial": "movement"}, seen)
		self.assertFalse(options.exists())


class SuiteMainTest(unittest.TestCase):

	def test_exit_code_follows_the_report(self):
		for ok, expected in ((True, 0), (False, 1)):
			with self.subTest(ok=ok), mock.patch("client_suite.run_client_check",
					return_value=SimpleNamespace(ok=ok)) as run:
				code = suite_main("example", lambda *arguments: None,
						argv=["--port", "9123", "--keep-running", "--gradle-arg=-PmcWidth=800"])

				self.assertEqual(expected, code)
				arguments = run.call_args.kwargs
				self.assertEqual(9123, arguments["port"])
				self.assertTrue(arguments["keep_running"])
				self.assertEqual(("-PmcWidth=800",), arguments["gradle_arguments"])


if __name__ == "__main__":
	unittest.main()
