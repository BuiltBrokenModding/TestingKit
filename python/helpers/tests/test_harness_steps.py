import tempfile
import unittest
from contextlib import contextmanager
from pathlib import Path
from unittest import mock

from fake_game import CREATIVE_LEFT, CREATIVE_TOP, FakeGame, button
from harness_client import ACTION_WAIT_MILLIS
from harness_driver import CheckReport, HarnessDriver
from harness_steps import (CREATIVE_TABS, MAIN_MENU_ITEMS, HarnessSteps, WorldSettings, creative_tab_center,
		slot_center)
from testkit_harness import constants
from testkit_harness.ttypes import (GameRuleResult, HarnessError, HarnessFailure, OperationPayload, OperationResult,
		OperationState)


class StepsTestCase(unittest.TestCase):

	def setUp(self):
		patcher = mock.patch("time.sleep")
		patcher.start()
		self.addCleanup(patcher.stop)
		self._directory = tempfile.TemporaryDirectory()
		self.addCleanup(self._directory.cleanup)
		self.root = Path(self._directory.name)
		self.output = self.root / "output"
		self.output.mkdir()
		self.game_directory = self.root / "game"

	def build(self, worlds=(), use_game_directory=False, screenshots=False):
		self.game = FakeGame(worlds, game_directory=self.game_directory)
		self.driver = HarnessDriver(self.game, self.output, pause=0)
		self.report = CheckReport("steps", self.output)
		directory = self.game_directory if use_game_directory else None
		self.steps = HarnessSteps(self.game, self.driver, self.report, game_directory=directory,
				screenshots=screenshots)
		return self.steps

	def failed_checks(self):
		return [result["check"] for result in self.report.results if not result["passed"]]


class WorldLoadClickTest(unittest.TestCase):

	def click(self, state, key=None):
		error = None if key is None else HarnessError(key=key, message="failed", details={})
		harness = FakeGame()
		harness.clickMouseButton = mock.Mock(return_value=OperationResult(operationId="7", state=state, error=error))
		report = mock.Mock()
		with mock.patch("time.sleep"):
			steps = HarnessSteps(harness, HarnessDriver(harness, ".", pause=0), report)
			steps.click_that_loads_a_world(button("play", 0, 0, 10, 10))
		return report

	def test_an_unfinished_click_while_the_world_loads_is_noted(self):
		for state in (OperationState.QUEUED, OperationState.RUNNING):
			with self.subTest(state):
				report = self.click(state)

				report.note.assert_called_once()

	def test_a_failed_click_is_raised(self):
		for key in (constants.ERROR_OPERATION_TIMEOUT, constants.ERROR_INPUT_POSITION_MISMATCH):
			with self.subTest(key), self.assertRaises(HarnessFailure):
				self.click(OperationState.FAILED, key)


class WorldSettingsTest(unittest.TestCase):

	def test_defaults_are_a_creative_superflat_world(self):
		settings = WorldSettings("demo")

		self.assertEqual(("demo", "creative", "superflat"), (settings.name, settings.game_mode, settings.world_type))

	def test_invalid_settings_are_rejected(self):
		for arguments in (("",), ("   ",), ("x" * 33,), ("demo", "peaceful"), ("demo", "creative", "mountains")):
			with self.assertRaises(ValueError, msg=repr(arguments)):
				WorldSettings(*arguments)


class GeometryTest(unittest.TestCase):

	def test_every_creative_tab_has_a_distinct_center(self):
		centers = {creative_tab_center(CREATIVE_LEFT, CREATIVE_TOP, slot) for slot, _ in CREATIVE_TABS}

		self.assertEqual(12, len(centers))

	def test_tab_slots_outside_the_two_rows_are_rejected(self):
		for slot in (-1, 12, "1"):
			with self.assertRaises(ValueError, msg=repr(slot)):
				creative_tab_center(0, 0, slot)

	def test_slot_center_steps_by_the_slot_size(self):
		first = slot_center(0, 0, (9, 112), 0)
		second = slot_center(0, 0, (9, 112), 1)

		self.assertEqual((18, 0), (second[0] - first[0], second[1] - first[1]))


