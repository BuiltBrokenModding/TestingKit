import json
import subprocess
import tempfile
import time
import unittest
from pathlib import Path

from unittest import mock

from container_harness import (TOKEN_ENVIRONMENT_VARIABLE, StartedContainer, attach_container, build_run_command,
		container_name, find_engine, free_loopback_port, prepare_output_mounts)


class FakeEngine:
	"""Stands in for `StartedContainer._run`, answering the commands a recording makes."""

	def __init__(self, geometry="", options=""):
		self.commands = []
		self.geometry = geometry
		self.options = options
		self.video_start = time.time()

	def __call__(self, arguments, check=True, timeout=120, **options):
		self.commands.append(list(arguments))
		output, code = "", 0
		if "pidof" in arguments:
			code = 1
		elif "date" in arguments:
			output = "{:.6f}\n".format(time.time())
		elif "ffprobe" in arguments:
			output = json.dumps({"streams": [{"width": 1280, "height": 720, "nb_read_frames": "90"}],
					"format": {"duration": "6.0"}})
		elif "xdotool" in arguments:
			output = self.geometry
		elif "cat" in arguments and arguments[-1].endswith("options.txt"):
			output = self.options
		elif "cat" in arguments:
			output = "  Duration: N/A, start: {:.6f}, bitrate: 1 kb/s\n".format(self.video_start)
		return subprocess.CompletedProcess(arguments, code, stdout=output)

	def command_containing(self, text):
		return next(command for command in self.commands if any(text in argument for argument in command))


class ContainerVideoTest(unittest.TestCase):

	def setUp(self):
		self.root = tempfile.TemporaryDirectory()
		self.addCleanup(self.root.cleanup)
		self.output = Path(self.root.name)

	def record(self, engine, block_os_input=True, window=None):
		container = StartedContainer("podman", "name", "token", 1, self.output, (1280, 720), window,
				artifacts_mounted=True, block_os_input=block_os_input, test_name="test_container_video")
		with mock.patch.object(container, "_run", engine), mock.patch("container_harness.time.sleep"):
			container.start_video("tour")
			engine.video_start = time.time()
			(self.output / "actions.jsonl").write_text(json.dumps(
					{"t": engine.video_start + 1.0, "method": "setMousePosition", "args": [50.0, 100.0]}) + "\n",
					encoding="utf-8")
			video = container.stop_video()
		return container, video

	def draw_mouse(self, engine):
		command = engine.command_containing("x11grab")
		return command[command.index("-draw_mouse") + 1]

	def test_the_system_pointer_is_hidden_only_when_os_input_is_blocked(self):
		for blocked, expected in ((True, "0"), (False, "1")):
			with self.subTest(blocked=blocked):
				engine = FakeEngine()
				self.record(engine, block_os_input=blocked)
				self.assertEqual(expected, self.draw_mouse(engine))

	def test_stopping_renders_a_copy_with_the_harness_cursor(self):
		engine = FakeEngine()

		container, video = self.record(engine)

		self.assertEqual(self.output / "tour.mp4", video)
		self.assertEqual(self.output / "tour_composed.mp4", container.last_composed_video)
		# GUI scale 3 at 1280x720: the GUI is 427x240 units
		self.assertIn("\\pos(150,300)", (self.output / "tour.ass").read_text(encoding="utf-8"))
		command = engine.command_containing("subtitles=/artifacts/tour.ass")
		self.assertEqual("/artifacts/tour_composed.mp4", command[-1])
		self.assertIn("title=test_container_video", command)
		thumbnail = engine.command_containing("tour_thumbnail.jpg")
		self.assertEqual("1.000", thumbnail[thumbnail.index("-ss") + 1])
		self.assertEqual("/artifacts/tour_thumbnail.jpg", thumbnail[-1])
		self.assertIn("test_container_video", (self.output / "tour_thumbnail.ass").read_text(encoding="utf-8"))
		metadata = json.loads((self.output / "recording.json").read_text(encoding="utf-8"))
		self.assertEqual("container", metadata["recording_mode"])
		self.assertEqual("first_action", metadata["thumbnail_source"])
		self.assertEqual("test_container_video", metadata["test_name"])

	def test_videos_are_written_so_the_host_user_can_change_and_delete_them(self):
		engine = FakeEngine()

		self.record(engine)

		for writer in ("x11grab", "subtitles="):
			with self.subTest(writer=writer):
				command = engine.command_containing(writer)
				self.assertTrue(command[command.index("-c") + 1].startswith("umask 0; "), command)

	def test_the_cursor_follows_the_window_position_and_gui_scale_option(self):
		engine = FakeEngine(geometry="WINDOW=1\nX=240\nY=60\nWIDTH=800\nHEIGHT=600\n", options="guiScale:2\n")

		self.record(engine, window=(800, 600))

		self.assertIn("\\pos(340,260)", (self.output / "tour.ass").read_text(encoding="utf-8"))

	def test_harness_connections_log_their_calls_into_the_output_folder(self):
		container = StartedContainer("podman", "name", "token", 1, self.output, (1280, 720), None)

		with mock.patch("container_harness.HarnessClient") as client:
			container.harness()

		self.assertEqual(self.output / "actions.jsonl", client.call_args.kwargs["action_log"].path)


