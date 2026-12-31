import unittest
from contextlib import contextmanager
from types import SimpleNamespace

from fake_game import succeeded
from harness_blocks import KEY_LEFT_SHIFT, BlockError, HarnessBlocks
from testkit_harness.ttypes import (BlockFace, BlockInfo, BlockPosition, HarnessError, HarnessFailure, HitType, KeyAction,
		MouseButtonAction, OperationResult, OperationState, PlayerAim, Vec3d)

AIR = "minecraft:air"
STONE = "minecraft:stone"
# face of a block, by the direction it looks in
FACES = {(0, 1, 0): BlockFace.UP, (0, -1, 0): BlockFace.DOWN, (1, 0, 0): BlockFace.EAST, (-1, 0, 0): BlockFace.WEST,
		(0, 0, 1): BlockFace.SOUTH, (0, 0, -1): BlockFace.NORTH}


class FakeBlockGame:
	"""Blocks in a dictionary. The crosshair is on whatever was aimed at, unless `blocker` is in the way."""

	def __init__(self, blocks):
		self.blocks = dict(blocks)
		self.blocker = None
		self.aimed = None
		# How far the surface of every block is set in from its cell, as with a chest
		self.inset = 0.0
		self.screen = ""
		self.held = STONE
		self.breaks = True
		self.sneaking = False
		self.button_down = False
		self.sneaked_clicks = []
		self.sneaked_aims = []
		self.focus = SimpleNamespace(focused=False, overridden=False)

	def getScreen(self):
		return SimpleNamespace(screen=self.screen)

	def getPlayerAim(self, player):
		return PlayerAim(yaw=0, pitch=0, eyePosition=Vec3d(0.5, 5.62, 0.5), reach=5.0)

	def getBlock(self, query):
		position = query.position
		key = self.blocks.get((position.x, position.y, position.z), AIR)
		air = key == AIR
		aim_point = None if air else Vec3d(position.x + 0.5, position.y + 0.5, position.z + 0.5)
		return BlockInfo(position=position, loaded=True, key=key, properties={}, tags=[], isAir=air, isReplaceable=air,
				aimPoint=aim_point)

	def scanBlocks(self, request):
		keys = set("minecraft:" + key for key in request.keys or ())
		matches = [self.getBlock(SimpleNamespace(position=BlockPosition(*position)))
				for position, key in sorted(self.blocks.items()) if not keys or key in keys]
		return SimpleNamespace(blocks=matches)

	def aimAt(self, request, wait_millis):
		self.sneaked_aims.append(self.sneaking)
		self.aimed = (request.target.x, request.target.y, request.target.z)
		return succeeded(wait_millis, aim=self.getPlayerAim(""))

	def raytrace(self, request):
		if self.blocker:
			return self._hit(self.blocker, BlockFace.UP)
		# A point just past a face is inside the neighbor; which face follows from where it is
		position = tuple(int(value // 1) for value in self.aimed)
		offsets = [round((value - cell - 0.5) * 2) for value, cell in zip(self.aimed, position)]
		depth = min(min(value - cell, cell + 1 - value) for value, cell in zip(self.aimed, position))
		# Aiming at the middle, or short of an inset surface, meets a side
		face = BlockFace.NORTH if depth < self.inset else FACES.get(tuple(offsets), BlockFace.NORTH)
		return self._hit(position, face)

	def _hit(self, position, face):
		return SimpleNamespace(type=HitType.BLOCK, face=face,
				block=self.getBlock(SimpleNamespace(position=BlockPosition(*position))))

	def getWindowFocus(self):
		return self.focus

	def setWindowFocus(self, focused, wait_millis):
		self.focus = SimpleNamespace(focused=focused, overridden=True)
		return succeeded(wait_millis)

	def clearWindowFocus(self, wait_millis):
		self.focus = SimpleNamespace(focused=False, overridden=False)
		return succeeded(wait_millis)

	def sendKeyEvent(self, key, action, modifiers, wait_millis):
		if key == KEY_LEFT_SHIFT:
			self.sneaking = action == KeyAction.PRESS
		return succeeded(wait_millis)

	def clickMouseButton(self, button, expected_position, wait_millis):
		self.sneaked_clicks.append(self.sneaking)
		if self.held:
			# The block goes on the far side of the face the aim point lies just behind
			position = tuple(int(value // 1) for value in self.aimed)
			offset = [round((value - cell - 0.5) * 2) for value, cell in zip(self.aimed, position)]
			self.blocks[tuple(cell + step for cell, step in zip(position, offset))] = self.held
		return succeeded(wait_millis)

	def sendMouseButtonEvent(self, button, action, expected_position, wait_millis):
		self.button_down = action == MouseButtonAction.PRESS
		if self.button_down and self.breaks:
			self.blocks.pop(tuple(int(value // 1) for value in self.aimed), None)
		return succeeded(wait_millis)


class FakeClock:
	def __init__(self):
		self.now = 0.0

	def time(self):
		return self.now

	def sleep(self, seconds):
		self.now += seconds


class SectionRecordingBlockGame(FakeBlockGame):
	def __init__(self, blocks):
		super().__init__(blocks)
		self.sections = []

	@contextmanager
	def section(self, title):
		self.sections.append(title)
		yield


class HarnessBlocksSectionTest(unittest.TestCase):
	def test_placing_and_breaking_name_their_sections(self):
		game = SectionRecordingBlockGame({(2, 3, 0): STONE})
		clock = FakeClock()
		blocks = HarnessBlocks(game, clock=clock.time, sleep=clock.sleep)

		blocks.place_block(BlockPosition(2, 4, 0))
		blocks.break_block(BlockPosition(2, 4, 0))

		self.assertEqual(["Place block", "Break block"], game.sections)


class HarnessBlocksTest(unittest.TestCase):
	def setUp(self):
		self.game = FakeBlockGame({(2, 3, 0): STONE, (4, 4, 0): STONE})
		clock = FakeClock()
		self.blocks = HarnessBlocks(self.game, clock=clock.time, sleep=clock.sleep)

	def assert_fails(self, reason, call, *arguments):
		with self.assertRaises(BlockError) as raised:
			call(*arguments)
		self.assertEqual(raised.exception.reason, reason)

	def test_find_blocks_sorts_by_distance(self):
		found = self.blocks.find_blocks(["stone"])

		self.assertEqual([block.position.x for block in found], [2, 4])

	def test_find_block_returns_none_without_a_match(self):
		self.assertIsNone(self.blocks.find_block(["chest"]))

	def test_look_at_reports_an_obstruction(self):
		self.game.blocker = (1, 4, 0)

		self.assert_fails("obstructed", self.blocks.look_at, BlockPosition(2, 3, 0))

	def test_look_at_reports_a_block_out_of_reach(self):
		self.game.blocks[(20, 4, 0)] = STONE
		self.game.blocker = (1, 4, 0)

		self.assert_fails("out_of_reach", self.blocks.look_at, BlockPosition(20, 4, 0))

	def test_place_block_sneaks_and_clicks_the_block_below(self):
		placed = self.blocks.place_block(BlockPosition(2, 4, 0))

		self.assertEqual((placed.key, self.game.sneaked_clicks, self.game.sneaking), (STONE, [True], False))

	def test_place_block_aims_while_already_sneaking(self):
		# Sneaking lowers the eyes, so an aim taken before it would move off its target
		self.blocks.place_block(BlockPosition(2, 4, 0))

		self.assertEqual(self.game.sneaked_aims, [True])

	def test_place_block_uses_a_side_neighbor_without_one_below(self):
		placed = self.blocks.place_block(BlockPosition(4, 4, 1))

		self.assertEqual(placed.key, STONE)

	def test_place_block_reaches_a_support_that_does_not_fill_its_cell(self):
		self.game.inset = 0.1

		placed = self.blocks.place_block(BlockPosition(2, 4, 0))

		self.assertEqual(placed.key, STONE)

	def test_place_block_needs_a_support(self):
		self.assert_fails("no_support", self.blocks.place_block, BlockPosition(2, 8, 2))

	def test_place_block_needs_a_replaceable_position(self):
		self.assert_fails("not_replaceable", self.blocks.place_block, BlockPosition(2, 3, 0))

	def test_place_block_times_out_with_an_empty_hand(self):
		self.game.held = None

		self.assert_fails("timed_out", self.blocks.place_block, BlockPosition(2, 4, 0))

	def test_break_block_removes_it_and_releases_the_button(self):
		after = self.blocks.break_block(BlockPosition(2, 3, 0))

		self.assertEqual((after.key, self.game.button_down), (AIR, False))

	def test_break_block_releases_the_button_after_a_time_out(self):
		self.game.breaks = False

		self.assert_fails("timed_out", self.blocks.break_block, BlockPosition(2, 3, 0))
		self.assertFalse(self.game.button_down)

	def test_break_block_needs_a_block(self):
		self.assert_fails("no_block", self.blocks.break_block, BlockPosition(9, 9, 9))

	def test_actions_need_the_world_view(self):
		self.game.screen = "IngameMenuScreen"

		self.assert_fails("screen_open", self.blocks.break_block, BlockPosition(2, 3, 0))

	def test_a_failed_action_is_raised(self):
		self.game.aimAt = lambda request, wait_millis: OperationResult(operationId="1", state=OperationState.FAILED,
				error=HarnessError(key="error.player.not_found", message="failed", details={}))

		with self.assertRaises(HarnessFailure):
			self.blocks.look_at(BlockPosition(2, 3, 0))

	def test_window_focus_is_restored(self):
		self.blocks.break_block(BlockPosition(2, 3, 0))

		self.assertFalse(self.game.focus.overridden)


if __name__ == "__main__":
	unittest.main()