class MainMenuStepsTest(StepsTestCase):

	def test_waiting_for_the_main_menu_is_recorded(self):
		self.build()

		screen = self.steps.wait_for_main_menu(timeout=1)

		self.assertEqual("MainMenuScreen", screen.screen)
		self.assertTrue(self.report.ok)

	def test_waiting_for_the_main_menu_times_out_elsewhere(self):
		self.build()
		self.game.screen_name = "TitleScreen"

		with self.assertRaises(TimeoutError):
			self.steps.wait_for_main_menu(timeout=0.2)

	def test_every_menu_item_opens_its_screen_and_returns_with_escape(self):
		self.build()

		for name, (expected, _, _) in MAIN_MENU_ITEMS.items():
			with self.subTest(name):
				self.assertEqual(expected, self.steps.open_main_menu_item(name).screen)
				self.steps.return_to_main_menu("escape")

		self.assertTrue(self.report.ok, self.failed_checks())

	def test_every_menu_item_returns_with_the_back_button(self):
		self.build()

		for name in MAIN_MENU_ITEMS:
			with self.subTest(name):
				self.steps.open_main_menu_item(name)
				self.steps.return_to_main_menu("button")

		self.assertTrue(self.report.ok, self.failed_checks())

	def test_an_unknown_menu_item_is_rejected(self):
		self.build()

		with self.assertRaises(ValueError):
			self.steps.open_main_menu_item("quit-the-game")

	def test_an_unknown_way_back_is_rejected(self):
		self.build()
		self.steps.open_main_menu_item("options")

		with self.assertRaises(ValueError):
			self.steps.close_screen("telepathy")

	def test_a_menu_item_that_does_not_open_is_recorded_as_a_failed_check(self):
		self.build()
		self.game.screen_name = "MainMenuScreen"
		MAIN_MENU_ITEMS_BACKUP = dict(MAIN_MENU_ITEMS)
		self.addCleanup(lambda: MAIN_MENU_ITEMS.update(MAIN_MENU_ITEMS_BACKUP))
		MAIN_MENU_ITEMS["options"] = ("SomethingElseScreen", "button", 4)

		self.steps.open_main_menu_item("options", timeout=0.2)

		self.assertFalse(self.report.ok)


class WorldListStepsTest(StepsTestCase):

	def test_an_empty_world_list_has_nothing_to_select(self):
		self.build()

		selection = self.steps.open_world_list()

		self.assertFalse(self.steps.select_first_world(selection))
		self.assertEqual("WorldSelectionScreen", selection.screen)

	def test_the_first_world_row_can_be_selected(self):
		self.build([{"name": "alpha", "mode": "creative", "type": "default"}])

		selection = self.steps.open_world_list()

		self.assertTrue(self.steps.select_first_world(selection))
		self.assertEqual("alpha", self.game.selected)

	def test_a_listed_world_is_found_by_searching_for_it(self):
		self.build([{"name": "alpha", "mode": "creative", "type": "default"},
				{"name": "beta", "mode": "creative", "type": "default"}])
		self.steps.open_world_list()

		self.assertTrue(self.steps.world_listed("beta"))
		self.assertFalse(self.steps.world_listed("gamma"))

	def test_searching_leaves_the_search_box_empty_again(self):
		self.build([{"name": "alpha", "mode": "creative", "type": "default"}])
		self.steps.open_world_list()

		self.steps.world_listed("alpha")

		self.assertEqual("", self.game.search)

	def test_file_based_world_check_needs_a_game_directory(self):
		self.build()

		with self.assertRaises(ValueError):
			self.steps.world_saved("alpha")

	def test_file_based_world_check_reads_the_saves_folder(self):
		self.build(use_game_directory=True)
		folder = self.game_directory / "saves" / "alpha"
		folder.mkdir(parents=True)
		(folder / "level.dat").write_bytes(b"data")

		self.assertTrue(self.steps.world_saved("alpha"))
		self.assertFalse(self.steps.world_saved("beta"))
		self.assertEqual(["alpha"], self.steps.saved_worlds())


class CreateWorldStepsTest(StepsTestCase):

	def test_create_world_uses_the_requested_settings(self):
		self.build()
		selection = self.steps.open_world_list()

		self.steps.create_world(WorldSettings("my world", "creative", "superflat"), selection)
		self.steps.wait_in_world(timeout=1)

		self.assertEqual([{"name": "my world", "mode": "creative", "type": "superflat"}], self.game.worlds)
		self.assertTrue(self.report.ok, self.failed_checks())

	def test_create_world_supports_survival_default_worlds(self):
		self.build()
		selection = self.steps.open_world_list()

		self.steps.create_world(WorldSettings("plain", "survival", "default"), selection)

		self.assertEqual([{"name": "plain", "mode": "survival", "type": "default"}], self.game.worlds)

	def test_create_world_opens_the_world_list_itself_when_not_given_one(self):
		self.build()

		self.steps.create_world(WorldSettings("auto"))

		self.assertEqual(["auto"], [world["name"] for world in self.game.worlds])

	def test_create_world_clears_the_default_name_first(self):
		self.build()
		selection = self.steps.open_world_list()

		self.steps.create_world(WorldSettings("fresh"), selection)

		self.assertEqual("fresh", self.game.worlds[0]["name"])

	def test_screenshots_are_saved_only_when_asked_for(self):
		self.build()
		self.steps.create_world(WorldSettings("quiet"))
		self.assertEqual([], sorted(self.output.glob("*.png")))

		self.build(screenshots=True)
		self.steps.create_world(WorldSettings("loud"))

		self.assertEqual(1, len(sorted(self.output.glob("*create_world_options.png"))))


