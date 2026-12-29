"""Importing this puts the Python source folders of a repository checkout on the import path."""

import sys
from pathlib import Path

PYTHON_ROOT = Path(__file__).resolve().parents[1]
SOURCE_FOLDERS = [str(PYTHON_ROOT.joinpath(*parts))
		for parts in (("client",), ("client", "generated"), ("helpers",), ("tools",))]

sys.path[:0] = [folder for folder in SOURCE_FOLDERS if folder not in sys.path]
