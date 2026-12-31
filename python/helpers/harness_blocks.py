"""Find, place and break blocks as the local player, without screenshots.

`HarnessBlocks` reads the world through the harness and then plays by the game's own rules: it turns the player, checks
with a raytrace what the crosshair will be on, and sends real mouse input. The player must be within reach of the block
(move them with `teleportPlayer` or `/tp`), no screen may be open, and placing uses whatever the player is holding.
A step that cannot be done raises `BlockError`, whose `reason` says why.
"""

import math
import time
from contextlib import contextmanager

if __package__:
	from ..client.harness_client import ACTION_WAIT_MILLIS, require_success
	from ..client.testkit_harness.ttypes import (AimAtRequest, BlockFace, BlockPosition, BlockQuery, BlockScanRequest,
		HitType, KeyAction, MouseButtonAction, RaytraceRequest, Vec3d)
	from .harness_sections import section
else:
	from harness_client import ACTION_WAIT_MILLIS, require_success
	from testkit_harness.ttypes import (AimAtRequest, BlockFace, BlockPosition, BlockQuery, BlockScanRequest, HitType,
		KeyAction, MouseButtonAction, RaytraceRequest, Vec3d)
	from harness_sections import section


KEY_LEFT_SHIFT = 340
LEFT_BUTTON = 0
RIGHT_BUTTON = 1
# A larger cube would pass the harness limit of 32768 positions
MAX_SEARCH_RADIUS = 15
MAX_SCAN_RESULTS = 32768
# Long enough for the game to run a few ticks, so that it has seen an input before the next one
INPUT_SECONDS = 0.25
POLL_SECONDS = 0.05
# How long a change must last, so that a server refusing it has had time to undo it
CONFIRM_SECONDS = 0.5
# How far past a face to aim, to be sure the line of sight meets that face
FACE_DEPTH = 0.001
# How far a support's face may be set in from its cell: full blocks, a chest's top (1/8) and a little more
FACE_INSETS = (0.0, 0.125, 0.25)

# Neighbors to place against, as (offset from the new block, face of the neighbor that looks back at it)
SUPPORTS = (
	((0, -1, 0), BlockFace.UP),
	((-1, 0, 0), BlockFace.EAST),
	((1, 0, 0), BlockFace.WEST),
	((0, 0, -1), BlockFace.SOUTH),
	((0, 0, 1), BlockFace.NORTH),
	((0, 1, 0), BlockFace.DOWN),
)


class BlockError(Exception):
	"""A block step could not be done.

	`reason` is one of `no_block`, `not_replaceable`, `no_support`, `out_of_reach`, `obstructed`, `screen_open`,
	`not_loaded` or `timed_out`.
	"""

	def __init__(self, reason, message):
		super().__init__("{}: {}".format(reason, message))
		self.reason = reason