class EnterWorldStepsTest(StepsTestCase):

	def test_a_missing_world_is_created_then_entered(self):
		self.build(use_game_directory=True)

		outcome = self.steps.enter_world(WorldSettings("demo"), timeout=1)

		self.assertEqual("created", outcome)
		self.assertEqual("", self.game.screen_name)
		self.assertTrue(self.game.focus)
		self.assertTrue(self.report.ok, self.failed_checks())

	def test_an_existing_world_is_opened_not_created_again(self):
		self.build([{"name": "demo", "mode": "creative", "type": "superflat"}], use_game_directory=True)
		folder = self.game_directory / "saves" / "demo"
		folder.mkdir(parents=True)
		(folder / "level.dat").write_bytes(b"data")

		outcome = self.steps.enter_world(WorldSettings("demo"), timeout=1)

		self.assertEqual("opened", outcome)
		self.assertEqual(1, len(self.game.worlds))
		self.assertEqual("demo", self.game.current_world["name"])

	def test_without_a_game_folder_the_world_list_decides(self):
		self.build([{"name": "demo", "mode": "creative", "type": "superflat"}])

		self.assertEqual("opened", self.steps.enter_world(WorldSettings("demo"), timeout=1))

		self.steps.save_and_quit()
		self.game.worlds.clear()

		self.assertEqual("created", self.steps.enter_world(WorldSettings("demo"), timeout=1))

	def test_a_missing_world_is_an_error_when_creating_is_not_allowed(self):
		self.build()

		with self.assertRaises(LookupError):
			self.steps.enter_world(WorldSettings("demo"), create_if_missing=False, timeout=1)

	def test_play_world_fails_clearly_for_an_unknown_world(self):
		self.build()

		with self.assertRaises(LookupError):
			self.steps.play_world("nothing")


class SequenceStepsTest(StepsTestCase):

	def enter(self):
		self.build()
		self.steps.enter_world(WorldSettings("demo"), timeout=1)
		self.game.sequences.clear()

	def test_waiting_in_the_world_awaits_it_and_then_takes_focus_without_sleeping(self):
		self.build()
		self.steps.create_world(WorldSettings("demo"))
		self.game.sequences.clear()

		with mock.patch("time.sleep") as sleep:
			self.steps.wait_in_world(timeout=1)

		sleep.assert_not_called()
		self.assertEqual([["awaitWorldLoaded", "awaitScreen", "setWindowFocus"]], self.game.sequences)
		self.assertTrue(self.game.focus)
		self.assertTrue(self.report.ok, self.failed_checks())

	def test_waiting_for_a_world_that_never_loads_times_out_without_taking_focus(self):
		self.build()

		with self.assertRaises(TimeoutError):
			self.steps.wait_in_world(timeout=1)

		self.assertIsNone(self.game.focus)

	def test_a_chat_command_is_one_sequence_without_sleeping(self):
		self.enter()

		with mock.patch("time.sleep") as sleep:
			self.steps.run_chat_command("/time set day")

		sleep.assert_not_called()
		self.assertEqual([["clickKey", "awaitScreen", "typeText", "clickKey", "awaitScreen"]], self.game.sequences)
		self.assertEqual(["/time set day"], self.game.commands)

	def test_nothing_is_typed_when_chat_does_not_open(self):
		self.build()

		with self.assertRaises(TimeoutError):
			self.steps.run_chat_command("/time set day")

		self.assertNotIn(("type", "/time set day"), self.game.calls)

	def test_a_long_sequence_is_waited_for(self):
		self.enter()
		self.game.unfinished_answers = 3

		self.steps.run_chat_command("/weather clear")

		self.assertEqual(["/weather clear"], self.game.commands)

	def test_save_and_quit_awaits_the_pause_menu_and_the_unloaded_world(self):
		self.enter()

		self.steps.save_and_quit(timeout=1)

		self.assertEqual([["clickKey", "awaitScreen"], ["awaitWorldUnloaded", "awaitScreen"]], self.game.sequences)

	def test_the_creative_inventory_is_opened_and_closed_with_awaits(self):
		self.enter()

		self.steps.open_creative_inventory()
		self.steps.close_creative_inventory()

		self.assertEqual([["clickKey", "awaitScreen"], ["clickKey", "awaitScreen"]], self.game.sequences)


