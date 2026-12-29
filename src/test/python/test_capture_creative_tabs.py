import tempfile
import unittest
from pathlib import Path
from types import SimpleNamespace

from capture_creative_tabs import GAME_RULE_COMMANDS, WORLD_NAME
from harness_driver import clickable_buttons
from harness_steps import CREATIVE_TABS, creative_tab_center, gui_origin_from_search_field
from harness_worlds import with_option, world_exists


def _button(start_x, start_y, end_x, end_y, clickable=True, class_name="net.minecraft.client.gui.widget.button.Button"):
    bounds = SimpleNamespace(startX=start_x, startY=start_y, endX=end_x, endY=end_y)
    return SimpleNamespace(className=class_name, bounds=bounds, clickable=clickable)


class CreativeTabGeometryTest(unittest.TestCase):
    def test_lists_all_twelve_tabs_with_unique_file_safe_names(self):
        self.assertEqual(12, len(CREATIVE_TABS))
        names = [name for _, name in CREATIVE_TABS]
        self.assertEqual(len(names), len(set(names)))
        self.assertEqual(list(range(12)), sorted(index for index, _ in CREATIVE_TABS))
        for name in names:
            self.assertRegex(name, r"^[a-z0-9_]+$")

    def test_top_row_tabs_sit_above_the_inventory_and_bottom_row_below_it(self):
        top_x, top_y = creative_tab_center(100, 50, 0)
        self.assertEqual((114, 50 - 32 + 16), (top_x, top_y))
        bottom_x, bottom_y = creative_tab_center(100, 50, 6)
        self.assertEqual((114, 50 + 136 + 16), (bottom_x, bottom_y))

    def test_inner_columns_are_spaced_by_the_tab_width_plus_one_pixel_gap(self):
        first = creative_tab_center(0, 0, 0)[0]
        second = creative_tab_center(0, 0, 1)[0]
        third = creative_tab_center(0, 0, 2)[0]
        self.assertEqual(14, first)
        self.assertEqual(28 + 1, second - first)
        self.assertEqual(28 + 1, third - second)

    def test_saved_hotbars_search_and_survival_inventory_are_aligned_to_the_right_edge(self):
        self.assertEqual(195 - 2 * 28 + 2 + 14, creative_tab_center(0, 0, 4)[0])
        self.assertEqual(195 - 28 + 2 + 14, creative_tab_center(0, 0, 5)[0])
        self.assertEqual(195 - 28 + 2 + 14, creative_tab_center(0, 0, 11)[0])

    def test_bottom_row_column_four_stays_on_the_left(self):
        self.assertEqual(28 * 4 + 4 + 14, creative_tab_center(0, 0, 10)[0])

    def test_rejects_unknown_tab_index(self):
        with self.assertRaises(ValueError):
            creative_tab_center(0, 0, 12)

    def test_origin_comes_from_the_search_field(self):
        search = SimpleNamespace(bounds=SimpleNamespace(startX=482, startY=56, endX=562, endY=65))
        self.assertEqual((400, 50), gui_origin_from_search_field(search))


class OptionsTest(unittest.TestCase):
    def test_replaces_an_existing_option_line(self):
        text = "version:1631\ntutorialStep:movement\nfov:0.0\n"
        self.assertEqual("version:1631\ntutorialStep:none\nfov:0.0\n", with_option(text, "tutorialStep", "none"))

    def test_appends_a_missing_option_line(self):
        self.assertEqual("version:1631\ntutorialStep:none\n", with_option("version:1631\n", "tutorialStep", "none"))
        self.assertEqual("tutorialStep:none\n", with_option("", "tutorialStep", "none"))

    def test_does_not_confuse_options_that_share_a_prefix(self):
        text = "tutorialStepOther:1\n"
        self.assertEqual("tutorialStepOther:1\ntutorialStep:none\n", with_option(text, "tutorialStep", "none"))


class WorldSetupTest(unittest.TestCase):
    def test_world_is_named_as_requested(self):
        self.assertEqual("creative tab test", WORLD_NAME)

    def test_game_rules_freeze_time_and_weather_after_forcing_day(self):
        commands = list(GAME_RULE_COMMANDS)
        self.assertIn("/difficulty peaceful", commands)
        self.assertIn("/time set day", commands)
        self.assertIn("/gamerule doDaylightCycle false", commands)
        self.assertIn("/weather clear", commands)
        self.assertIn("/gamerule doWeatherCycle false", commands)
        self.assertLess(commands.index("/time set day"), commands.index("/gamerule doDaylightCycle false"))
        self.assertLess(commands.index("/weather clear"), commands.index("/gamerule doWeatherCycle false"))
        for command in commands:
            self.assertTrue(command.startswith("/"))

    def test_world_exists_checks_the_saves_folder_for_a_level_file(self):
        with tempfile.TemporaryDirectory() as game_directory:
            self.assertFalse(world_exists(game_directory, WORLD_NAME))
            (Path(game_directory) / "saves" / WORLD_NAME).mkdir(parents=True)
            self.assertFalse(world_exists(game_directory, WORLD_NAME))
            (Path(game_directory) / "saves" / WORLD_NAME / "level.dat").write_bytes(b"x")
            self.assertTrue(world_exists(game_directory, WORLD_NAME))


class ButtonSelectionTest(unittest.TestCase):
    def test_only_clickable_buttons_are_returned_in_reading_order(self):
        screen = SimpleNamespace(elements=[
            _button(200, 100, 350, 120),
            _button(50, 100, 200, 120),
            _button(50, 20, 200, 40, clickable=False),
            _button(10, 10, 60, 30, class_name="net.minecraft.client.gui.widget.TextFieldWidget"),
            SimpleNamespace(className="x.Component", bounds=None, clickable=None),
        ])
        buttons = clickable_buttons(screen)
        self.assertEqual([(50, 100), (200, 100)], [(b.bounds.startX, b.bounds.startY) for b in buttons])


if __name__ == "__main__":
    unittest.main()
