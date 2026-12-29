import os
import stat
import subprocess
import tempfile
import unittest
from pathlib import Path


ENTRYPOINT = Path(__file__).resolve().parents[3] / "scripts" / "container-entrypoint.sh"
# Stands in for the game: creates what a run leaves behind, with whatever permissions the entrypoint set up.
FAKE_XVFB_RUN = """#!/bin/sh
mkdir -p .tests/client/logs
: > .tests/client/logs/latest.log
"""


@unittest.skipUnless(os.name == "posix", "File permissions of the container's Linux user need a POSIX system")
class ContainerEntrypointPermissionTest(unittest.TestCase):

	def setUp(self):
		root = tempfile.TemporaryDirectory()
		self.addCleanup(root.cleanup)
		self.root = Path(root.name)
		self.client = self.root / ".tests" / "client"
		# The repository may be checked out with Windows line endings; the Dockerfile strips them the same way.
		self.script = self.root / "entrypoint.sh"
		self.script.write_bytes(ENTRYPOINT.read_bytes().replace(b"\r\n", b"\n"))
		fake = self.root / "bin" / "xvfb-run"
		fake.parent.mkdir()
		fake.write_text(FAKE_XVFB_RUN)
		fake.chmod(0o755)

	def run_entrypoint(self):
		environment = dict(os.environ, PATH="{}{}{}".format(self.root / "bin", os.pathsep, os.environ["PATH"]),
				TESTKIT_SCREEN_WIDTH="1280", TESTKIT_SCREEN_HEIGHT="720", TESTKIT_BLOCK_OS_INPUT="false")
		subprocess.run(["sh", str(self.script)], cwd=str(self.root), env=environment, check=True,
				preexec_fn=lambda: os.umask(0o022))

	def assert_mode(self, expected, path):
		self.assertEqual(oct(expected), oct(stat.S_IMODE(path.stat().st_mode)), path)

	def test_folders_and_files_made_by_the_game_are_open_to_the_host_user(self):
		self.run_entrypoint()

		for folder in (self.client, self.client / "logs"):
			self.assert_mode(0o777, folder)
		for file in (self.client / "options.txt", self.client / "logs" / "latest.log"):
			self.assert_mode(0o666, file)

	def test_files_left_by_an_earlier_run_are_opened_to_the_host_user(self):
		saves = self.client / "saves"
		saves.mkdir(parents=True)
		level = saves / "level.dat"
		level.write_text("old")
		saves.chmod(0o755)
		level.chmod(0o644)

		self.run_entrypoint()

		self.assert_mode(0o777, saves)
		self.assert_mode(0o666, level)


if __name__ == "__main__":
	unittest.main()