class InWorldStepsTest(StepsTestCase):

	def enter(self, mode="creative"):
		self.build()
		self.steps.enter_world(WorldSettings("demo", mode, "superflat"), timeout=1)

	def test_turn_off_weather_disables_the_selected_world_weather_cycle(self):
		self.build()
		rule = GameRuleResult("doWeatherCycle", "true", "false", True)
		self.steps.harness.setGameRule = mock.Mock(return_value=OperationResult(operationId="1",
				state=OperationState.SUCCEEDED, payload=OperationPayload(gameRule=rule)))

		result = self.steps.turn_off_weather("minecraft:the_nether")

		self.steps.harness.setGameRule.assert_called_once_with("minecraft:the_nether", "doWeatherCycle", "false",
				ACTION_WAIT_MILLIS)
		self.assertEqual(rule, result)

	def test_turn_off_day_cycle_disables_the_selected_world_daylight_cycle(self):
		self.build()
		self.steps.harness.setGameRule = mock.Mock(return_value=OperationResult(operationId="1",
				state=OperationState.FAILED,
				error=HarnessError(key=constants.ERROR_DIMENSION_NOT_LOADED, message="failed", details={})))

		with self.assertRaises(HarnessFailure):
			self.steps.turn_off_day_cycle("minecraft:the_nether")

		self.steps.harness.setGameRule.assert_called_once_with("minecraft:the_nether", "doDaylightCycle", "false",
				ACTION_WAIT_MILLIS)

	def test_chat_commands_are_sent_in_order_and_chat_closes(self):
		self.enter()

		self.steps.run_chat_commands(["/time set day", "/weather clear"])

		self.assertEqual(["/time set day", "/weather clear"], self.game.commands)
		self.assertEqual("", self.game.screen_name)
		self.assertTrue(self.report.ok, self.failed_checks())

	def test_save_and_quit_returns_to_the_main_menu(self):
		self.enter()

		self.steps.save_and_quit(timeout=1)

		self.assertEqual("MainMenuScreen", self.game.screen_name)
		self.assertTrue(self.report.ok, self.failed_checks())

	def test_saved_world_can_be_entered_again(self):
		self.enter()
		self.steps.save_and_quit(timeout=1)

		self.assertEqual("opened", self.steps.enter_world(WorldSettings("demo"), timeout=1))

	def test_creative_tabs_can_all_be_selected(self):
		self.enter()
		origin = self.steps.open_creative_inventory()

		self.assertEqual((CREATIVE_LEFT, CREATIVE_TOP), origin)
		for slot, name in CREATIVE_TABS:
			with self.subTest(name):
				self.steps.select_creative_tab(origin, slot)
				self.assertEqual(slot, self.game.selected_tab)

	def test_closing_the_creative_inventory_returns_to_the_world(self):
		self.enter()
		self.steps.open_creative_inventory()

		self.steps.close_creative_inventory()

		self.assertEqual("", self.game.screen_name)

	def test_survival_worlds_have_no_creative_inventory(self):
		self.enter("survival")

		with self.assertRaises(TimeoutError):
			self.steps.open_creative_inventory(timeout=0.2)


class SectionRecordingGame(FakeGame):

	def __init__(self):
		super().__init__()
		self.sections = []
		self.depth = 0

	@contextmanager
	def section(self, title):
		self.sections.append((self.depth, title))
		self.depth += 1
		try:
			yield
		finally:
			self.depth -= 1


class SectionStepsTest(unittest.TestCase):

	def test_steps_name_their_sections(self):
		with mock.patch("time.sleep"), tempfile.TemporaryDirectory() as directory:
			game = SectionRecordingGame()
			steps = HarnessSteps(game, HarnessDriver(game, directory, pause=0))

			steps.open_main_menu_item("options")
			steps.return_to_main_menu()
			steps.enter_world(WorldSettings("demo"), timeout=1)
			steps.run_chat_commands(["/time set day"])
			origin = steps.open_creative_inventory()
			steps.select_creative_tab(origin, 0)
			steps.close_creative_inventory()
			steps.save_and_quit(timeout=1)
			steps.enter_world(WorldSettings("demo"), timeout=1)

		self.assertEqual([
			(0, "Open menu: options"),
			(0, "World Setup: demo"), (1, "Open menu: singleplayer"), (1, "Create world"),
			(0, "Chat commands"),
			(0, "Open inventory"), (0, "Select tab"), (0, "Close inventory"),
			(0, "Save and quit"),
			(0, "World Setup: demo"), (1, "Open menu: singleplayer"), (1, "Open world"),
		], game.sections)


class WithoutReportTest(unittest.TestCase):

	def test_steps_work_without_a_report(self):
		with mock.patch("time.sleep"), tempfile.TemporaryDirectory() as directory:
			game = FakeGame()
			steps = HarnessSteps(game, HarnessDriver(game, directory, pause=0))

			steps.wait_for_main_menu(timeout=1)
			steps.open_main_menu_item("options")

			self.assertEqual("OptionsScreen", game.screen_name)


if __name__ == "__main__":
	unittest.main()
