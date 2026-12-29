"""Start the containerized Minecraft client for harness checks, on any machine with Podman or Docker.

The container image is built from the repository `Dockerfile`. It runs the Forge client on a virtual display (Xvfb, display
:99) with the harness server on container port 9090. This module owns the engine commands: it picks Podman or Docker,
generates the launch token, publishes the harness port on host loopback only, waits for the harness, runs tools such as
`xdotool` and `ffmpeg` inside the container, and always removes the container afterwards.

Nothing here needs a window system on the host, so the same checks run on Windows, Linux and CI.
"""

import json
import os
import re
import secrets
import shutil
import socket
import subprocess
import time
from pathlib import Path

from harness_client import HarnessClient
from harness_test_utils import PROJECT_ROOT, create_test_output_directory


DEFAULT_IMAGE = "testkit-harness"
DEFAULT_GRADLE_VOLUME = "testkit-gradle-cache"
DEFAULT_SCREEN = (1280, 720)
CONTAINER_HARNESS_PORT = 9090
CONTAINER_DISPLAY = ":99"
CONTAINER_ARTIFACTS = "/artifacts"
CONTAINER_GAME_DIRECTORY = "/workspace/.tests/client"
CONTAINER_OVERRIDES = "/overrides"
GAME_DIRECTORY_NAME = "game"
# What the game leaves in its folder, relative to the output directory when the game folder is mounted.
GAME_LOG = GAME_DIRECTORY_NAME + "/logs/latest.log"
ENGINE_ENVIRONMENT_VARIABLE = "TESTKIT_CONTAINER_ENGINE"
TOKEN_ENVIRONMENT_VARIABLE = "TESTKIT_HARNESS_TOKEN"
SUPPORTED_ENGINES = ("podman", "docker")
# xdotool names for mouse buttons: 1 left, 2 middle, 3 right.
XDOTOOL_LEFT_BUTTON = 1


def find_engine(preferred=None, environment=None):
	"""Return the container engine executable: `preferred`, then TESTKIT_CONTAINER_ENGINE, then podman, then docker."""
	environment = os.environ if environment is None else environment
	choice = preferred or environment.get(ENGINE_ENVIRONMENT_VARIABLE)
	candidates = (choice,) if choice else SUPPORTED_ENGINES
	for candidate in candidates:
		if candidate not in SUPPORTED_ENGINES:
			raise ValueError("Container engine must be one of {}".format(", ".join(SUPPORTED_ENGINES)))
		path = shutil.which(candidate)
		if path is not None:
			return path
	raise RuntimeError("No container engine found; install {} or set {}".format(
			" or ".join(SUPPORTED_ENGINES), ENGINE_ENVIRONMENT_VARIABLE))


def free_loopback_port():
	"""A TCP port on 127.0.0.1 that is free right now."""
	with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as probe:
		probe.bind(("127.0.0.1", 0))
		return probe.getsockname()[1]


def container_name(test_name, suffix=None):
	"""A container name made of the test name and a random suffix, limited to characters every engine accepts."""
	if not isinstance(test_name, str) or re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9_-]*", test_name) is None:
		raise ValueError("Test name must contain only letters, numbers, underscores, and hyphens")
	return "testkit-{}-{}".format(test_name[:40], suffix or secrets.token_hex(3))


def prepare_output_mounts(output_directory):
	"""Create the game folder inside `output_directory` and make both writable by the container's game user.

	The game user inside the image is not the host user, so on Linux hosts the folders need open permissions; on
	Windows the call changes nothing. Returns the game folder.
	"""
	output_directory = Path(output_directory)
	game = output_directory / GAME_DIRECTORY_NAME
	game.mkdir(parents=True, exist_ok=True)
	for directory in (output_directory, game):
		try:
			directory.chmod(0o777)
		except OSError:
			pass
	return game


