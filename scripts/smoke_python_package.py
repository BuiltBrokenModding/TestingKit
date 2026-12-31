"""Build and install the Python wheel in isolation, then verify its public imports."""

import argparse
import subprocess
import sys
import tempfile
from pathlib import Path


PROJECT_ROOT = Path(__file__).resolve().parents[1]


def project_version():
	for line in (PROJECT_ROOT / "gradle.properties").read_text(encoding="utf-8").splitlines():
		key, separator, value = line.partition("=")
		if separator and key.strip() == "version":
			return value.strip()
	raise ValueError("Missing version in gradle.properties")


def run(wheel_directory):
	wheel_directory.mkdir(parents=True, exist_ok=True)
	subprocess.check_call([
		sys.executable,
		"-m",
		"pip",
		"wheel",
		"--disable-pip-version-check",
		"--no-deps",
		"--wheel-dir",
		str(wheel_directory),
		str(PROJECT_ROOT),
	])

	wheel = wheel_directory / "builtbroken_mc_testkit-{}-py3-none-any.whl".format(project_version())
	if not wheel.is_file():
		raise RuntimeError("The wheel build did not produce the current project version: {}".format(wheel.name))

	with tempfile.TemporaryDirectory() as temporary_directory:
		isolated_directory = Path(temporary_directory)
		workspace_directory = isolated_directory / "workspace"
		workspace_directory.mkdir()
		(workspace_directory / "gradlew").touch()
		install_directory = workspace_directory / "site-packages"
		subprocess.check_call([
			sys.executable,
			"-m",
			"pip",
			"install",
			"--disable-pip-version-check",
			"--target",
			str(install_directory),
			str(wheel),
		])
		verification = """
import sys
sys.path.insert(0, sys.argv[1])

from builtbroken_testkit.client.harness_action_log import ActionLog
from builtbroken_testkit.client.harness_client import HarnessClient
from builtbroken_testkit.client.testkit_harness import HarnessService, ttypes
from builtbroken_testkit.helpers.harness_driver import CheckReport, HarnessDriver
from builtbroken_testkit.helpers.harness_steps import HarnessSteps, WorldSettings
from builtbroken_testkit.helpers.client_suite import run_client_check, suite_main
from builtbroken_testkit.helpers import harness_sections, harness_test_utils, harness_worlds

assert ActionLog and HarnessClient and CheckReport and HarnessDriver and HarnessSteps and WorldSettings and harness_worlds
assert run_client_check and suite_main
assert HarnessService.Client and ttypes.MousePosition
assert harness_test_utils.PROJECT_ROOT is None
try:
    harness_test_utils.start_client("package_smoke")
except ValueError as error:
    assert "repository_root" in str(error)
else:
    raise AssertionError("An installed package must require an explicit consumer repository_root")
try:
    run_client_check("package_smoke", lambda *args: None)
except ValueError as error:
    assert "repository_root" in str(error)
else:
    raise AssertionError("The installed suite runner must require an explicit consumer repository_root")
"""
		subprocess.check_call(
			[sys.executable, "-I", "-c", verification, str(install_directory)],
			cwd=isolated_directory,
		)
	print("Python wheel build, installation, and import smoke check passed: {}".format(wheel))


def main(argv=None):
	parser = argparse.ArgumentParser(description=__doc__)
	parser.add_argument(
		"--wheel-dir",
		type=Path,
		default=PROJECT_ROOT / "build" / "distributions",
		help="Directory for the built wheel (default: build/distributions)",
	)
	arguments = parser.parse_args(argv)
	run(arguments.wheel_dir.resolve())
	return 0


if __name__ == "__main__":
	sys.exit(main())