import os
import signal
import subprocess
import tempfile
import unittest
from datetime import datetime
from pathlib import Path
from unittest.mock import Mock, patch

import harness_test_utils
from harness_test_utils import create_test_output_directory, start_client


class TestOutputDirectoryTest(unittest.TestCase):
    def test_creates_date_folder_with_time_first_test_output_directory(self):
        timestamp = datetime(2026, 12, 28, 7, 43)
        with tempfile.TemporaryDirectory() as temp_directory:
            output_root = Path(temp_directory) / ".tests"

            output_directory = create_test_output_directory("test_main_menu", output_root, timestamp)

            self.assertEqual(output_root / "2026_12_28", output_directory.parent)
            self.assertEqual("0743_test_main_menu", output_directory.name)
            self.assertTrue(output_directory.is_dir())

    def test_uses_a_new_directory_when_test_name_and_minute_repeat(self):
        timestamp = datetime(2026, 12, 28, 7, 43)
        with tempfile.TemporaryDirectory() as temp_directory:
            output_root = Path(temp_directory) / ".tests"

            first_directory = create_test_output_directory("test_main_menu", output_root, timestamp)
            second_directory = create_test_output_directory("test_main_menu", output_root, timestamp)

            self.assertEqual(output_root / "2026_12_28", first_directory.parent)
            self.assertEqual("0743_test_main_menu", first_directory.name)
            self.assertEqual("0743_test_main_menu_2", second_directory.name)
            self.assertTrue(second_directory.is_dir())

    def test_rejects_test_names_that_could_escape_output_root(self):
        with tempfile.TemporaryDirectory() as temp_directory:
            with self.assertRaisesRegex(ValueError, "[Tt]est name"):
                create_test_output_directory("../outside", Path(temp_directory) / ".tests")


class ProjectRootTest(unittest.TestCase):
    def test_a_checkout_finds_its_repository_root(self):
        self.assertEqual(Path(__file__).resolve().parents[3], harness_test_utils.PROJECT_ROOT)


class ActiveDisplaySizeTest(unittest.TestCase):
    def test_half_display_size_halves_each_dimension(self):
        self.assertEqual((960, 540), harness_test_utils.half_display_size((1920, 1080)))

    def test_half_display_size_never_returns_zero(self):
        self.assertEqual((1, 1), harness_test_utils.half_display_size((1, 1)))

    @unittest.skipUnless(os.name == "nt", "Windows display lookup")
    def test_reports_a_positive_display_size_on_windows(self):
        width, height = harness_test_utils.get_active_display_size()

        self.assertGreater(width, 0)
        self.assertGreater(height, 0)

    def test_reports_no_size_when_the_lookup_fails(self):
        with patch.object(harness_test_utils, "_lookup_display_size", side_effect=OSError("no display")):
            self.assertIsNone(harness_test_utils.get_active_display_size())


