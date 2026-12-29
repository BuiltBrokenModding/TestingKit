"""Facts about a game folder that a check can read without the game: saved worlds and `options.txt`.

Everything here works on files only, so it is usable before the client starts (to decide whether a world has to be
created) and after it stops (to confirm what a run left behind).
"""

from contextlib import contextmanager
from pathlib import Path


SAVES_DIRECTORY_NAME = "saves"
LEVEL_FILE_NAME = "level.dat"
OPTIONS_FILE_NAME = "options.txt"


def _world_folder(game_directory, world_name):
	if not isinstance(world_name, str) or world_name in ("", ".", "..") or "/" in world_name or "\\" in world_name:
		raise ValueError("World name must be a folder name without path separators")
	return Path(game_directory) / SAVES_DIRECTORY_NAME / world_name


def world_exists(game_directory, world_name):
	"""True when `saves/<world_name>/level.dat` exists under `game_directory`.

	The game names a world's folder after the world, so this is the file-level answer to "has this world been created".
	Raises ValueError when `world_name` is not a plain folder name.
	"""
	return (_world_folder(game_directory, world_name) / LEVEL_FILE_NAME).is_file()


def list_worlds(game_directory):
	"""Sorted folder names under `saves` that hold a `level.dat`; empty when there is no `saves` folder."""
	saves = Path(game_directory) / SAVES_DIRECTORY_NAME
	if not saves.is_dir():
		return []
	return sorted(folder.name for folder in saves.iterdir() if (folder / LEVEL_FILE_NAME).is_file())


def read_option(options_text, key):
	"""The value stored for `key` in `options.txt` text, or None when the key is absent."""
	prefix = key + ":"
	for line in options_text.splitlines():
		if line.startswith(prefix):
			return line[len(prefix):]
	return None


def with_option(options_text, key, value):
	"""`options.txt` text with `key:value` set, replacing an existing line for the key or appending one."""
	lines = options_text.splitlines()
	replaced = False
	for index, line in enumerate(lines):
		if line.startswith(key + ":"):
			lines[index] = "{}:{}".format(key, value)
			replaced = True
	if not replaced:
		lines.append("{}:{}".format(key, value))
	return "\n".join(lines) + "\n"


@contextmanager
def temporary_options(game_directory, **options):
	"""Set values in the game folder's `options.txt` for the duration of the block, then restore the original.

	A file that did not exist is removed again. Pass `tutorialStep="none"` to keep the tutorial hint out of screenshots
	and `pauseOnLostFocus="false"` to stop the game pausing in the background. Use it before the client starts; the game
	rewrites the file while it runs and when it exits.
	"""
	path = Path(game_directory) / OPTIONS_FILE_NAME
	original = path.read_text(encoding="utf-8") if path.is_file() else None
	text = original or ""
	for key, value in options.items():
		text = with_option(text, key, value)
	path.parent.mkdir(parents=True, exist_ok=True)
	path.write_text(text, encoding="utf-8")
	try:
		yield path
	finally:
		if original is None:
			path.unlink(missing_ok=True)
		else:
			path.write_text(original, encoding="utf-8")
