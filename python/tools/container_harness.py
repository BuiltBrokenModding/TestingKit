"""Start the containerized Minecraft client for harness checks, on any machine with Podman or Docker.

The container image is built from the repository `Dockerfile`. It runs the Forge client on a virtual display (Xvfb, display
:99) with the harness server on container port 9090. This module owns the engine commands: it picks Podman or Docker,
generates the launch token, publishes the harness port on host loopback only, waits for the harness, runs tools such as
`xdotool` and `ffmpeg` inside the container, and always removes the container afterwards.

Harness calls made through `StartedContainer.harness()` are logged, so a recorded video also gets an annotated copy
showing the harness cursor and clicks, which are not visible to the display being recorded.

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

from harness_action_log import ActionLog
from harness_client import HarnessClient
from harness_driver import expected_gui_scale
from harness_test_utils import PROJECT_ROOT, create_test_output_directory
from compose_recording import (build_compose_command, build_thumbnail_command, build_video_metadata,
	format_utc_label, format_utc_timestamp, select_thumbnail_frame)
from recording_overlay import OverlayLayout, build_overlay_ass, build_thumbnail_ass, read_events
from recording_session import ACTION_LOG_FILE_NAME, METADATA_FILE_NAME, RECORDING_CREATOR, write_metadata


DEFAULT_IMAGE = "testkit-harness"
DEFAULT_GRADLE_VOLUME = "testkit-gradle-cache"
DEFAULT_SCREEN = (1280, 720)
CONTAINER_HARNESS_PORT = 9090
CONTAINER_DISPLAY = ":99"
CONTAINER_ARTIFACTS = "/artifacts"
CONTAINER_GAME_DIRECTORY = "/workspace/.tests/client"
CONTAINER_OVERRIDES = "/overrides"
# SELinux hosts such as Fedora deny the container any host folder without this label. It is the shared one, so several
# containers can use a folder; engines on hosts without SELinux ignore it.
SELINUX_SHARED_LABEL = "z"
# `exec` does not inherit the entrypoint's umask, so writers into mounted folders set it to stay open to the host user.
OPEN_UMASK = "umask 0; "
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
		command += ["--volume", "{}:{}:{}".format(output_directory, CONTAINER_ARTIFACTS, SELINUX_SHARED_LABEL)]
		if game_volume:
			command += ["--volume", "{}:{}:{}".format(Path(output_directory) / GAME_DIRECTORY_NAME,
					CONTAINER_GAME_DIRECTORY, SELINUX_SHARED_LABEL)]
	if overrides is not None:
		command += ["--volume", "{}:{}:ro,{}".format(overrides, CONTAINER_OVERRIDES, SELINUX_SHARED_LABEL)]
	command.append(image)
	return command


class StartedContainer:
	"""A running client container and the credentials assigned to it."""

	def __init__(self, engine, name, token, port, output_directory, screen, window, artifacts_mounted=False,
			game_mounted=False, owned=True, block_os_input=False, test_name=None):
		self.engine = engine
		self.block_os_input = block_os_input
		# False for a container started by someone else (Compose): `stop` then leaves it running.
		self.owned = owned
		self.name = name
		self.token = token
		self.port = port
		self.output_directory = Path(output_directory)
		self.test_name = test_name or self.output_directory.name or name
		self.screen = screen
		self.window = window if window is not None else screen
		self.artifacts_mounted = artifacts_mounted
		self.game_mounted = game_mounted
		self.last_video_remote = None
		self.last_composed_video = None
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
		return HarnessClient("127.0.0.1", self.port, self.token, timeout_ms=timeout_ms,
				action_log=ActionLog(self.output_directory / ACTION_LOG_FILE_NAME))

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
		inside the container, where `stop_video` copies it out. The X11 pointer is left out when operating system input
		is blocked, because the game ignores it."""
		if self._recording is not None:
			raise RuntimeError("A recording is already running")
		width, height = self.screen
		# With the output folder mounted the video is written straight to the host. Fragmented MP4 stays playable up to
		# the last fragment even when ffmpeg or the container is killed before it can finish the file.
		remote = "{}/{}.mp4".format(CONTAINER_ARTIFACTS if self.artifacts_mounted else "/tmp", name)
		launched = time.time()
		# ffmpeg's log holds the time of the first frame, which the overlay needs; the shell only redirects it to a file.
		self._run(["exec", "--detach", "--env", "DISPLAY=" + CONTAINER_DISPLAY, self.name,
				"sh", "-c", OPEN_UMASK + 'exec "$@" 2>"$0"', "/tmp/{}.ffmpeg.log".format(name), "ffmpeg", "-y",
				"-loglevel", "info", "-nostats", "-f", "x11grab", "-draw_mouse", "0" if self.block_os_input else "1",
				"-framerate", str(frame_rate),
				"-video_size", "{}x{}".format(width, height), "-i", CONTAINER_DISPLAY, "-c:v", "libx264",
				"-preset", "ultrafast", "-pix_fmt", "yuv420p", "-g", str(frame_rate), "-flush_packets", "1",
				"-movflags", "+frag_keyframe+empty_moov", remote])
		self._recording = (name, remote, launched)
		time.sleep(1.5)

	def stop_video(self, timeout=60):
		"""Finish the recording and return its path in the output directory (copied out when it was not mounted).

		An annotated copy, `<name>_composed.mp4`, is rendered next to it and its path kept in `last_composed_video`."""
		if self._recording is None:
			raise RuntimeError("No recording is running")
		name, remote, launched = self._recording
		self._recording = None
		self.exec(["sh", "-c", "kill -INT $(pidof ffmpeg)"], check=False)
		deadline = time.time() + timeout
		while self.exec(["pidof", "ffmpeg"], check=False).returncode == 0:
			if time.time() > deadline:
				raise TimeoutError("ffmpeg did not finish writing the video")
			time.sleep(0.5)
		self.last_video_remote = remote
		video = self.output_directory / "{}.mp4".format(name)
		if not self.artifacts_mounted:
			self.copy_out(remote, video)
		self.last_composed_video = self._compose_video(name, remote, launched)
		return video

	def _compose_video(self, name, remote, launched):
		"""Render the recording and its first-action thumbnail with the ffmpeg in the container."""
		info = self.probe_video(remote)
		region = self._game_region()
		layout = OverlayLayout(info["width"], info["height"])
		options = self.exec(["cat", CONTAINER_GAME_DIRECTORY + "/options.txt"], check=False).stdout
		setting = re.search(r"^guiScale:(\d+)", options, re.MULTILINE)
		gui_scale = expected_gui_scale(region[2], region[3], int(setting.group(1)) if setting else 0)
		start_epoch = self._video_start_epoch(name, launched)
		stop_epoch = time.time()
		action_events = read_events(self.output_directory / ACTION_LOG_FILE_NAME)
		thumbnail_time, thumbnail_source, thumbnail_action = select_thumbnail_frame(
			action_events, start_epoch, info["duration"])
		recorded_at = format_utc_timestamp(start_epoch)
		created_at = format_utc_timestamp(stop_epoch)
		video_metadata = build_video_metadata(self.test_name, created_at, "container", recorded_at,
			thumbnail_source, thumbnail_action)
		overlay = build_overlay_ass(layout, start_epoch, [], action_events, info["duration"], gui_scale, region)
		script = self.output_directory / "{}.ass".format(name)
		script.write_text(overlay, encoding="utf-8")
		thumbnail_script = self.output_directory / "{}_thumbnail.ass".format(name)
		thumbnail_script.write_text(build_thumbnail_ass(layout, self.test_name, format_utc_label(start_epoch)),
			encoding="utf-8")

		folder = CONTAINER_ARTIFACTS if self.artifacts_mounted else "/tmp"
		remote_script = "{}/{}.ass".format(folder, name)
		remote_thumbnail_script = "{}/{}_thumbnail.ass".format(folder, name)
		if not self.artifacts_mounted:
			self._run(["cp", str(script), "{}:{}".format(self.name, remote_script)])
			self._run(["cp", str(thumbnail_script), "{}:{}".format(self.name, remote_thumbnail_script)])
		remote_output = "{}/{}_composed.mp4".format(folder, name)
		compose = build_compose_command("ffmpeg", remote, remote_script, remote_output, layout, video_metadata)
		self.exec(["sh", "-c", OPEN_UMASK + 'exec "$@"', "sh"] + compose, timeout=900)
		output = self.output_directory / "{}_composed.mp4".format(name)
		if not self.artifacts_mounted:
			self.copy_out(remote_output, output)
		remote_thumbnail = "{}/{}_thumbnail.jpg".format(folder, name)
		thumbnail_command = build_thumbnail_command("ffmpeg", remote_output, remote_thumbnail_script,
			remote_thumbnail, thumbnail_time)
		self.exec(["sh", "-c", OPEN_UMASK + 'exec "$@"', "sh"] + thumbnail_command, timeout=900)
		thumbnail = self.output_directory / "{}_thumbnail.jpg".format(name)
		if not self.artifacts_mounted:
			self.copy_out(remote_thumbnail, thumbnail)
		metadata = {
			"video": "{}.mp4".format(name),
			"width": info["width"],
			"height": info["height"],
			"start_epoch": start_epoch,
			"stop_epoch": stop_epoch,
			"recorded_at": recorded_at,
			"created_at": created_at,
			"test_name": self.test_name,
			"recording_mode": "container",
			"created_by": RECORDING_CREATOR,
			"created_with": "FFmpeg/libx264",
			"composed_video": output.name,
			"thumbnail": thumbnail.name,
			"thumbnail_source": thumbnail_source,
			"thumbnail_time_seconds": thumbnail_time,
		}
		if thumbnail_action:
			metadata["thumbnail_action"] = thumbnail_action
		write_metadata(self.output_directory / METADATA_FILE_NAME, metadata)
		return output

	def _video_start_epoch(self, name, launched):
		"""The host time of the first video frame. x11grab stamps frames with the container's clock, which can differ
		from the host's, so the difference is measured and removed. Falls back to the time recording was started."""
		log = self.exec(["cat", "/tmp/{}.ffmpeg.log".format(name)], check=False).stdout
		start = re.search(r"start: (\d+\.\d+)", log)
		if start is None:
			return launched
		before = time.time()
		container_now = float(self.exec(["date", "+%s.%N"]).stdout)
		return float(start.group(1)) - (container_now - (before + time.time()) / 2)

	def _game_region(self):
		"""(x, y, width, height) of the game window on the virtual display."""
		if tuple(self.window) != tuple(self.screen):
			output = self.exec(["xdotool", "search", "--name", "^Minecraft", "getwindowgeometry", "--shell"],
					check=False).stdout
			values = dict(line.split("=", 1) for line in output.split() if "=" in line)
			if all(key in values for key in ("X", "Y", "WIDTH", "HEIGHT")):
				return tuple(int(values[key]) for key in ("X", "Y", "WIDTH", "HEIGHT"))
		return (0, 0) + tuple(self.window)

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
			artifacts_mounted=mount_output, game_mounted=mount_output and game_volume, block_os_input=block_os_input,
			test_name=test_name)
	try:
		container.wait_until_ready(timeout=ready_timeout)
	except BaseException:
		container.stop()
		raise
	return container


def attach_container(name, token, port, output_directory, screen=DEFAULT_SCREEN, window=None, engine=None,
		ready_timeout=900, block_os_input=False, test_name=None):
	"""Use a container somebody else started, for example with `compose up`, and return once its harness is ready.

	`output_directory` is the host folder that container mounts at /artifacts, with the game folder mounted from its
	`game` subfolder (the layout `start_container` creates), so video and the game's logs land in it. The container is
	left running when the returned object is stopped.
	"""
	container = StartedContainer(find_engine(engine), name, token, port, Path(output_directory), screen, window,
			artifacts_mounted=True, game_mounted=True, owned=False, block_os_input=block_os_input,
			test_name=test_name)
	container.output_directory.mkdir(parents=True, exist_ok=True)
	container.wait_until_ready(timeout=ready_timeout)
	return container
