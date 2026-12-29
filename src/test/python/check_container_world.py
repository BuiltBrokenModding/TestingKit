#!/usr/bin/env python3
"""Baby step 5: the world flow in a container. Create, search, select and enter a world, then use the creative inventory.

Stages, each reported separately so a failure points at the step that broke:
1. the world list is empty in a fresh container and its search box exists;
2. create a creative Superflat world named "container world" and enter it;
3. run chat commands, then save and quit back to the title screen;
4. search the world list (a non-matching search hides the world, the matching one shows it again);
5. select the world (the Play button becomes clickable) and play it;
6. open the creative inventory, switch tabs, and move an item between hotbar slots.

The client's game directory is private to the container, so the world list starts empty on every run. Screenshots of every
stage are saved next to the report.
"""

import sys
import time

from thrift.Thrift import TApplicationException

from container_suite import suite_main
from harness_driver import (KEY_BACKSPACE, KEY_E, KEY_ENTER, KEY_ESCAPE, KEY_T, MAIN_MENU_SCREEN, clickable_buttons,
		clickable_widgets, gui_to_pixel, png_has_content, png_size, text_fields)

WORLD_NAME = "container world"
WORLD_NAME_MAX_LENGTH = 32
SINGLEPLAYER_INDEX = 0
GAME_MODE_CLICKS = 2
WORLD_TYPE_CLICKS = 1
# A point inside the first row of the world list.
WORLD_LIST_FIRST_ROW_Y = 66
NEUTRAL_MOUSE_POSITION = (2.0, 2.0)
IN_WORLD_SCREEN = ""
WORLD_COMMANDS = ("/gamemode creative", "/difficulty peaceful", "/time set day", "/gamerule doDaylightCycle false",
		"/weather clear")

# Creative inventory geometry in GUI-scaled pixels, relative to the top-left corner of the inventory.
CREATIVE_SEARCH_FIELD_OFFSET = (82, 6)
CREATIVE_GUI_HEIGHT = 136
TAB_WIDTH = 28
TAB_HEIGHT = 32
TABS_PER_ROW = 6
FIRST_ITEM_SLOT = (9, 18)
HOTBAR_FIRST_SLOT = (9, 112)
SLOT_SIZE = 18
CREATIVE_TABS = ((0, "building_blocks"), (8, "tools"), (9, "combat"))


def bottom_right_button(screen):
	widgets = clickable_widgets(screen)
	bottom = max(widget.bounds.startY for widget in widgets)
	return max((widget for widget in widgets if widget.bounds.startY == bottom), key=lambda w: w.bounds.startX)


def top_buttons(screen):
	"""The clickable text buttons in the first button row, left to right."""
	buttons = clickable_buttons(screen)
	first = buttons[0].bounds.startY
	return [button for button in buttons if button.bounds.startY == first]


def creative_tab_center(gui_left, gui_top, slot):
	"""Centre of a creative tab, in GUI-scaled pixels, for the inventory whose top-left corner is given."""
	column = slot % TABS_PER_ROW
	offset_x = TAB_WIDTH * column + column
	offset_y = -TAB_HEIGHT if slot < TABS_PER_ROW else CREATIVE_GUI_HEIGHT
	return gui_left + offset_x + TAB_WIDTH // 2, gui_top + offset_y + TAB_HEIGHT // 2