class StartClientTest(unittest.TestCase):
    def test_starts_gradle_client_with_private_token_and_test_output_directory(self):
        timestamp = datetime(2026, 12, 28, 7, 43)
        process = Mock()
        with tempfile.TemporaryDirectory() as temp_directory:
            project_root = Path(temp_directory) / "project"
            project_root.mkdir()
            output_root = Path(temp_directory) / ".tests"
            environment = {"PATH": "test-path", "TESTKIT_HARNESS_TOKEN": "old-token"}

            with patch.object(harness_test_utils.secrets, "token_urlsafe", return_value="fresh-token"), \
                    patch.object(harness_test_utils, "get_active_display_size", return_value=None):
                with patch.object(harness_test_utils.subprocess, "Popen", return_value=process) as popen:
                    client = start_client(
                        "test_main_menu",
                        port=9092,
                        gradle_arguments=("-PmcWidth=1280",),
                        output_root=output_root,
                        repository_root=project_root,
                        environment=environment,
                        now=timestamp,
                    )

            command = popen.call_args.args[0]
            process_options = popen.call_args.kwargs
            self.assertEqual(str(project_root / "gradlew.bat" if os.name == "nt" else project_root / "gradlew"), command[0])
            self.assertEqual(["--no-daemon", "runClient", "-PtestkitHarnessPort=9092", "-PtestkitBlockOsInput=true",
                              "-PmcWidth=1280"], command[1:])
            self.assertEqual(str(project_root), process_options["cwd"])
            self.assertEqual("fresh-token", process_options["env"]["TESTKIT_HARNESS_TOKEN"])
            self.assertEqual("old-token", environment["TESTKIT_HARNESS_TOKEN"])
            self.assertNotIn("fresh-token", command)
            self.assertEqual(process, client.process)
            self.assertEqual("fresh-token", client.token)
            self.assertEqual(9092, client.port)
            self.assertEqual(output_root / "2026_12_28" / "0743_test_main_menu", client.output_directory)

            if os.name == "nt":
                self.assertEqual(subprocess.CREATE_NEW_PROCESS_GROUP, process_options["creationflags"])
            else:
                self.assertTrue(process_options["start_new_session"])

    def _started_command(self, display_size, gradle_arguments=()):
        with tempfile.TemporaryDirectory() as temp_directory:
            with patch.object(harness_test_utils, "get_active_display_size", return_value=display_size):
                with patch.object(harness_test_utils.subprocess, "Popen", return_value=Mock()) as popen:
                    start_client(
                        "test_main_menu",
                        gradle_arguments=gradle_arguments,
                        output_root=Path(temp_directory) / ".tests",
                        repository_root=temp_directory,
                        environment={},
                    )
        return popen.call_args.args[0][1:]

    def test_sizes_the_client_window_to_half_of_the_active_display(self):
        command = self._started_command((2560, 1440))

        self.assertEqual(["--no-daemon", "runClient", "-PtestkitHarnessPort=9090", "-PtestkitBlockOsInput=true",
                          "-PmcWidth=1280", "-PmcHeight=720"], command)

    def test_rounds_odd_display_sizes_down(self):
        command = self._started_command((1921, 1081))

        self.assertIn("-PmcWidth=960", command)
        self.assertIn("-PmcHeight=540", command)

    def test_keeps_explicit_window_size_arguments(self):
        command = self._started_command((2560, 1440), ("-PmcWidth=800",))

        self.assertEqual(1, len([argument for argument in command if argument.startswith("-PmcWidth=")]))
        self.assertIn("-PmcWidth=800", command)
        self.assertIn("-PmcHeight=720", command)

    def test_leaves_window_size_alone_when_the_display_size_is_unknown(self):
        command = self._started_command(None)

        self.assertEqual(["--no-daemon", "runClient", "-PtestkitHarnessPort=9090", "-PtestkitBlockOsInput=true"],
                         command)

    def test_blocks_operating_system_input_by_default(self):
        command = self._started_command(None)

        self.assertIn("-PtestkitBlockOsInput=true", command)

    def test_keeps_an_explicit_input_blocking_choice(self):
        command = self._started_command(None, ("-PtestkitBlockOsInput=false",))

        self.assertEqual(["-PtestkitBlockOsInput=false"],
                         [argument for argument in command if argument.startswith("-PtestkitBlockOsInput=")])

    def test_rejects_invalid_port_before_creating_output_directory(self):
        with tempfile.TemporaryDirectory() as temp_directory:
            output_root = Path(temp_directory) / ".tests"

            with self.assertRaisesRegex(ValueError, "port"):
                start_client("test_main_menu", port=0, output_root=output_root)

            self.assertFalse(output_root.exists())

    def test_stop_sends_interrupt_and_waits_for_client_process(self):
        process = Mock()
        process.poll.return_value = None
        client = harness_test_utils.StartedClient(process, "test-token", 9090, Path(".tests/test"))

        if os.name == "nt":
            client.stop(timeout=12)
            process.send_signal.assert_called_once_with(signal.CTRL_BREAK_EVENT)
        else:
            with patch.object(harness_test_utils.os, "killpg") as kill_process_group:
                client.stop(timeout=12)
            kill_process_group.assert_called_once_with(process.pid, signal.SIGINT)

        process.wait.assert_called_once_with(timeout=12)

    def test_stop_kills_process_tree_on_windows_when_wait_times_out(self):
        process = Mock()
        process.poll.return_value = None
        process.wait.side_effect = [subprocess.TimeoutExpired("gradle", 12), None]
        client = harness_test_utils.StartedClient(process, "test-token", 9090, Path(".tests/test"))

        # CTRL_BREAK_EVENT only exists on Windows, so supply it for other platforms.
        ctrl_break = getattr(signal, "CTRL_BREAK_EVENT", 1)
        with patch.object(harness_test_utils.signal, "CTRL_BREAK_EVENT", ctrl_break, create=True):
            with patch.object(harness_test_utils.os, "name", "nt"):
                with patch.object(harness_test_utils.subprocess, "run") as run_taskkill:
                    client.stop(timeout=12)

        process.send_signal.assert_called_once_with(ctrl_break)
        run_taskkill.assert_called_once_with(
            ["taskkill", "/PID", str(process.pid), "/T", "/F"],
            check=False,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
        )
        process.kill.assert_not_called()
        self.assertEqual(2, process.wait.call_count)
        self.assertEqual({"timeout": 12}, process.wait.call_args_list[0].kwargs)
        process.wait.assert_called_with()

    def test_context_manager_stops_the_client(self):
        process = Mock()
        process.poll.return_value = None
        client = harness_test_utils.StartedClient(process, "test-token", 9090, Path(".tests/test"))

        # Keeps the Mock process away from the real process group call on POSIX.
        with patch.object(harness_test_utils.os, "killpg", create=True):
            with client as running_client:
                self.assertIs(client, running_client)

        process.wait.assert_called_once_with(timeout=30)


if __name__ == "__main__":
    unittest.main()