def build_run_command(engine, name, image, host_port, screen, window=None, block_os_input=False,
		gradle_volume=DEFAULT_GRADLE_VOLUME, output_directory=None, game_volume=True, overrides=None):
	"""The `run` command line. The token is passed by name, so its value never appears in the command line.

	With `output_directory`, that host folder is mounted at /artifacts (video and other outputs are written straight
	to it) and, unless `game_volume` is false, its `game` subfolder is mounted as the game's own folder, so logs, crash
	reports and saves survive even when the container dies. `overrides` is a host folder mounted read-only at
	/overrides; the entrypoint copies it over the game folder before the game starts.
	"""
	width, height = screen
	for value in (width, height):
		if type(value) is not int or value < 1:
			raise ValueError("Screen size must be positive whole numbers")
	command = [engine, "run", "--detach", "--init", "--name", name,
			"--publish", "127.0.0.1:{}:{}".format(host_port, CONTAINER_HARNESS_PORT),
			"--env", TOKEN_ENVIRONMENT_VARIABLE,
			"--env", "TESTKIT_SCREEN_WIDTH={}".format(width),
			"--env", "TESTKIT_SCREEN_HEIGHT={}".format(height),
			"--env", "TESTKIT_BLOCK_OS_INPUT={}".format("true" if block_os_input else "false")]
	if window is not None:
		command += ["--env", "TESTKIT_WINDOW_WIDTH={}".format(window[0]),
				"--env", "TESTKIT_WINDOW_HEIGHT={}".format(window[1])]
	if gradle_volume:
		command += ["--volume", "{}:/home/minecraft/.gradle".format(gradle_volume)]
	if output_directory is not None:
		command += ["--volume", "{}:{}".format(output_directory, CONTAINER_ARTIFACTS)]
		if game_volume:
			command += ["--volume", "{}:{}".format(Path(output_directory) / GAME_DIRECTORY_NAME, CONTAINER_GAME_DIRECTORY)]
	if overrides is not None:
		command += ["--volume", "{}:{}:ro".format(overrides, CONTAINER_OVERRIDES)]
	command.append(image)
	return command


