import tempfile
import unittest
from pathlib import Path

from harness_worlds import list_worlds, read_option, temporary_options, with_option, world_exists


def make_world(game_directory, name, with_level=True):
	folder = Path(game_directory) / "saves" / name
	folder.mkdir(parents=True)
	if with_level:
		(folder / "level.dat").write_bytes(b"data")


class WorldFolderTest(unittest.TestCase):

	def setUp(self):
		self._directory = tempfile.TemporaryDirectory()
		self.addCleanup(self._directory.cleanup)
		self.game = Path(self._directory.name)

	def test_a_world_exists_when_its_level_file_does(self):
		make_world(self.game, "alpha")

		self.assertTrue(world_exists(self.game, "alpha"))

	def test_a_folder_without_a_level_file_is_not_a_world(self):
		make_world(self.game, "broken", with_level=False)

		self.assertFalse(world_exists(self.game, "broken"))

	def test_a_missing_saves_folder_means_no_worlds(self):
		self.assertFalse(world_exists(self.game, "alpha"))
		self.assertEqual([], list_worlds(self.game))

	def test_worlds_are_listed_sorted_and_skip_broken_folders(self):
		make_world(self.game, "zulu")
		make_world(self.game, "alpha")
		make_world(self.game, "broken", with_level=False)

		self.assertEqual(["alpha", "zulu"], list_worlds(self.game))

	def test_world_names_cannot_escape_the_saves_folder(self):
		for name in ("", "..", "a/b", "a\\b"):
			with self.assertRaises(ValueError, msg=repr(name)):
				world_exists(self.game, name)


class OptionsTest(unittest.TestCase):

	def test_with_option_replaces_an_existing_line(self):
		self.assertEqual("a:1\ntutorialStep:none\n", with_option("a:1\ntutorialStep:movement\n", "tutorialStep", "none"))

	def test_with_option_appends_a_missing_key(self):
		self.assertEqual("a:1\nb:2\n", with_option("a:1\n", "b", 2))

	def test_with_option_on_empty_text(self):
		self.assertEqual("b:2\n", with_option("", "b", 2))

	def test_read_option_returns_the_value_or_none(self):
		self.assertEqual("1", read_option("a:1\nb:2\n", "a"))
		self.assertIsNone(read_option("a:1\n", "missing"))


class TemporaryOptionsTest(unittest.TestCase):

	def setUp(self):
		self._directory = tempfile.TemporaryDirectory()
		self.addCleanup(self._directory.cleanup)
		self.game = Path(self._directory.name) / "client"
		self.options = self.game / "options.txt"

	def test_options_are_set_and_the_original_file_is_restored(self):
		self.game.mkdir()
		self.options.write_text("fov:70\ntutorialStep:movement\n", encoding="utf-8")

		with temporary_options(self.game, tutorialStep="none", pauseOnLostFocus="false"):
			text = self.options.read_text(encoding="utf-8")
			self.assertEqual("none", read_option(text, "tutorialStep"))
			self.assertEqual("false", read_option(text, "pauseOnLostFocus"))
			self.assertEqual("70", read_option(text, "fov"))

		self.assertEqual("fov:70\ntutorialStep:movement\n", self.options.read_text(encoding="utf-8"))

	def test_a_file_that_did_not_exist_is_removed_again(self):
		with temporary_options(self.game, tutorialStep="none"):
			self.assertTrue(self.options.is_file())

		self.assertFalse(self.options.exists())

	def test_options_are_restored_when_the_block_fails(self):
		self.game.mkdir()
		self.options.write_text("fov:70\n", encoding="utf-8")

		with self.assertRaises(RuntimeError):
			with temporary_options(self.game, fov="90"):
				raise RuntimeError("boom")

		self.assertEqual("fov:70\n", self.options.read_text(encoding="utf-8"))


if __name__ == "__main__":
	unittest.main()
