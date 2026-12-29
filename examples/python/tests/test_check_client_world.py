import tempfile
import unittest
from pathlib import Path
from types import SimpleNamespace
from unittest import mock

from check_client_world import DEFAULT_WORLD_NAME, main, make_check
from client_suite import run_client_check
from fake_game import FakeGame
from test_client_suite import FakeClient


class CheckClientWorldTest(unittest.TestCase):
	"""Runs the example check end to end: runner, steps and fake game together."""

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
		self.game = FakeGame(game_directory=self.game_directory)

	def run_example(self, world_name="demo"):
		client = FakeClient(self.output, self.game_directory)
		client.game = self.game
		return run_client_check("client_world", make_check(world_name), game_directory=self.game_directory,
				start=lambda name, **arguments: client, pause=0)

	def test_the_first_run_creates_the_world_and_saves_it(self):
		report = self.run_example()

		failed = [result["check"] for result in report.results if not result["passed"]]
		self.assertTrue(report.ok, failed)
		self.assertTrue((self.game_directory / "saves" / "demo" / "level.dat").is_file())
		self.assertEqual(["demo"], [world["name"] for world in self.game.worlds])
		self.assertEqual(6, len(self.game.commands))

	def test_the_second_run_opens_the_saved_world_instead_of_creating_another(self):
		self.run_example()

		report = self.run_example()

		self.assertTrue(report.ok)
		self.assertEqual(1, len(self.game.worlds))
		self.assertIn("world 'demo' was opened", [result["check"] for result in report.results])


class MainTest(unittest.TestCase):

	def test_the_world_option_reaches_the_check_and_the_exit_code_follows_the_report(self):
		for ok, expected in ((True, 0), (False, 1)):
			with self.subTest(ok=ok), mock.patch("check_client_world.make_check") as make, \
					mock.patch("client_suite.run_client_check", return_value=SimpleNamespace(ok=ok)) as run:
				code = main(["--world", "my world", "--port", "9123"])

				make.assert_called_once_with("my world")
				self.assertEqual(expected, code)
				self.assertEqual(9123, run.call_args.kwargs["port"])

	def test_the_default_world_name_is_used_without_the_option(self):
		with mock.patch("check_client_world.make_check") as make, \
				mock.patch("client_suite.run_client_check", return_value=SimpleNamespace(ok=True)):
			main([])

		make.assert_called_once_with(DEFAULT_WORLD_NAME)


if __name__ == "__main__":
	unittest.main()
