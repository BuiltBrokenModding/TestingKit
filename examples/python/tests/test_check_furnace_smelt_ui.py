import unittest
from types import SimpleNamespace

from check_furnace_smelt_ui import (CREATIVE_CLONE_BUTTON, CREATIVE_ITEMS, changed_slots,
		item_may_be_on_cursor, item_slots, slot_contents)


def _slot(index, key=None, count=1):
	stack = None if key is None else SimpleNamespace(item=SimpleNamespace(key=key), count=count)
	return SimpleNamespace(index=index, stack=stack)


class ContainerSlotSnapshotTest(unittest.TestCase):
	def test_creative_setup_searches_for_iron_ore_once(self):
		iron_ore_selections = [item for item in CREATIVE_ITEMS if item[1] == "minecraft:iron_ore"]

		self.assertEqual(1, len(iron_ore_selections))
		self.assertEqual(CREATIVE_CLONE_BUTTON, iron_ore_selections[0][-1])

	def test_maps_stack_data_by_global_index_and_keeps_empty_slots(self):
		snapshot = SimpleNamespace(slots=[_slot(0), _slot(30, "minecraft:coal", 64)])

		self.assertEqual({0: None, 30: ("minecraft:coal", 64)}, slot_contents(snapshot))

	def test_diff_identifies_source_depletion_and_expected_destination(self):
		before = SimpleNamespace(slots=[_slot(0), _slot(31, "minecraft:iron_ore", 64)])
		after = SimpleNamespace(slots=[_slot(0, "minecraft:iron_ore", 64), _slot(31)])

		self.assertEqual({0: ("minecraft:iron_ore", 64), 31: None}, changed_slots(before, after))

	def test_finds_item_after_a_quick_move_lands_outside_the_expected_slot(self):
		snapshot = SimpleNamespace(slots=[_slot(1), _slot(30), _slot(33, "minecraft:coal", 64)])

		self.assertEqual([(33, 64)], item_slots(snapshot, "minecraft:coal", range(3, 39)))

	def test_infers_item_may_be_on_cursor_when_it_disappears_from_all_menu_slots(self):
		before = SimpleNamespace(slots=[_slot(0), _slot(31, "minecraft:iron_ore")])
		after = SimpleNamespace(slots=[_slot(0), _slot(31)])

		self.assertTrue(item_may_be_on_cursor(before, after, 31, "minecraft:iron_ore"))

	def test_does_not_infer_cursor_when_quick_move_puts_item_in_another_slot(self):
		before = SimpleNamespace(slots=[_slot(0), _slot(31, "minecraft:coal")])
		after = SimpleNamespace(slots=[_slot(0), _slot(31), _slot(33, "minecraft:coal")])

		self.assertFalse(item_may_be_on_cursor(before, after, 31, "minecraft:coal"))


if __name__ == "__main__":
	unittest.main()