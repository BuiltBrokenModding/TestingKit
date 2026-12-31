#!/usr/bin/env python3
"""Place a furnace through block interaction, load it from its GUI, and observe three iron smelts.

World creation and item selection use the game's screens. Furnace placement uses the right-click block helper; no chat
commands are used. One creative iron-ore stack supplies all three smelts. The slot endpoint records where each
shift-click put its item, and regular clicks recover if quick-move does not reach the expected furnace slot.
"""

import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "python" / "tools"))

import checkout_paths  # noqa: F401
from container_suite import suite_main
from harness_blocks import HarnessBlocks
from harness_client import ACTION_WAIT_MILLIS, require_success
from harness_driver import KEY_BACKSPACE, gui_to_pixel, text_fields
from harness_sections import highlight_slots, section
from harness_steps import (FIRST_ITEM_SLOT, HOTBAR_FIRST_SLOT, IN_WORLD_SCREEN, NEUTRAL_MOUSE_POSITION,
		SLOT_SIZE, HarnessSteps, WorldSettings, slot_center)
from testkit_harness.ttypes import BlockPosition, KeyAction, Vec3d


WORLD_NAME = "furnace smelt ui"
FURNACE_POSITION = BlockPosition(2, 4, 0)
FURNACE_SLOT = 0
FUEL_SLOT = 1
OUTPUT_SLOT = 2
PLAYER_HOTBAR_START = 30
SEARCH_TAB_SLOT = 5
RIGHT_BUTTON = 1
KEY_LEFT_SHIFT = 340
KEY_1 = 49
CREATIVE_CLONE_BUTTON = 2
IRON_ORE_SMELT_COUNT = 3
CREATIVE_ITEMS = (
		("furnace", "minecraft:furnace", 0, 0, 0),
		("iron ore", "minecraft:iron_ore", 1, 0, CREATIVE_CLONE_BUTTON),
		("coal", "minecraft:coal", 4, 2, 0),
)
SMELT_TIMEOUT_SECONDS = 120
SMELT_POLL_SECONDS = 5


def slot_contents(snapshot):
	"""Map global menu slot indexes to `(registry key, count)` or `None` for an empty slot."""
	return {slot.index: None if slot.stack is None else (slot.stack.item.key, slot.stack.count) for slot in snapshot.slots}


def changed_slots(before, after):
	"""Contents that changed between two slot snapshots, including slots emptied by a transfer."""
	old, new = slot_contents(before), slot_contents(after)
	return {index: new.get(index) for index in sorted(set(old) | set(new)) if old.get(index) != new.get(index)}


def item_slots(snapshot, item_key, indexes=None):
	"""The `(index, count)` locations of `item_key` in a snapshot, optionally restricted to menu indexes."""
	contents = slot_contents(snapshot)
	selected = None if indexes is None else set(indexes)
	return [(index, stack[1]) for index, stack in sorted(contents.items())
			if (selected is None or index in selected) and stack is not None and stack[0] == item_key]


def item_may_be_on_cursor(before, after, source_index, item_key):
	"""Guess that a click picked up an item when its source vanished and its total count fell out of all menu slots."""
	old, new = slot_contents(before), slot_contents(after)
	source_before, source_after = old.get(source_index), new.get(source_index)
	before_count = sum(stack[1] for stack in old.values() if stack is not None and stack[0] == item_key)
	after_count = sum(stack[1] for stack in new.values() if stack is not None and stack[0] == item_key)
	return (source_before is not None and source_before[0] == item_key and source_after is None
			and after_count < before_count)


