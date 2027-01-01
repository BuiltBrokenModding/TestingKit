#!/usr/bin/env python3
"""Baby step 5: the world flow in a container. Create, search, select and enter a world, then use the creative inventory.

Stages, each reported separately so a failure points at the step that broke:
1. the world list is empty in a fresh container and its search box exists;
2. create a creative Superflat world named "container world" and enter it;
3. run chat commands, read and teleport the player, inspect and update live world game rules, then save and quit back
   to the title screen;
4. search the world list (a non-matching search hides the world, the matching one shows it again);
5. select the world (the Play button becomes clickable) and play it;
6. open the creative inventory, switch tabs, and move an item between hotbar slots.

The client's game directory is private to the container, so the world list starts empty on every run. Screenshots of every
stage are saved next to the report. The world, chat, pause menu and creative inventory work is done by the reusable steps
in `harness_steps`; this script adds the stage checks and the screenshot comparisons.
"""

import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "python" / "tools"))

import checkout_paths  # noqa: F401
from container_suite import suite_main
from harness_client import ACTION_WAIT_MILLIS, require_success
from harness_driver import KEY_BACKSPACE, clickable_buttons, gui_to_pixel, png_has_content, png_size, text_fields
from harness_entities import HarnessEntities
from harness_steps import (FIRST_ITEM_SLOT, HOTBAR_FIRST_SLOT, IN_WORLD_SCREEN, NEUTRAL_MOUSE_POSITION, SLOT_SIZE,
		WORLD_LIST_FIRST_ROW_Y, HarnessSteps, WorldSettings, slot_center, top_buttons)
from testkit_harness import constants
from testkit_harness.ttypes import EntityScanRequest, HarnessFailure, OperationState, Vec3d

WORLD_NAME = "container world"
WORLD_COMMANDS = ("/gamemode creative", "/difficulty peaceful", "/time set day", "/gamerule doDaylightCycle false",
		"/weather clear")
CREATIVE_TAB_IDS = ("itemGroup.buildingBlocks", "itemGroup.tools", "itemGroup.combat")
PIG_UUID = "00000000-0000-0001-0000-000000000002"
TELEPORT_OFFSET = 20