class StartedContainer:
	"""A running client container and the credentials assigned to it."""

	def __init__(self, engine, name, token, port, output_directory, screen, window, artifacts_mounted=False,
			game_mounted=False, owned=True):
		self.engine = engine
		# False for a container started by someone else (Compose): `stop` then leaves it running.
		self.owned = owned
		self.name = name
		self.token = token
		self.port = port
		self.output_directory = Path(output_directory)
		self.screen = screen
		self.window = window if window is not None else screen
		self.artifacts_mounted = artifacts_mounted
		self.game_mounted = game_mounted
		self.last_video_remote = None
		self._recording = None

	def _run(self, arguments, check=True, timeout=120, **options):
		return subprocess.run([self.engine] + list(arguments), check=check, timeout=timeout,
				stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, **options)

	def is_running(self):
		result = self._run(["inspect", "--format", "{{.State.Running}}", self.name], check=False)
		return result.returncode == 0 and result.stdout.strip() == "true"

	def logs(self, tail=None):
		arguments = ["logs"] + (["--tail", str(tail)] if tail else []) + [self.name]
		return self._run(arguments, check=False, timeout=60).stdout

	def exec(self, arguments, check=True, timeout=60):
		"""Run a command inside the container as the game user, with the virtual display selected."""
		return self._run(["exec", "--env", "DISPLAY=" + CONTAINER_DISPLAY, self.name] + list(arguments),
				check=check, timeout=timeout)

	def copy_out(self, container_path, destination):
		self._run(["cp", "{}:{}".format(self.name, container_path), str(destination)])
		return Path(destination)

	def wait_until_ready(self, timeout=900, interval=3):
		"""Poll the harness until `isReady()` is true; fail early when the container dies."""
		deadline = time.time() + timeout
		while True:
			if not self.is_running():
				raise RuntimeError("The container stopped before the harness was ready:\n" + self.logs(tail=60))
			try:
				with HarnessClient("127.0.0.1", self.port, self.token, timeout_ms=10_000) as probe:
					if probe.isReady():
						return
			except Exception:
				pass
			if time.time() > deadline:
				raise TimeoutError("The harness never became ready:\n" + self.logs(tail=60))
			time.sleep(interval)

	def harness(self, timeout_ms=60_000):
		"""A new authenticated harness connection; use it as a context manager."""
		return HarnessClient("127.0.0.1", self.port, self.token, timeout_ms=timeout_ms)

	# Operating system level input, delivered to the virtual display like a real mouse or keyboard.

	def x11_mouse_move(self, x, y):
		"""Move the X11 pointer to window pixel (x, y); these are real pixels, not GUI-scaled coordinates."""
		self.exec(["xdotool", "mousemove", str(int(x)), str(int(y))])

	def x11_mouse_click(self, button=XDOTOOL_LEFT_BUTTON):
		self.exec(["xdotool", "click", str(button)])

	def x11_key(self, key_name):
		"""Press and release a key by X11 name, for example `Escape` or `e`."""
		self.exec(["xdotool", "key", key_name])

	def x11_type(self, text):
		self.exec(["xdotool", "type", "--delay", "20", text])

	def x11_pointer_position(self):
		"""The X11 pointer position as (x, y) window pixels."""
		output = self.exec(["xdotool", "getmouselocation", "--shell"]).stdout
		values = dict(line.split("=") for line in output.split() if "=" in line)
		return int(values["X"]), int(values["Y"])

	def x11_screenshot(self, destination):
		"""Capture the whole virtual display from outside the game, as a PNG, and copy it to `destination`."""
		width, height = self.screen
		remote = "/tmp/x11_{}.png".format(secrets.token_hex(3))
		self.exec(["ffmpeg", "-y", "-loglevel", "error", "-f", "x11grab", "-video_size", "{}x{}".format(width, height),
				"-i", CONTAINER_DISPLAY, "-frames:v", "1", remote], timeout=60)
		return self.copy_out(remote, destination)

	# Video capture of the virtual display.

	def start_video(self, name="capture", frame_rate=15):
		"""Start recording the virtual display to an mp4: straight into the output folder when it is mounted, otherwise
		inside the container, where `stop_video` copies it out."""
		if self._recording is not None:
			raise RuntimeError("A recording is already running")
		width, height = self.screen
		# With the output folder mounted the video is written straight to the host. Fragmented MP4 stays playable up to
		# the last fragment even when ffmpeg or the container is killed before it can finish the file.
		remote = "{}/{}.mp4".format(CONTAINER_ARTIFACTS if self.artifacts_mounted else "/tmp", name)
		self._run(["exec", "--detach", "--env", "DISPLAY=" + CONTAINER_DISPLAY, self.name, "ffmpeg", "-y",
				"-loglevel", "error", "-f", "x11grab", "-framerate", str(frame_rate),
				"-video_size", "{}x{}".format(width, height), "-i", CONTAINER_DISPLAY, "-c:v", "libx264",
				"-preset", "ultrafast", "-pix_fmt", "yuv420p", "-g", str(frame_rate), "-flush_packets", "1",
				"-movflags", "+frag_keyframe+empty_moov", remote])
		self._recording = (name, remote)
		time.sleep(1.5)

	def stop_video(self, timeout=60):
		"""Finish the recording and return its path in the output directory (copied out when it was not mounted)."""
		if self._recording is None:
			raise RuntimeError("No recording is running")
		name, remote = self._recording
		self._recording = None
		self.exec(["sh", "-c", "kill -INT $(pidof ffmpeg)"], check=False)
		deadline = time.time() + timeout
		while self.exec(["pidof", "ffmpeg"], check=False).returncode == 0:
			if time.time() > deadline:
				raise TimeoutError("ffmpeg did not finish writing the video")
			time.sleep(0.5)
		self.last_video_remote = remote
		if self.artifacts_mounted:
			return self.output_directory / "{}.mp4".format(name)
		return self.copy_out(remote, self.output_directory / "{}.mp4".format(name))

	def probe_video(self, remote=None):
		"""Read a video inside the container with ffprobe: dict with width, height, frames and duration (seconds)."""
		remote = remote or self.last_video_remote
		output = self.exec(["ffprobe", "-v", "error", "-select_streams", "v:0", "-count_frames", "-show_entries",
				"stream=width,height,nb_read_frames:format=duration", "-of", "json", remote]).stdout
		data = json.loads(output)
		stream = data["streams"][0]
		return {"width": int(stream["width"]), "height": int(stream["height"]), "frames": int(stream["nb_read_frames"]),
				"duration": float(data["format"]["duration"])}

	def extract_video_frame(self, seconds, destination, remote=None):
		"""Save the video frame at `seconds` as a PNG at `destination`."""
		remote = remote or self.last_video_remote
		frame = "/tmp/frame_{}.png".format(secrets.token_hex(3))
		self.exec(["ffmpeg", "-y", "-loglevel", "error", "-ss", "{:.2f}".format(seconds), "-i", remote,
				"-frames:v", "1", frame])
		return self.copy_out(frame, destination)

	def save_log(self):
		"""Write the container's output to `container.log` in the output directory; raises when that fails."""
		path = self.output_directory / "container.log"
		path.write_text(self.logs(), encoding="utf-8", errors="replace")
		return path

	def required_artifacts(self):
		"""Files that must exist in the output directory after a run: the container log, and the game log when mounted."""
		return ("container.log",) + ((GAME_LOG,) if self.game_mounted else ())

	def stop(self):
		"""Save the container log into the output directory (if not saved yet), then remove the container unless it is
		attached (not owned)."""
		if not (self.output_directory / "container.log").is_file():
			try:
				self.save_log()
			except (OSError, subprocess.SubprocessError):
				pass
		if self.owned:
			self._run(["rm", "--force", self.name], check=False, timeout=120)

	def __enter__(self):
		return self

	def __exit__(self, exception_type, exception, traceback):
		self.stop()