class ContainerHarnessTest(unittest.TestCase):

	def test_host_folders_are_labelled_so_selinux_hosts_let_the_container_use_them(self):
		command = build_run_command("podman", "name", "image", 1, (1280, 720), output_directory=Path("out"),
				overrides="inputs")

		volumes = [command[index + 1] for index, argument in enumerate(command) if argument == "--volume"]
		self.assertEqual([
			"testkit-gradle-cache:/home/minecraft/.gradle",
			"out:/artifacts:z",
			"{}:/workspace/.tests/client:z".format(Path("out") / "game"),
			"inputs:/overrides:ro,z",
		], volumes)

	def test_compose_labels_every_host_folder_for_selinux_hosts(self):
		compose = Path(__file__).resolve().parents[3] / "compose.yaml"

		mounts = compose.read_text(encoding="utf-8").split("- type: bind")[1:]

		self.assertEqual(3, len(mounts))
		for mount in mounts:
			self.assertIn("selinux: z", mount)

	def test_run_command_publishes_only_on_loopback(self):
		command = build_run_command("podman", "name", "image", 4567, (1280, 720))

		self.assertIn("127.0.0.1:4567:9090", command)
		self.assertEqual("image", command[-1])

	def test_run_command_never_contains_the_token_value(self):
		command = build_run_command("podman", "name", "image", 4567, (1280, 720))

		index = command.index(TOKEN_ENVIRONMENT_VARIABLE)
		self.assertEqual("--env", command[index - 1])
		self.assertFalse(any("=" in argument for argument in command if argument == TOKEN_ENVIRONMENT_VARIABLE))

	def test_run_command_passes_screen_and_input_options(self):
		command = build_run_command("docker", "name", "image", 1, (854, 480), window=(800, 600), block_os_input=True)

		for expected in ("TESTKIT_SCREEN_WIDTH=854", "TESTKIT_SCREEN_HEIGHT=480", "TESTKIT_WINDOW_WIDTH=800",
				"TESTKIT_WINDOW_HEIGHT=600", "TESTKIT_BLOCK_OS_INPUT=true"):
			self.assertIn(expected, command)

	def test_run_command_leaves_out_the_window_when_it_matches_the_screen(self):
		command = build_run_command("docker", "name", "image", 1, (1280, 720))

		self.assertFalse(any(argument.startswith("TESTKIT_WINDOW_") for argument in command))
		self.assertIn("TESTKIT_BLOCK_OS_INPUT=false", command)

	def test_run_command_mounts_the_gradle_cache_volume_unless_disabled(self):
		with_cache = build_run_command("docker", "name", "image", 1, (1280, 720), gradle_volume="cache")
		without_cache = build_run_command("docker", "name", "image", 1, (1280, 720), gradle_volume=None)

		self.assertIn("cache:/home/minecraft/.gradle", with_cache)
		self.assertNotIn("--volume", without_cache)

	def test_run_command_mounts_output_and_game_folders(self):
		command = build_run_command("docker", "name", "image", 1, (1280, 720), gradle_volume=None,
				output_directory=Path("out"))

		self.assertIn("{}:/artifacts:z".format(Path("out")), command)
		self.assertIn("{}:/workspace/.tests/client:z".format(Path("out") / "game"), command)
		self.assertNotIn("/overrides", " ".join(command))

	def test_run_command_can_leave_the_game_folder_inside_the_container(self):
		command = build_run_command("docker", "name", "image", 1, (1280, 720), gradle_volume=None,
				output_directory=Path("out"), game_volume=False)

		self.assertIn("{}:/artifacts:z".format(Path("out")), command)
		self.assertNotIn("/workspace/.tests/client", " ".join(command))

	def test_run_command_mounts_overrides_read_only(self):
		command = build_run_command("docker", "name", "image", 1, (1280, 720), gradle_volume=None,
				overrides=Path("my overrides"))

		self.assertIn("{}:/overrides:ro,z".format(Path("my overrides")), command)

	def test_prepare_output_mounts_creates_the_game_folder_and_returns_it(self):
		with tempfile.TemporaryDirectory() as root:
			game = prepare_output_mounts(Path(root) / "run")

			self.assertEqual(Path(root) / "run" / "game", game)
			self.assertTrue(game.is_dir())

	def test_attached_container_is_not_removed_when_stopped(self):
		with tempfile.TemporaryDirectory() as root:
			with mock.patch.object(StartedContainer, "wait_until_ready"), \
					mock.patch("shutil.which", return_value="podman"):
				attached = attach_container("compose_client_1", "token", 9090, root, (1280, 720), engine="podman")
			self.assertTrue(attached.artifacts_mounted)
			self.assertTrue(attached.game_mounted)
			self.assertEqual(Path(root), attached.output_directory)
			with mock.patch.object(StartedContainer, "_run") as run, \
					mock.patch.object(StartedContainer, "logs", return_value="log"):
				attached.stop()
			self.assertEqual([], [call for call in run.call_args_list if call.args[0][0] == "rm"])
			self.assertTrue((Path(root) / "container.log").is_file())

	def test_started_container_is_removed_when_stopped(self):
		with tempfile.TemporaryDirectory() as root:
			container = StartedContainer("podman", "name", "token", 1, root, (1280, 720), None)
			with mock.patch.object(StartedContainer, "_run") as run, \
					mock.patch.object(StartedContainer, "logs", return_value="log"):
				container.stop()
			self.assertEqual([["rm", "--force", "name"]], [call.args[0] for call in run.call_args_list])

	def test_run_command_rejects_invalid_screen_sizes(self):
		for screen in ((0, 720), (1280, -1), (1280.5, 720)):
			with self.subTest(screen=screen):
				with self.assertRaises(ValueError):
					build_run_command("docker", "name", "image", 1, screen)

	def test_container_name_is_safe_and_unique(self):
		first = container_name("main_menu")
		second = container_name("main_menu")

		self.assertRegex(first, r"^testkit-main_menu-[0-9a-f]{6}$")
		self.assertNotEqual(first, second)
		self.assertEqual("testkit-a-fixed", container_name("a", suffix="fixed"))

	def test_container_name_rejects_unsafe_test_names(self):
		for name in ("", "has space", "../escape", "semi;colon"):
			with self.subTest(name=name):
				with self.assertRaises(ValueError):
					container_name(name)

	def test_find_engine_rejects_unknown_engines(self):
		with self.assertRaises(ValueError):
			find_engine("lxc")

	def test_find_engine_reads_the_environment_variable(self):
		with self.assertRaises(ValueError):
			find_engine(environment={"TESTKIT_CONTAINER_ENGINE": "nerdctl"})

	def test_free_loopback_port_is_a_valid_port(self):
		port = free_loopback_port()

		self.assertTrue(1 <= port <= 65535)


if __name__ == "__main__":
	unittest.main()