class HarnessBlocks:
	def __init__(self, harness, timeout=10.0, clock=time.monotonic, sleep=time.sleep):
		self.harness = harness
		self.timeout = timeout
		self.clock = clock
		self.sleep = sleep

	def block(self, position):
		"""The `BlockInfo` at a `BlockPosition` in the client's world."""
		return self.harness.getBlock(BlockQuery(position=position))

	def find_blocks(self, keys, radius=8, properties=None):
		"""Blocks with one of the registry names `keys` in a cube around the player's eyes, nearest first."""
		if not 1 <= radius <= MAX_SEARCH_RADIUS:
			raise ValueError("radius must be 1 to {}".format(MAX_SEARCH_RADIUS))
		eye = self.harness.getPlayerAim("").eyePosition
		center = [math.floor(value) for value in (eye.x, eye.y, eye.z)]
		result = self.harness.scanBlocks(BlockScanRequest(
				start=BlockPosition(*[value - radius for value in center]),
				end=BlockPosition(*[value + radius for value in center]),
				keys=list(keys), properties=properties, maxResults=MAX_SCAN_RESULTS))
		return sorted(result.blocks, key=lambda block: self._distance(eye, _center(block.position)))

	def find_block(self, keys, radius=8, properties=None):
		"""The nearest block of `find_blocks`, or None."""
		found = self.find_blocks(keys, radius, properties)
		return found[0] if found else None

	def look_at(self, position):
		"""Turn to the block at `position` and confirm the crosshair is on it; returns the `RaytraceResult`."""
		block = self._loaded_block(position)
		if block.aimPoint is None:
			raise BlockError("no_block", "nothing to look at at {}".format(_text(position)))
		return self._aim(block.aimPoint, position)

	def place_block(self, position):
		"""Place the held block at `position` against a neighbor, and wait until it is there.

		Sneaks while clicking, so a chest or other block that reacts to clicks can be the support. Returns the new
		`BlockInfo`.
		"""
		with section(self.harness, "Place block"):
			return self._place_block(position)

	def _place_block(self, position):
		self._require_world_view()
		before = self._loaded_block(position)
		if not before.isReplaceable:
			raise BlockError("not_replaceable", "{} already holds {}".format(_text(position), before.key))
		with self._focused():
			self._shift(KeyAction.PRESS)
			try:
				# Sneaking lowers the eyes, so it has to take effect before aiming
				self.sleep(INPUT_SECONDS)
				self._aim_at_support(position)
				require_success(self.harness.clickMouseButton(RIGHT_BUTTON, None, ACTION_WAIT_MILLIS), "clickMouseButton")
				self.sleep(INPUT_SECONDS)
			finally:
				self._shift(KeyAction.RELEASE)
			return self._wait_for_change(position, lambda block: block.key != before.key, self.timeout)

	def break_block(self, position, timeout=30.0):
		"""Hold the attack button on the block at `position` until it is gone; returns the `BlockInfo` left behind.

		Survival mode takes as long as the held tool needs, up to `timeout` seconds.
		"""
		with section(self.harness, "Break block"):
			return self._break_block(position, timeout)

	def _break_block(self, position, timeout):
		self._require_world_view()
		before = self._loaded_block(position)
		if before.isAir:
			raise BlockError("no_block", "there is only air at {}".format(_text(position)))
		with self._focused():
			self.look_at(position)

			def gone(block):
				return block.key != before.key

			self._attack_button(MouseButtonAction.PRESS)
			try:
				self._poll(position, gone, timeout)
			finally:
				self._attack_button(MouseButtonAction.RELEASE)
			return self._wait_for_change(position, gone, self.timeout)

	def _shift(self, action):
		require_success(self.harness.sendKeyEvent(KEY_LEFT_SHIFT, action, 0, ACTION_WAIT_MILLIS), "sendKeyEvent")

	def _attack_button(self, action):
		result = self.harness.sendMouseButtonEvent(LEFT_BUTTON, action, None, ACTION_WAIT_MILLIS)
		require_success(result, "sendMouseButtonEvent")

	def _aim_at_support(self, position):
		"""Put the crosshair on a face of a neighbor that looks into `position`."""
		failure = BlockError("no_support", "no solid block next to {}".format(_text(position)))
		for offset, face in SUPPORTS:
			neighbor = BlockPosition(position.x + offset[0], position.y + offset[1], position.z + offset[2])
			support = self.block(neighbor)
			if not support.loaded or support.isReplaceable or support.aimPoint is None:
				continue
			center = _center(position)
			points = [Vec3d(*[value + step * (0.5 + inset + FACE_DEPTH)
					for value, step in zip((center.x, center.y, center.z), offset)]) for inset in FACE_INSETS]
			# A slab or thinner block is set in further, but its face can be met on the way to its middle
			for point in points + [support.aimPoint]:
				try:
					self._aim(point, neighbor, face)
					return
				except BlockError as error:
					failure = error
		raise failure

	def _aim(self, point, position, face=None):
		require_success(self.harness.aimAt(AimAtRequest(target=point), ACTION_WAIT_MILLIS), "aimAt")
		hit = self.harness.raytrace(RaytraceRequest())
		if (hit.type == HitType.BLOCK and hit.block.position == position
				and (face is None or hit.face == face)):
			return hit
		aim = self.harness.getPlayerAim("")
		if self._distance(aim.eyePosition, point) > aim.reach:
			raise BlockError("out_of_reach", "{} is further than {} blocks".format(_text(position), aim.reach))
		raise BlockError("obstructed", "something is in the way of {}".format(_text(position)))

	def _loaded_block(self, position):
		block = self.block(position)
		if not block.loaded:
			raise BlockError("not_loaded", "the chunk at {} is not loaded".format(_text(position)))
		return block

	def _require_world_view(self):
		screen = self.harness.getScreen().screen
		if screen:
			raise BlockError("screen_open", "close {} first".format(screen))

	@contextmanager
	def _focused(self):
		"""The game only acts on a held button while it has the mouse, which needs window focus."""
		before = self.harness.getWindowFocus()
		self._focus(True)
		try:
			self.sleep(INPUT_SECONDS)
			yield
		finally:
			if before.overridden:
				self._focus(before.focused)
			else:
				require_success(self.harness.clearWindowFocus(ACTION_WAIT_MILLIS), "clearWindowFocus")

	def _focus(self, focused):
		require_success(self.harness.setWindowFocus(focused, ACTION_WAIT_MILLIS), "setWindowFocus")

	def _poll(self, position, condition, timeout):
		deadline = self.clock() + timeout
		while True:
			block = self.block(position)
			if condition(block):
				return block
			if self.clock() >= deadline:
				raise BlockError("timed_out", "{} is still {}".format(_text(position), block.key))
			self.sleep(POLL_SECONDS)

	def _wait_for_change(self, position, condition, timeout):
		deadline = self.clock() + timeout
		while True:
			self._poll(position, condition, max(0.0, deadline - self.clock()))
			self.sleep(CONFIRM_SECONDS)
			block = self.block(position)
			if condition(block):
				return block
			if self.clock() >= deadline:
				raise BlockError("timed_out", "the change at {} did not last".format(_text(position)))

	@staticmethod
	def _distance(first, second):
		return math.sqrt((first.x - second.x) ** 2 + (first.y - second.y) ** 2 + (first.z - second.z) ** 2)


def _center(position):
	return Vec3d(position.x + 0.5, position.y + 0.5, position.z + 0.5)


def _text(position):
	return "({}, {}, {})".format(position.x, position.y, position.z)