def start_container(test_name, screen=DEFAULT_SCREEN, window=None, block_os_input=False, image=DEFAULT_IMAGE,
		engine=None, port=None, gradle_volume=DEFAULT_GRADLE_VOLUME, output_root=None, ready_timeout=900,
		mount_output=True, game_volume=True, overrides=None):
	"""Run the image detached and return a `StartedContainer` once the harness reports ready.

	`screen` is the virtual display size and `window` the game window size (defaults to the screen). The container is
	removed again if startup fails.

	The output directory is mounted into the container (`mount_output`), and so is the game's folder inside it
	(`game_volume`), so videos, the game's logs and crash reports reach the host as they are written and survive a
	container failure. `overrides` is a host folder whose contents (options.txt, config, mods, saves, ...) are copied
	over the game folder before the game starts.
	"""
	engine = find_engine(engine)
	port = free_loopback_port() if port is None else port
	token = secrets.token_urlsafe(32)
	output_directory = create_test_output_directory(test_name, **({} if output_root is None else {"output_root": output_root}))
	name = container_name(test_name)
	if overrides is not None:
		overrides = Path(overrides).resolve()
		if not overrides.is_dir():
			raise ValueError("The overrides folder does not exist: {}".format(overrides))
	mounted = None
	if mount_output:
		mounted = Path(output_directory).resolve()
		prepare_output_mounts(mounted)
	environment = os.environ.copy()
	environment[TOKEN_ENVIRONMENT_VARIABLE] = token
	command = build_run_command(engine, name, image, port, screen, window, block_os_input, gradle_volume, mounted,
			game_volume, overrides)
	subprocess.run(command, check=True, env=environment, cwd=str(PROJECT_ROOT), stdout=subprocess.PIPE,
			stderr=subprocess.STDOUT, text=True, timeout=300)
	container = StartedContainer(engine, name, token, port, output_directory, screen, window,
			artifacts_mounted=mount_output, game_mounted=mount_output and game_volume)
	try:
		container.wait_until_ready(timeout=ready_timeout)
	except BaseException:
		container.stop()
		raise
	return container


def attach_container(name, token, port, output_directory, screen=DEFAULT_SCREEN, window=None, engine=None,
		ready_timeout=900):
	"""Use a container somebody else started, for example with `compose up`, and return once its harness is ready.

	`output_directory` is the host folder that container mounts at /artifacts, with the game folder mounted from its
	`game` subfolder (the layout `start_container` creates), so video and the game's logs land in it. The container is
	left running when the returned object is stopped.
	"""
	container = StartedContainer(find_engine(engine), name, token, port, Path(output_directory), screen, window,
			artifacts_mounted=True, game_mounted=True, owned=False)
	container.output_directory.mkdir(parents=True, exist_ok=True)
	container.wait_until_ready(timeout=ready_timeout)
	return container