class FurnaceSmeltFlow:
	"""Runs one UI-driven furnace smelt check on an already connected client."""

	def __init__(self, container, harness, driver, report):
		self.container = container
		self.harness = harness
		self.driver = driver
		self.report = report
		self.steps = HarnessSteps(harness, driver, report, screenshots=True)
		self.blocks = HarnessBlocks(harness)

	def enter_world(self):
		outcome = self.steps.enter_world(WorldSettings(WORLD_NAME))
		self.report.note("worldSetup", outcome)
		result = self.harness.teleportPlayer(Vec3d(0.5, 4.0, 0.5), "", ACTION_WAIT_MILLIS)
		player = require_success(result, "teleportPlayer").player
		self.report.check("teleportPlayer positions the creative player at the test site",
				player.entity.position == Vec3d(0.5, 4.0, 0.5), repr(player.entity.position))

	def slot_region(self, center):
		x, y = center
		start = gui_to_pixel(x - SLOT_SIZE // 2, y - SLOT_SIZE // 2, self.container.window)
		end = gui_to_pixel(x + SLOT_SIZE // 2, y + SLOT_SIZE // 2, self.container.window)
		return int(round(start[0])), int(round(start[1])), int(round(end[0])), int(round(end[1]))

	def slot_image(self, name, center):
		result = self.harness.setMousePosition(*NEUTRAL_MOUSE_POSITION, ACTION_WAIT_MILLIS)
		require_success(result, "setMousePosition")
		time.sleep(0.3)
		return self.driver.screenshot(name, region=self.slot_region(center))[1]

	def put_creative_items_in_hotbar(self):
		origin = self.steps.open_creative_inventory()
		self.steps.select_creative_tab(origin, SEARCH_TAB_SLOT)
		fields = text_fields(self.harness.getScreen())
		self.report.check("creative inventory exposes one item search field", len(fields) == 1, len(fields))
		if not fields:
			raise RuntimeError("The creative inventory has no item search field")
		search_field = fields[0]
		previous_query = ""

		for query, expected_key, hotbar_column, result_column, result_button in CREATIVE_ITEMS:
			self.driver.click_element(search_field)
			for _ in range(len(previous_query)):
				self.click_key(KEY_BACKSPACE)
			self.driver.type_text(query)
			time.sleep(0.5)
			self.driver.screenshot("creative_search_" + query.replace(" ", "_"))

			hotbar_center = slot_center(origin[0], origin[1], HOTBAR_FIRST_SLOT, hotbar_column)
			result_center = slot_center(origin[0], origin[1], FIRST_ITEM_SLOT, result_column)
			before = self.slot_image("hotbar_{}_before".format(hotbar_column + 1), hotbar_center)
			self.driver.click_at(*result_center, button=result_button)
			self.driver.click_at(*hotbar_center)
			after = self.slot_image("hotbar_{}_after".format(hotbar_column + 1), hotbar_center)
			self.report.check("creative search loads {} into hotbar slot {}".format(expected_key, hotbar_column + 1),
					after != before)
			previous_query = query

		self.steps.close_creative_inventory()
		self.report.check("creative item selection returns to the world", self.driver.screen_name() == IN_WORLD_SCREEN,
				self.driver.screen_name())

	def click_key(self, key):
		require_success(self.harness.clickKey(key, 0, ACTION_WAIT_MILLIS), "clickKey")

	def shift(self, action):
		result = self.harness.sendKeyEvent(KEY_LEFT_SHIFT, action, 0, ACTION_WAIT_MILLIS)
		require_success(result, "sendKeyEvent")

	def place_and_open_furnace(self):
		self.click_key(KEY_1)
		time.sleep(0.5)
		placed = self.blocks.place_block(FURNACE_POSITION)
		self.report.check("right-click block placement places a furnace", placed.key == "minecraft:furnace", repr(placed))
		found = self.blocks.find_block(("minecraft:furnace",), radius=8)
		self.report.check("block scan finds the placed furnace", found is not None,
				None if found is None else repr(found.position))
		if found is None:
			raise RuntimeError("The block scan did not find the placed furnace")

		hit = self.blocks.look_at(found.position)
		self.report.check("aim helper targets the discovered furnace", hit.block.position == found.position, repr(hit))
		require_success(self.harness.clickMouseButton(RIGHT_BUTTON, None, ACTION_WAIT_MILLIS), "clickMouseButton")
		screen = self.driver.wait_for_screen("FurnaceScreen", timeout=15)
		self.report.check("right-click opens the furnace screen", screen.screen == "FurnaceScreen", screen.screen)
		snapshot = self.harness.getContainerSlots()
		indices = [slot.index for slot in snapshot.slots]
		self.report.check("container slots reports the furnace menu", snapshot.screen == "FurnaceScreen", snapshot.screen)
		self.report.check("furnace menu exposes its three machine and 36 player slots",
				indices == list(range(39)), indices)
		return snapshot

	def slot_by_index(self, snapshot, index):
		return next((slot for slot in snapshot.slots if slot.index == index), None)

	def click_slot(self, snapshot, index):
		slot = self.slot_by_index(snapshot, index)
		if slot is None or slot.bounds is None:
			raise RuntimeError("The container snapshot has no bounds for slot {}".format(index))
		bounds = slot.bounds
		center = ((bounds.startX + bounds.endX) / 2.0, (bounds.startY + bounds.endY) / 2.0)
		return self.driver.click_at(*center)

	def move_item(self, snapshot, source_index, target_index, item_key, name):
		before = slot_contents(snapshot)
		source = before.get(source_index)
		target_before = before.get(target_index)
		self.report.check("hotbar slot {} contains {}".format(source_index, item_key),
				source is not None and source[0] == item_key, source)
		target_accepts = target_before is None or target_before[0] == item_key
		self.report.check("furnace slot {} is empty or already holds {}".format(target_index, item_key),
				target_accepts, target_before)
		if source is None or source[0] != item_key:
			raise RuntimeError("Hotbar menu slot {} does not contain {}".format(source_index, item_key))
		if not target_accepts:
			raise RuntimeError("Furnace menu slot {} cannot accept {}".format(target_index, item_key))

		with highlight_slots(self.harness, (source_index,), "Source"), \
				highlight_slots(self.harness, (target_index,), "Target"):
			return self._transfer_item(snapshot, source_index, target_index, item_key, name, target_before)

	def _transfer_item(self, snapshot, source_index, target_index, item_key, name, target_before):
		self.shift(KeyAction.PRESS)
		try:
			self.click_slot(snapshot, source_index)
		finally:
			self.shift(KeyAction.RELEASE)
		after = self.harness.getContainerSlots()
		after_contents = slot_contents(after)
		landed = after_contents.get(target_index)
		target_count_before = target_before[1] if target_before is not None else 0
		target_received = (landed is not None and landed[0] == item_key and landed[1] > target_count_before)
		player_locations = item_slots(after, item_key, range(3, 39))
		fuel_burning = target_index == FUEL_SLOT and self.blocks.block(FURNACE_POSITION).properties.get("lit") == "true"
		cursor_likely = not fuel_burning and item_may_be_on_cursor(snapshot, after, source_index, item_key)
		observed = target_received or bool(player_locations) or cursor_likely or fuel_burning
		changes = changed_slots(snapshot, after)
		self.report.check("{} shift-click result is diagnosable from the slot snapshot".format(name), observed,
				"changes {}; player locations {}; possibly on cursor {}; furnace lit {}".format(
						changes, player_locations, cursor_likely, fuel_burning))
		self.report.note("shiftClick_" + name.replace(" ", "_"), {
				"source": source_index,
				"target": target_index,
				"item": item_key,
				"changedSlots": {str(index): contents for index, contents in changes.items()},
				"targetReceivedItem": target_received,
				"targetCountBefore": target_count_before,
				"targetCountAfter": None if landed is None else landed[1],
				"possiblyOnCursor": cursor_likely,
				"fuelBurning": fuel_burning,
				"playerLocations": player_locations,
		})
		if not observed:
			raise RuntimeError("The slot snapshot cannot locate {} after shift-click".format(item_key))
		if target_received or fuel_burning:
			return after

		if not cursor_likely:
			fallback_source = next((index for index, _ in player_locations if index == source_index), None)
			if fallback_source is None:
				fallback_source = player_locations[0][0]
			self.click_slot(after, fallback_source)
		self.click_slot(after, target_index)
		settled = self.harness.getContainerSlots()
		settled_contents = slot_contents(settled)
		transferred = settled_contents.get(target_index)
		transferred_to_slot = (transferred is not None and transferred[0] == item_key
				and transferred[1] > target_count_before)
		fuel_burning = target_index == FUEL_SLOT and self.blocks.block(FURNACE_POSITION).properties.get("lit") == "true"
		recovered = transferred_to_slot or fuel_burning
		self.report.check("click recovery loads {} or the furnace begins burning".format(name), recovered,
				{"slot": settled_contents.get(target_index), "lit": fuel_burning})
		if not recovered:
			raise RuntimeError("Click recovery did not move {} into slot {}".format(item_key, target_index))
		return settled

	def load_furnace(self, snapshot):
		self.report.check("input, fuel and output slots are empty before loading",
				all(slot_contents(snapshot).get(index) is None for index in (FURNACE_SLOT, FUEL_SLOT, OUTPUT_SLOT)))
		iron_source = PLAYER_HOTBAR_START + 1
		iron_stack = slot_contents(snapshot).get(iron_source)
		iron_stack_is_sufficient = (iron_stack is not None and iron_stack[0] == "minecraft:iron_ore"
				and iron_stack[1] >= IRON_ORE_SMELT_COUNT)
		self.report.check("creative iron ore stack can supply three smelts", iron_stack_is_sufficient, iron_stack)
		if not iron_stack_is_sufficient:
			raise RuntimeError("Hotbar iron ore stack must contain at least {} items".format(IRON_ORE_SMELT_COUNT))
		snapshot = self.move_item(snapshot, iron_source, FURNACE_SLOT, "minecraft:iron_ore", "iron ore")
		snapshot = self.move_item(snapshot, PLAYER_HOTBAR_START + 4, FUEL_SLOT, "minecraft:coal", "coal")
		loaded = slot_contents(snapshot)
		self.report.check("furnace input contains iron ore", loaded.get(FURNACE_SLOT) is not None
				and loaded[FURNACE_SLOT][0] == "minecraft:iron_ore"
				and loaded[FURNACE_SLOT][1] >= IRON_ORE_SMELT_COUNT, loaded.get(FURNACE_SLOT))
		fuel_present = loaded.get(FUEL_SLOT) is not None and loaded[FUEL_SLOT][0] == "minecraft:coal"
		fuel_burning = self.blocks.block(FURNACE_POSITION).properties.get("lit") == "true"
		self.report.check("coal is in the fuel slot or has started the furnace", fuel_present or fuel_burning,
				{"fuelSlot": loaded.get(FUEL_SLOT), "lit": fuel_burning})

	def wait_for_three_ingots(self):
		with highlight_slots(self.harness, (OUTPUT_SLOT,), "Output"):
			self._wait_for_three_ingots()

	def _wait_for_three_ingots(self):
		deadline = time.monotonic() + SMELT_TIMEOUT_SECONDS
		last_count = 0
		while True:
			snapshot = self.harness.getContainerSlots()
			output = slot_contents(snapshot).get(OUTPUT_SLOT)
			count = output[1] if output is not None and output[0] == "minecraft:iron_ingot" else 0
			if count > last_count:
				self.report.check("iron ingot output advanced", True, "{} ingot(s)".format(count))
				self.driver.screenshot("furnace_output_{}".format(count))
				last_count = count
			if count >= IRON_ORE_SMELT_COUNT:
				self.report.check("at least {} iron ore smelted into ingots".format(IRON_ORE_SMELT_COUNT), True, count)
				self.report.note("finalFurnaceSlots", slot_contents(snapshot))
				return
			remaining = deadline - time.monotonic()
			if remaining <= 0:
				self.report.check("at least {} iron ore smelted into ingots".format(IRON_ORE_SMELT_COUNT), False,
						"output was {} after {} seconds".format(output, SMELT_TIMEOUT_SECONDS))
				self.report.note("finalFurnaceSlots", slot_contents(snapshot))
				return
			time.sleep(min(SMELT_POLL_SECONDS, remaining))

	def run(self):
		with section(self.harness, "World setup"):
			self.enter_world()
		with section(self.harness, "Gathering items"):
			self.put_creative_items_in_hotbar()
		with section(self.harness, "Placing and opening the furnace"):
			snapshot = self.place_and_open_furnace()
		with section(self.harness, "Inserting items"):
			self.load_furnace(snapshot)
		with section(self.harness, "Watching slots"):
			self.wait_for_three_ingots()


def check_furnace_smelt(container, harness, driver, report):
	FurnaceSmeltFlow(container, harness, driver, report).run()


if __name__ == "__main__":
	sys.exit(suite_main("furnace_smelt_ui", check_furnace_smelt))