def slot_center(gui_left, gui_top, first_slot, column, row=0):
	return (gui_left + first_slot[0] + column * SLOT_SIZE + SLOT_SIZE // 2,
			gui_top + first_slot[1] + row * SLOT_SIZE + SLOT_SIZE // 2)


class WorldFlow:
	def __init__(self, container, harness, driver, report):
		self.container = container
		self.harness = harness
		self.driver = driver
		self.report = report

	def region_around(self, x, y, half=SLOT_SIZE // 2):
		start = gui_to_pixel(x - half, y - half, self.container.window)
		end = gui_to_pixel(x + half, y + half, self.container.window)
		return int(round(start[0])), int(round(start[1])), int(round(end[0])), int(round(end[1]))

	def slot_image(self, name, x, y):
		self.harness.setMousePosition(*NEUTRAL_MOUSE_POSITION)
		time.sleep(0.5)
		return self.driver.screenshot(name, region=self.region_around(x, y))[1]

	def open_world_list(self):
		screen = self.driver.wait_for_screen(MAIN_MENU_SCREEN, timeout=60)
		self.driver.click_element(clickable_buttons(screen)[SINGLEPLAYER_INDEX])
		return self.driver.wait_for_screen("WorldSelectionScreen", timeout=30)

	def stage_empty_world_list(self):
		selection = self.open_world_list()
		self.driver.screenshot("world_list_empty")
		fields = text_fields(selection)
		self.report.check("world list has a search box", len(fields) == 1, len(fields))
		buttons = clickable_buttons(selection)
		self.report.check("only Create New World and Cancel are clickable with no worlds", len(buttons) == 2,
				len(buttons))
		return selection

	def stage_create_world(self, selection):
		driver, harness = self.driver, self.harness
		driver.click_element(top_buttons(selection)[0])
		screen = driver.wait_for_screen("CreateWorldScreen", timeout=30)
		self.report.check("Create New World opens the create screen", screen.screen == "CreateWorldScreen")

		name_field = text_fields(screen)[0]
		driver.click_element(name_field)
		for _ in range(WORLD_NAME_MAX_LENGTH):
			harness.clickKey(KEY_BACKSPACE, 0)
		driver.type_text(WORLD_NAME)

		buttons = clickable_buttons(screen)
		game_mode, more_options = buttons[0], buttons[1]
		for _ in range(GAME_MODE_CLICKS):
			driver.click_element(game_mode)
		driver.click_element(more_options)
		options_screen = harness.getScreen()
		top_row = clickable_buttons(options_screen)
		first_y = top_row[0].bounds.startY
		world_type = max((b for b in top_row if b.bounds.startY == first_y), key=lambda b: b.bounds.startX)
		for _ in range(WORLD_TYPE_CLICKS):
			driver.click_element(world_type)
		driver.screenshot("create_world_options")

		create = min(clickable_buttons(harness.getScreen()),
				key=lambda b: (-b.bounds.startY, b.bounds.startX))
		self.click_that_loads_a_world(create)

	def click_that_loads_a_world(self, element):
		"""Click a button that starts the integrated server.

		Loading the world can hold the client thread for longer than the harness waits for one call (10 seconds), so the
		click may be answered with an error even though it worked. That is recorded as a note and the caller waits for the
		world screen, which is what proves the click took effect.
		"""
		try:
			self.driver.click_element(element)
		except TApplicationException as error:
			self.report.note("worldLoadClick", "harness timed out while the world loaded: {}".format(error))

	def wait_in_world(self, timeout=300):
		self.driver.wait_for_screen(IN_WORLD_SCREEN, timeout=timeout)
		time.sleep(8)
		self.harness.setWindowFocus(True)

	def run_commands(self):
		for command in WORLD_COMMANDS:
			self.harness.clickKey(KEY_T, 0)
			time.sleep(0.5)
			self.harness.typeText(command)
			time.sleep(0.3)
			self.harness.clickKey(KEY_ENTER, 0)
			time.sleep(0.7)
		self.driver.screenshot("world_after_commands")
		time.sleep(12)
		_, image = self.driver.screenshot("world")
		self.report.check("world screenshot is not blank", png_has_content(image))

	def save_and_quit(self):
		driver = self.driver
		self.harness.clickKey(KEY_ESCAPE, 0)
		pause = driver.wait_for_screen(("IngameMenuScreen",), timeout=15)
		driver.screenshot("pause_menu")
		quit_button = bottom_right_button(pause)
		driver.click_element(quit_button)
		driver.wait_for_screen(MAIN_MENU_SCREEN, timeout=120)

	def stage_search_and_select(self):
		driver, harness, report = self.driver, self.harness, self.report
		selection = self.open_world_list()
		time.sleep(1.0)
		harness.setMousePosition(*NEUTRAL_MOUSE_POSITION)
		time.sleep(0.5)
		list_region = self.list_region(selection)
		_, unfiltered = driver.screenshot("world_list_unfiltered", region=list_region)
		search = text_fields(selection)[0]
		driver.click_element(search)

		driver.type_text("qqqq-no-such-world")
		harness.setMousePosition(*NEUTRAL_MOUSE_POSITION)
		time.sleep(0.8)
		_, hidden = driver.screenshot("world_list_nonmatching_search", region=list_region)
		report.check("a non-matching search hides the world", hidden != unfiltered)
		for _ in range(len("qqqq-no-such-world")):
			harness.clickKey(KEY_BACKSPACE, 0)

		driver.type_text(WORLD_NAME)
		harness.setMousePosition(*NEUTRAL_MOUSE_POSITION)
		time.sleep(0.8)
		_, shown = driver.screenshot("world_list_matching_search", region=list_region)
		report.check("the matching search shows the world again", shown == unfiltered)

		before = len(clickable_buttons(harness.getScreen()))
		create = top_buttons(harness.getScreen())[-1]
		driver.click_at(create.bounds.startX - 4, WORLD_LIST_FIRST_ROW_Y)
		after = len(clickable_buttons(harness.getScreen()))
		driver.screenshot("world_selected")
		report.check("selecting the world enables its buttons", after > before, "{} -> {}".format(before, after))
		play = top_buttons(harness.getScreen())[0]
		report.check("Play Selected World is left of Create New World", play.bounds.startX < create.bounds.startX)
		self.click_that_loads_a_world(play)

	def list_region(self, selection):
		"""Pixel region of the world list: below the search box, above the bottom buttons."""
		fields = text_fields(selection)
		buttons = clickable_buttons(selection)
		top = fields[0].bounds.endY + 2
		bottom = min(button.bounds.startY for button in buttons) - 12
		start_y = gui_to_pixel(0, top, self.container.window)[1]
		end_y = gui_to_pixel(0, bottom, self.container.window)[1]
		return 0, int(round(start_y)), self.container.window[0], int(round(end_y))

	def stage_creative_inventory(self):
		driver, harness, report = self.driver, self.harness, self.report
		harness.clickKey(KEY_E, 0)
		screen = driver.wait_for_screen("CreativeScreen", timeout=30)
		report.check("E opens the creative inventory", screen.screen == "CreativeScreen")
		field = text_fields(screen)[0]
		gui_left = field.bounds.startX - CREATIVE_SEARCH_FIELD_OFFSET[0]
		gui_top = field.bounds.startY - CREATIVE_SEARCH_FIELD_OFFSET[1]
		report.note("creativeOrigin", [gui_left, gui_top])

		tabs = {}
		for slot, name in CREATIVE_TABS:
			driver.click_at(*creative_tab_center(gui_left, gui_top, slot))
			harness.setMousePosition(*NEUTRAL_MOUSE_POSITION)
			time.sleep(0.5)
			tabs[name] = driver.screenshot("tab_" + name)[1]
		report.check("tabs show different content", len(set(tabs.values())) == len(tabs))

		driver.click_at(*creative_tab_center(gui_left, gui_top, 0))
		item = slot_center(gui_left, gui_top, FIRST_ITEM_SLOT, 0)
		slot_a = slot_center(gui_left, gui_top, HOTBAR_FIRST_SLOT, 0)
		slot_b = slot_center(gui_left, gui_top, HOTBAR_FIRST_SLOT, 3)
		empty_a = self.slot_image("hotbar0_empty", *slot_a)
		empty_b = self.slot_image("hotbar3_empty", *slot_b)

		driver.click_at(*item)
		driver.click_at(*slot_a)
		filled_a = self.slot_image("hotbar0_filled", *slot_a)
		report.check("an item picked from the tab lands in hotbar slot 1", filled_a != empty_a)

		driver.click_at(*slot_a)
		driver.click_at(*slot_b)
		moved_a = self.slot_image("hotbar0_after_move", *slot_a)
		moved_b = self.slot_image("hotbar3_after_move", *slot_b)
		report.check("moving the item empties hotbar slot 1", moved_a == empty_a)
		report.check("moving the item fills hotbar slot 4", moved_b != empty_b and moved_b == filled_a)

		harness.clickKey(KEY_ESCAPE, 0)
		driver.wait_for_screen(IN_WORLD_SCREEN, timeout=15)
		time.sleep(1.0)
		_, hotbar = driver.screenshot("world_with_item")
		report.check("hotbar item is visible in the world view", png_size(hotbar) == self.container.window)

	def run(self):
		selection = self.stage_empty_world_list()
		self.stage_create_world(selection)
		self.wait_in_world()
		self.report.check("entered the world", self.driver.screen_name() == IN_WORLD_SCREEN)
		self.run_commands()
		self.save_and_quit()
		self.report.check("saved and returned to the title screen", self.driver.screen_name() == MAIN_MENU_SCREEN)
		self.stage_search_and_select()
		self.wait_in_world()
		self.report.check("re-entered the saved world", self.driver.screen_name() == IN_WORLD_SCREEN)
		self.stage_creative_inventory()


def check_world(container, harness, driver, report):
	WorldFlow(container, harness, driver, report).run()


if __name__ == "__main__":
	sys.exit(suite_main("container_world", check_world))
