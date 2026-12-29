"""Run the Python tests of every part of the repository."""

import os
import sys
import unittest
from pathlib import Path


PROJECT_ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(PROJECT_ROOT / "python" / "tools"))

import checkout_paths  # noqa: E402

TEST_FOLDERS = ("python/client/tests", "python/helpers/tests", "python/tools/tests", "examples/python/tests")


def main():
	# The example tests also share the fakes of the helper tests.
	folders = checkout_paths.SOURCE_FOLDERS + [str(PROJECT_ROOT / "examples" / "python"),
			str(PROJECT_ROOT / "python" / "helpers" / "tests")]
	sys.path[:0] = folders
	os.environ["PYTHONPATH"] = os.pathsep.join(folders + [os.environ.get("PYTHONPATH", "")]).rstrip(os.pathsep)

	suite = unittest.TestSuite(unittest.TestLoader().discover(str(PROJECT_ROOT / folder), pattern="test_*.py")
			for folder in TEST_FOLDERS)
	return 0 if unittest.TextTestRunner().run(suite).wasSuccessful() else 1


if __name__ == "__main__":
	sys.exit(main())