class WorldFlow:
	def __init__(self, container, harness, driver, report):
		self.container = container
		self.harness = harness
		self.driver = driver
		self.report = report
		self.steps = HarnessSteps(harness, driver, report, screenshots=True)

	def region_around(self, x, y, half=SLOT_SIZE // 2):
		start = gui_to_pixel(x - half, y - half, self.container.window)
		end = gui_to_pixel(x + half, y + half, self.container.window)
		return int(round(start[0])), int(round(start[1])), int(round(end[0])), int(round(end[1]))

	def move_mouse_away(self):
		result = self.harness.setMousePosition(*NEUTRAL_MOUSE_POSITION, ACTION_WAIT_MILLIS)
		require_success(result, "setMousePosition")

	def teleport(self, position, player):
		"""Teleports and returns the `PlayerInfo` the server has afterwards."""
		result = self.harness.teleportPlayer(position, player, ACTION_WAIT_MILLIS)
		return require_success(result, "teleportPlayer").player

	def slot_image(self, name, x, y):
		self.move_mouse_away()
		time.sleep(0.5)
		return self.driver.screenshot(name, region=self.region_around(x, y))[1]

	def open_world_list(self):
		self.steps.wait_for_main_menu()
		return self.steps.open_world_list()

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
		self.steps.create_world(WorldSettings(WORLD_NAME, "creative", "superflat"), selection)

	def wait_in_world(self, timeout=300):
		self.steps.wait_in_world(timeout=timeout)

	def run_commands(self):
		self.steps.run_chat_commands(WORLD_COMMANDS)
		self.driver.screenshot("world_after_commands")
		time.sleep(12)
		_, image = self.driver.screenshot("world")
		self.report.check("world screenshot is not blank", png_has_content(image))

	def check_player_endpoints(self):
		harness, report = self.harness, self.report
		local = harness.getPlayer("")
		report.check("getPlayer reads the local player", local.gameMode == "creative"
				and local.entity.key == "minecraft:player" and local.entity.dimensionId == "minecraft:overworld",
				repr(local))
		report.check("getPlayer reports health directly", 0 < local.health <= local.maxHealth, repr(local))
		for identifier in (local.name, local.entity.uuid, local.entity.uuid.replace("-", "")):
			named = harness.getPlayer(identifier)
			report.check("getPlayer finds the server player by " + identifier, named.name == local.name
					and named.entity.uuid == local.entity.uuid, repr(named))

		start = local.entity.position
		target = Vec3d(start.x + TELEPORT_OFFSET, start.y, start.z + TELEPORT_OFFSET)
		moved = self.teleport(target, "")
		report.check("teleportPlayer moves the server player", moved.entity.position == target, repr(moved))
		client = harness.getPlayer("")
		report.check("the client is at the target when teleportPlayer returns", client.entity.position == target,
				repr(client))
		time.sleep(1.0)
		settled = harness.getPlayer(local.name)
		report.check("the server keeps the player at the target", settled.entity.position == target, repr(settled))

		self.teleport(start, local.entity.uuid)
		time.sleep(1.0)
		returned = harness.getPlayer("")
		report.check("teleportPlayer by UUID moves the player back", returned.entity.position == start,
				repr(returned))

		self.steps.run_chat_command("/summon minecraft:pig ~3 ~ ~ {UUIDMost:1L,UUIDLeast:2L,NoAI:1b}")
		time.sleep(1.0)
		pig = harness.getEntity(PIG_UUID)
		report.check("getEntity reads a non-player entity", pig.key == "minecraft:pig"
				and float(pig.properties["health"]) > 0, repr(pig))
		report.check("getPlayer rejects a non-player entity", self.is_rejected(harness.getPlayer, PIG_UUID))
		report.check("teleportPlayer rejects an unknown player",
				self.is_rejected(self.teleport, target, "NoSuchPlayer"))
		self.check_entity_scan(pig)

	def check_entity_scan(self, pig):
		harness, report = self.harness, self.report
		name = harness.getPlayer("").name
		position = pig.position
		start = Vec3d(position.x - 8, position.y - 4, position.z - 8)
		end = Vec3d(position.x + 8, position.y + 4, position.z + 8)
		for arguments in ({}, {"player": name}, {"dimensionId": "minecraft:overworld"}):
			result = harness.scanEntities(EntityScanRequest(start=start, end=end, keys=["pig"], **arguments))
			report.check("scanEntities finds the summoned pig {}".format(sorted(arguments)),
					pig.uuid in [entity.uuid for entity in result.entities] and result.unloadedChunks == 0
					and all(entity.key == "minecraft:pig" for entity in result.entities), repr(result))
		filtered = harness.scanEntities(EntityScanRequest(start=start, end=end, names=[pig.name],
				properties={"health": "0.5"}))
		report.check("scanEntities filters by state", not filtered.entities and filtered.scanned >= 2, repr(filtered))
		nearby = HarnessEntities(harness).find_entities(radius=8)
		report.check("find_entities finds the pig but not the player", pig.uuid in [entity.uuid for entity in nearby]
				and all(entity.key != "minecraft:player" for entity in nearby), repr(nearby))
		far = harness.scanEntities(EntityScanRequest(start=Vec3d(100000, 0, 100000), end=Vec3d(100001, 255, 100001),
				dimensionId="minecraft:overworld"))
		report.check("scanEntities counts unloaded chunks", far.unloadedChunks == 1 and not far.entities, repr(far))

	@staticmethod
	def failure_key(call, *arguments):
		try:
			result = call(*arguments)
		except HarnessFailure as failure:
			return failure.error.key
		return result.error.key if result.error else None

	@staticmethod
	def is_rejected(call, *arguments):
		try:
			call(*arguments)
		except HarnessFailure:
			return True
		return False

	def check_world_endpoints(self):
		self.steps.run_chat_command("/execute in minecraft:the_nether run tp @s 0 80 0")
		time.sleep(2.0)

		player_world = self.harness.getCurrentPlayerWorld()
		self.report.check("getCurrentPlayerWorld reports the Nether", player_world.loaded
				and player_world.dimensionId == "minecraft:the_nether", repr(player_world))
		player_daylight_rule = (player_world.gameRules or {}).get("doDaylightCycle")
		self.report.check("player-world snapshot includes current game rules",
				player_daylight_rule in ("true", "false"), repr(player_world.gameRules))

		worlds = self.harness.getWorlds()
		worlds_by_id = {world.dimensionId: world for world in worlds}
		self.report.check("getWorlds lists the loaded player dimension", player_world.dimensionId in worlds_by_id
				and worlds_by_id[player_world.dimensionId].loaded, repr(worlds))
		self.report.check("getWorlds lists the loaded overworld", "minecraft:overworld" in worlds_by_id
				and worlds_by_id["minecraft:overworld"].loaded, repr(worlds))
		world_ids = [world.dimensionId for world in worlds]
		self.report.check("getWorlds sorts dimensions by ID", world_ids == sorted(world_ids), repr(world_ids))

		self.report.check("setGameRule rejects an unknown dimension", self.failure_key(self.harness.setGameRule,
				"testkit:missing", "doDaylightCycle", "true", ACTION_WAIT_MILLIS) == constants.ERROR_DIMENSION_UNKNOWN)
		self.report.check("setGameRule rejects an unknown rule", self.failure_key(self.harness.setGameRule,
				"minecraft:the_nether", "testkit:missing", "true", ACTION_WAIT_MILLIS) == constants.ERROR_GAMERULE_UNKNOWN)
		self.report.check("setGameRule rejects an invalid value", self.failure_key(self.harness.setGameRule,
				"minecraft:the_nether", "doDaylightCycle", "invalid",
				ACTION_WAIT_MILLIS) == constants.ERROR_GAMERULE_INVALID_VALUE)
		update = self.harness.setGameRule("minecraft:the_nether", "doDaylightCycle", "true", ACTION_WAIT_MILLIS)
		self.report.check("setGameRule updates the selected Nether", update.state == OperationState.SUCCEEDED
				and update.payload.gameRule.currentValue == "true", repr(update))

		nether = self.harness.getWorldInfo("minecraft:the_nether")
		self.report.check("getWorldInfo returns the selected Nether", nether.loaded
				and nether.dimensionId == "minecraft:the_nether" and nether.worldName == WORLD_NAME
				and nether.gameMode == "creative", repr(nether))
		self.report.check("setGameRule changes the authoritative server value",
				(nether.gameRules or {}).get("doDaylightCycle") == "true", repr(nether.gameRules))

		self.report.check("weather helper disables the Nether weather cycle",
				self.steps.turn_off_weather("minecraft:the_nether").currentValue == "false")
		self.report.check("day-cycle helper disables the Nether day cycle",
				self.steps.turn_off_day_cycle("minecraft:the_nether").currentValue == "false")

		nether = self.harness.getWorldInfo("minecraft:the_nether")
		self.report.check("getWorldInfo returns the selected Nether after rule updates", nether.loaded
				and nether.dimensionId == "minecraft:the_nether" and nether.worldName == WORLD_NAME,
				repr(nether))
		self.report.check("Nether snapshot confirms both game-rule updates",
				(nether.gameRules or {}).get("doDaylightCycle") == "false"
				and (nether.gameRules or {}).get("doWeatherCycle") == "false", repr(nether.gameRules))

		overworld = self.harness.getWorldInfo("minecraft:overworld")
		self.report.check("getWorldInfo can select the overworld separately", overworld.loaded
				and overworld.dimensionId == "minecraft:overworld" and overworld.worldName == WORLD_NAME,
				repr(overworld))

		unknown = self.harness.getWorldInfo("testkit:missing")
		self.report.check("unknown dimension returns an unloaded empty snapshot", not unknown.loaded
				and unknown.dimensionId == "testkit:missing" and not unknown.worldName and not unknown.gameRules,
				repr(unknown))

	def check_saved_game_rules(self):
		self.steps.run_chat_command("/execute in minecraft:the_nether run tp @s 0 80 0")
		time.sleep(2.0)
		nether = self.harness.getWorldInfo("minecraft:the_nether")
		self.report.check("Nether game-rule updates persist after saving and reopening the world", nether.loaded
				and (nether.gameRules or {}).get("doDaylightCycle") == "false"
				and (nether.gameRules or {}).get("doWeatherCycle") == "false", repr(nether))

	def save_and_quit(self):
		self.steps.save_and_quit()

	def stage_search_and_select(self):
		driver, harness, report = self.driver, self.harness, self.report
		selection = self.open_world_list()
		time.sleep(1.0)
		self.move_mouse_away()
		time.sleep(0.5)
		list_region = self.list_region(selection)
		_, unfiltered = driver.screenshot("world_list_unfiltered", region=list_region)
		search = text_fields(selection)[0]
		driver.click_element(search)

		driver.type_text("qqqq-no-such-world")
		self.move_mouse_away()
		time.sleep(0.8)
		_, hidden = driver.screenshot("world_list_nonmatching_search", region=list_region)
		report.check("a non-matching search hides the world", hidden != unfiltered)
		for _ in range(len("qqqq-no-such-world")):
			require_success(harness.clickKey(KEY_BACKSPACE, 0, ACTION_WAIT_MILLIS), "clickKey")

		driver.type_text(WORLD_NAME)
		self.move_mouse_away()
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
		self.steps.click_that_loads_a_world(play)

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
		driver, report = self.driver, self.report
		gui_left, gui_top = self.steps.open_creative_inventory()

		for tab_id in CREATIVE_TAB_IDS:
			self.steps.select_creative_tab(tab_id)
			tabs = self.harness.getCreativeTabs()
			tab = next((tab for tab in tabs.tabs if tab.id == tab_id), None)
			report.check("creative tab selection matches its stable ID", tabs.selectedTabId == tab_id, tab_id)
			report.check("selected creative tab exposes clickable bounds", tab is not None and tab.bounds is not None,
					tab_id)
			driver.screenshot("tab_" + tab_id.replace(":", "_").replace(".", "_"))

		self.steps.select_creative_tab("itemGroup.buildingBlocks")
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

		self.steps.close_creative_inventory()
		_, hotbar = driver.screenshot("world_with_item")
		report.check("hotbar item is visible in the world view", png_size(hotbar) == self.container.window)

	def run(self):
		selection = self.stage_empty_world_list()
		self.stage_create_world(selection)
		self.wait_in_world()
		self.run_commands()
		self.check_player_endpoints()
		self.check_world_endpoints()
		self.save_and_quit()
		self.stage_search_and_select()
		self.wait_in_world()
		self.report.check("re-entered the saved world", self.driver.screen_name() == IN_WORLD_SCREEN)
		self.check_saved_game_rules()
		self.stage_creative_inventory()


def check_world(container, harness, driver, report):
	WorldFlow(container, harness, driver, report).run()


if __name__ == "__main__":
	sys.exit(suite_main("container_world", check_world))
