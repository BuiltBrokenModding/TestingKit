"""Reusable helpers for running Python-driven Minecraft harness checks."""

import os
import re
import secrets
import signal
import subprocess
import time
from datetime import datetime
from pathlib import Path

if __package__:
	from .harness_client import HarnessClient
else:
	from harness_client import HarnessClient


DEFAULT_TEST_OUTPUT_ROOT = Path(".tests")
DEFAULT_CLIENT_PORT = 9090
HARNESS_TOKEN_ENVIRONMENT_VARIABLE = "TESTKIT_HARNESS_TOKEN"


def _find_project_root():
	python_directory = Path(__file__).resolve().parent
	if (python_directory.name != "python" or python_directory.parent.name != "main"
			or python_directory.parent.parent.name != "src"):
		return None
	project_root = python_directory.parent.parent.parent
	if (project_root / "gradlew").is_file() or (project_root / "gradlew.bat").is_file():
		return project_root
	return None


PROJECT_ROOT = _find_project_root()
# The game folder of the repository's `runClient` task (see `build.gradle`).
CLIENT_GAME_DIRECTORY = Path(".tests") / "client"
LOOPBACK_HOST = "127.0.0.1"
WINDOW_WIDTH_PROPERTY = "-PmcWidth="
WINDOW_HEIGHT_PROPERTY = "-PmcHeight="
BLOCK_OS_INPUT_PROPERTY = "-PtestkitBlockOsInput="


def half_display_size(display_size):
	width, height = display_size
	return max(1, width // 2), max(1, height // 2)


def _lookup_display_size():
	if os.name == "nt":
		import ctypes
		from ctypes import wintypes

		user32 = ctypes.windll.user32
		try:
			user32.SetProcessDPIAware()
		except (AttributeError, OSError):
			pass

		class MonitorInfo(ctypes.Structure):
			_fields_ = [("cbSize", wintypes.DWORD), ("rcMonitor", wintypes.RECT),
					("rcWork", wintypes.RECT), ("dwFlags", wintypes.DWORD)]

		user32.GetForegroundWindow.restype = wintypes.HWND
		user32.MonitorFromWindow.argtypes = [wintypes.HWND, wintypes.DWORD]
		user32.MonitorFromWindow.restype = wintypes.HANDLE
		user32.GetMonitorInfoW.argtypes = [wintypes.HANDLE, ctypes.POINTER(MonitorInfo)]
		monitor = user32.MonitorFromWindow(user32.GetForegroundWindow(), 1)  # MONITOR_DEFAULTTOPRIMARY
		info = MonitorInfo()
		info.cbSize = ctypes.sizeof(MonitorInfo)
		if not user32.GetMonitorInfoW(monitor, ctypes.byref(info)):
			raise OSError("Could not read the active monitor size")
		return info.rcMonitor.right - info.rcMonitor.left, info.rcMonitor.bottom - info.rcMonitor.top

	import tkinter

	root = tkinter.Tk()
	try:
		return root.winfo_screenwidth(), root.winfo_screenheight()
	finally:
		root.destroy()


def get_active_display_size():
	"""Return (width, height) in pixels of the display holding the focused window, or None if unknown."""
	try:
		width, height = _lookup_display_size()
	except (ImportError, OSError, RuntimeError):
		return None
	if width < 1 or height < 1:
		return None
	return width, height


def create_test_output_directory(test_name, output_root=DEFAULT_TEST_OUTPUT_ROOT, now=None):
	if not isinstance(test_name, str) or re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9_-]*", test_name) is None:
		raise ValueError("Test name must contain only letters, numbers, underscores, and hyphens")

	timestamp = datetime.now() if now is None else now
	output_root = Path(output_root).expanduser()
	date_directory = output_root / timestamp.strftime("%Y_%m_%d")
	date_directory.mkdir(parents=True, exist_ok=True)
	base_name = "{}_{}".format(timestamp.strftime("%H%M"), test_name)
	output_directory = date_directory / base_name
	suffix = 2
	while True:
		try:
			output_directory.mkdir()
			return output_directory
		except FileExistsError:
			output_directory = date_directory / "{}_{}".format(base_name, suffix)
			suffix += 1


def wait_for_harness(host, port, token, timeout=600, interval=2, process=None):
	"""Poll a harness until `isReady()` is true; connection errors are retried.

	With a `process` (the client's), raises RuntimeError at once when it has exited. Raises TimeoutError after `timeout`
	seconds.
	"""
	deadline = time.time() + timeout
	while True:
		if process is not None:
			exit_code = process.poll()
			if exit_code is not None:
				raise RuntimeError("The client exited with exit code {} before the harness was ready".format(exit_code))
		try:
			with HarnessClient(host, port, token, timeout_ms=10_000) as probe:
				if probe.isReady():
					return
		except Exception:
			pass
		if time.time() > deadline:
			raise TimeoutError("The harness never became ready")
		time.sleep(interval)


class StartedClient:
	"""A running Forge development client and the credentials assigned to it."""

	def __init__(self, process, token, port, output_directory, game_directory=None):
		self.process = process
		self.token = token
		self.port = port
		self.output_directory = output_directory
		# The client's own folder (saves, options.txt, logs); None when it is not known.
		self.game_directory = game_directory

	def harness(self, timeout_ms=60_000):
		"""A new authenticated harness connection; use it as a context manager."""
		return HarnessClient(LOOPBACK_HOST, self.port, self.token, timeout_ms=timeout_ms)

	def wait_until_ready(self, timeout=600, interval=2):
		"""Poll the harness until `isReady()` is true.

		Raises RuntimeError at once when the client process has exited, and TimeoutError after `timeout` seconds.
		"""
		wait_for_harness(LOOPBACK_HOST, self.port, self.token, timeout, interval, self.process)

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
		output_root=DEFAULT_TEST_OUTPUT_ROOT, repository_root=PROJECT_ROOT, environment=None, now=None,
		game_directory=None):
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
	if repository_root is None:
		raise ValueError("repository_root is required to start a client from an installed Python package")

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
	if not any(argument.startswith(BLOCK_OS_INPUT_PROPERTY) for argument in gradle_arguments):
		command.append(BLOCK_OS_INPUT_PROPERTY + "true")
	display_size = get_active_display_size()
	if display_size is not None:
		width, height = half_display_size(display_size)
		if not any(argument.startswith(WINDOW_WIDTH_PROPERTY) for argument in gradle_arguments):
			command.append("{}{}".format(WINDOW_WIDTH_PROPERTY, width))
		if not any(argument.startswith(WINDOW_HEIGHT_PROPERTY) for argument in gradle_arguments):
			command.append("{}{}".format(WINDOW_HEIGHT_PROPERTY, height))
	command.extend(gradle_arguments)
	process_options = {"cwd": str(repository_root), "env": process_environment}
	if os.name == "nt":
		process_options["creationflags"] = subprocess.CREATE_NEW_PROCESS_GROUP
	else:
		process_options["start_new_session"] = True

	process = subprocess.Popen(command, **process_options)
	if game_directory is None:
		game_directory = repository_root / CLIENT_GAME_DIRECTORY
	return StartedClient(process, token, port, output_directory, Path(game_directory))