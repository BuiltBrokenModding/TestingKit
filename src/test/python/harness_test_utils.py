"""Reusable helpers for running Python-driven Minecraft harness checks."""

import os
import re
import secrets
import signal
import subprocess
from datetime import datetime
from pathlib import Path


DEFAULT_TEST_OUTPUT_ROOT = Path(".tests")
DEFAULT_CLIENT_PORT = 9090
HARNESS_TOKEN_ENVIRONMENT_VARIABLE = "TESTKIT_HARNESS_TOKEN"
PROJECT_ROOT = Path(__file__).resolve().parents[3]


def create_test_output_directory(test_name, output_root=DEFAULT_TEST_OUTPUT_ROOT, now=None):
	if not isinstance(test_name, str) or re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9_-]*", test_name) is None:
		raise ValueError("Test name must contain only letters, numbers, underscores, and hyphens")

	timestamp = datetime.now() if now is None else now
	output_root = Path(output_root).expanduser()
	output_root.mkdir(parents=True, exist_ok=True)
	base_name = "{}_{}".format(test_name, timestamp.strftime("%Y_%m_%d_%H%M"))
	output_directory = output_root / base_name
	suffix = 2
	while True:
		try:
			output_directory.mkdir()
			return output_directory
		except FileExistsError:
			output_directory = output_root / "{}_{}".format(base_name, suffix)
			suffix += 1


class StartedClient:
	"""A running Forge development client and the credentials assigned to it."""

	def __init__(self, process, token, port, output_directory):
		self.process = process
		self.token = token
		self.port = port
		self.output_directory = output_directory

	def stop(self, timeout=30):
		if not isinstance(timeout, (int, float)) or timeout <= 0:
			raise ValueError("Client stop timeout must be positive")
		if self.process.poll() is None:
			try:
				if os.name == "nt":
					self.process.send_signal(signal.CTRL_BREAK_EVENT)
				else:
					os.killpg(self.process.pid, signal.SIGINT)
			except ProcessLookupError:
				pass
			try:
				self.process.wait(timeout=timeout)
			except subprocess.TimeoutExpired:
				if os.name == "nt":
					subprocess.run(
						["taskkill", "/PID", str(self.process.pid), "/T", "/F"],
						check=False,
						stdout=subprocess.DEVNULL,
						stderr=subprocess.DEVNULL,
					)
				else:
					try:
						os.killpg(self.process.pid, signal.SIGKILL)
					except ProcessLookupError:
						pass
				self.process.wait()

	def __enter__(self):
		return self

	def __exit__(self, exception_type, exception, traceback):
		self.stop()


def start_client(test_name, port=DEFAULT_CLIENT_PORT, gradle_arguments=(),
		output_root=DEFAULT_TEST_OUTPUT_ROOT, repository_root=PROJECT_ROOT, environment=None, now=None):
	if type(port) is not int or port < 1 or port > 65535:
		raise ValueError("Harness port must be between 1 and 65535")
	if isinstance(gradle_arguments, str):
		raise ValueError("Gradle arguments must be a sequence of strings")
	try:
		gradle_arguments = tuple(gradle_arguments)
	except TypeError as error:
		raise ValueError("Gradle arguments must be a sequence of strings") from error
	if any(not isinstance(argument, str) for argument in gradle_arguments):
		raise ValueError("Gradle arguments must be a sequence of strings")

	repository_root = Path(repository_root).expanduser().resolve()
	output_directory = create_test_output_directory(test_name, output_root, now)
	token = secrets.token_urlsafe(32)
	process_environment = os.environ.copy() if environment is None else dict(environment)
	process_environment[HARNESS_TOKEN_ENVIRONMENT_VARIABLE] = token
	gradle_wrapper = "gradlew.bat" if os.name == "nt" else "gradlew"
	command = [
		str(repository_root / gradle_wrapper),
		"--no-daemon",
		"runClient",
		"-PtestkitHarnessPort={}".format(port),
	]
	command.extend(gradle_arguments)
	process_options = {"cwd": str(repository_root), "env": process_environment}
	if os.name == "nt":
		process_options["creationflags"] = subprocess.CREATE_NEW_PROCESS_GROUP
	else:
		process_options["start_new_session"] = True

	process = subprocess.Popen(command, **process_options)
	return StartedClient(process, token, port, output_directory)