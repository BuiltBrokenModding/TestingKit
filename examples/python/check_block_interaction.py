#!/usr/bin/env python3
"""Aim and block endpoints in a real client: create a Superflat world, then exercise each call.

Each endpoint has its own stage method, so a failure points at the call that broke.
"""

import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "python" / "tools"))

import checkout_paths  # noqa: F401
from container_suite import suite_main
from harness_blocks import BlockError, HarnessBlocks
from harness_client import ACTION_WAIT_MILLIS, require_success
from harness_steps import HarnessSteps, WorldSettings
from testkit_harness import constants
from testkit_harness.ttypes import (AimAtRequest, AimRequest, BlockFace, BlockPosition, BlockQuery, BlockScanRequest,
		HarnessFailure, HitType, ItemQuery, MouseTargetType, RaytraceRequest, Vec3d)

WORLD_NAME = "block interaction"
WORLD_COMMANDS = ("/gamemode creative", "/difficulty peaceful", "/time set day", "/gamerule doDaylightCycle false",
		"/weather clear", "/tp @s 0.5 4 0.5 0 0")


class BlockFlow:
	def __init__(self, harness, driver, report):
		self.harness = harness
		self.driver = driver
		self.report = report
		self.steps = HarnessSteps(harness, driver, report, screenshots=True)

	def enter_world(self):
		self.steps.wait_for_main_menu()
		selection = self.steps.open_world_list()
		self.steps.create_world(WorldSettings(WORLD_NAME, "creative", "superflat"), selection)
		self.steps.wait_in_world(timeout=300)
		self.steps.run_chat_commands(WORLD_COMMANDS)
		time.sleep(2.0)

	def stage_get_player_aim(self):
		harness, report = self.harness, self.report
		local = harness.getPlayerAim("")
		player = harness.getPlayer("")
		position = player.entity.position
		report.check("getPlayerAim reads the local look angles",
				abs(local.yaw - player.entity.yaw) < 0.01 and abs(local.pitch - player.entity.pitch) < 0.01,
				repr(local))
		report.check("getPlayerAim puts the eyes above the feet", local.eyePosition.x == position.x
				and abs(local.eyePosition.y - position.y - 1.62) < 0.01 and local.eyePosition.z == position.z,
				repr(local))
		report.check("getPlayerAim reports the creative reach", local.reach == 5.0, repr(local))
		named = harness.getPlayerAim(player.name)
		report.check("getPlayerAim reads the server player", named == local, "{} != {}".format(named, local))

	def stage_set_player_aim(self):
		harness, report = self.harness, self.report
		start = harness.getPlayer("").entity.position
		aim = self.set_player_aim(AimRequest(yaw=90, pitch=30))
		report.check("setPlayerAim snaps the local view", abs(aim.yaw - 90) < 0.01 and abs(aim.pitch - 30) < 0.01,
				repr(aim))
		time.sleep(0.5)
		server = harness.getPlayerAim(harness.getPlayer("").name)
		report.check("the server sees the local snap", abs(server.yaw - 90) < 1 and abs(server.pitch - 30) < 1,
				repr(server))
		report.check("the crosshair targets the ground after the turn", self.crosshair_is_on_a_block())

		began = time.monotonic()
		aim = self.set_player_aim(AimRequest(yaw=-90, pitch=-20, durationTicks=40))
		elapsed = time.monotonic() - began
		report.check("a smooth turn takes its duration", 1.5 < elapsed < 5, elapsed)
		report.check("a smooth turn ends on the requested view",
				self.same_angle(aim.yaw, -90) and abs(aim.pitch + 20) < 0.01, repr(aim))

		name = harness.getPlayer("").name
		self.set_player_aim(AimRequest(yaw=180, pitch=45, player=name))
		time.sleep(0.5)
		client = harness.getPlayerAim("")
		report.check("a server turn reaches the client",
				self.same_angle(client.yaw, 180) and abs(client.pitch - 45) < 1, repr(client))
		report.check("a server turn keeps the position", harness.getPlayer("").entity.position == start)
		report.check("setPlayerAim rejects a pitch past straight down",
				self.is_rejected(self.set_player_aim, AimRequest(yaw=0, pitch=91)))

	def stage_aim_at(self):
		harness, report = self.harness, self.report
		self.aim_at(AimAtRequest(target=Vec3d(2.5, 4.0, 0.5)))
		player = harness.getPlayer("")
		report.check("aimAt looks down towards a ground block east of the player",
				self.same_angle(player.entity.yaw, -90) and abs(player.entity.pitch - 39.0) < 1, repr(player.entity))
		target = self.crosshair_target()
		report.check("the crosshair is on the block that was aimed at", self.is_block_at(target, 2, 3, 0),
				repr(target))

		self.aim_at(AimAtRequest(target=Vec3d(0.5, 4.0, 3.5), player=player.name, durationTicks=10))
		time.sleep(0.5)
		target = self.crosshair_target()
		report.check("a smooth server aimAt moves the client crosshair to its block",
				self.is_block_at(target, 0, 3, 3), repr(target))

	def stage_get_block(self):
		harness, report = self.harness, self.report
		self.steps.run_chat_commands(("/setblock 2 4 2 minecraft:oak_slab",
				"/setblock -2 4 2 minecraft:chest[facing=east]",
				"/replaceitem block -2 4 2 container.0 minecraft:diamond 3"))
		time.sleep(1.0)
		name = harness.getPlayer("").name

		slab = self.block(2, 4, 2)
		report.check("getBlock reads a slab from the client world", slab.loaded and slab.key == "minecraft:oak_slab"
				and slab.name == "Oak Slab" and slab.properties.get("type") == "bottom"
				and "minecraft:slabs" in slab.tags and not slab.isAir and not slab.hasTileEntity, repr(slab))
		report.check("the aim point of a slab is inside its lower half", slab.aimPoint == Vec3d(2.5, 4.25, 2.5),
				repr(slab.aimPoint))
		self.aim_at(AimAtRequest(target=slab.aimPoint))
		target = self.crosshair_target()
		report.check("aiming at the aim point targets the slab", self.is_block_at(target, 2, 4, 2), repr(target))

		chest = self.block(-2, 4, 2, player=name)
		report.check("getBlock reads a chest from the player's server world", chest.key == "minecraft:chest"
				and chest.properties.get("facing") == "east" and chest.hasTileEntity, repr(chest))
		entity = chest.tileEntity
		report.check("getBlock describes the chest's tile entity without NBT", entity is not None
				and entity.key == "minecraft:chest" and entity.className.endswith("ChestTileEntity") and entity.isTicking
				and entity.nbt is None, repr(entity))
		saved = self.tile_entity(-2, 4, 2, player=name).nbt
		items = [item.compoundValue for item in saved["Items"].listValue]
		report.check("getTileEntity returns the NBT the server's chest saves", [(item["id"].stringValue,
				item["Count"].byteValue) for item in items] == [("minecraft:diamond", 3)], repr(saved))
		local = self.tile_entity(-2, 4, 2).nbt
		report.check("getTileEntity returns the NBT of the client's chest",
				local["id"].stringValue == "minecraft:chest" and local["x"].intValue == -2, repr(local))
		report.check("getBlock has no tile entity for a slab", self.block(2, 4, 2).tileEntity is None)
		report.check("getTileEntity refuses a slab",
				self.tile_entity_refusal(2, 4, 2) == constants.ERROR_TILE_ENTITY_NOT_FOUND)
		report.check("getTileEntity refuses a distant chunk",
				self.tile_entity_refusal(100000, 4, 100000) == constants.ERROR_CHUNK_NOT_LOADED)
		air = self.block(0, 10, 0, dimensionId="minecraft:overworld")
		report.check("getBlock reads air by dimension", air.isAir and air.isReplaceable and air.aimPoint is None,
				repr(air))
		for arguments in ({}, {"dimensionId": "minecraft:overworld"}):
			far = self.block(100000, 4, 100000, **arguments)
			report.check("getBlock does not load a distant chunk", not far.loaded and far.key is None, repr(far))
		report.check("getBlock rejects an unknown dimension", self.is_rejected(harness.getBlock,
				BlockQuery(position=BlockPosition(0, 4, 0), dimensionId="testkit:missing")))

	def stage_get_item_stack(self):
		harness, report = self.harness, self.report
		self.steps.run_chat_commands(("/replaceitem entity @s hotbar.0 minecraft:diamond_sword{owner:\"Dev\"}",
				"/replaceitem entity @s hotbar.1 minecraft:air"))
		time.sleep(1.0)
		name = harness.getPlayer("").name
		for arguments in ({}, {"player": name}):
			stack = harness.getItemStack(ItemQuery(slot=36, **arguments))
			report.check("getItemStack returns the stack's NBT {}".format(sorted(arguments)),
					stack.item.key == "minecraft:diamond_sword" and stack.count == 1
					and stack.nbt["id"].stringValue == "minecraft:diamond_sword"
					and stack.nbt["tag"].compoundValue["owner"].stringValue == "Dev", repr(stack))
			report.check("getItemStack refuses an empty slot {}".format(sorted(arguments)),
					self.item_refusal(ItemQuery(slot=37, **arguments)) == constants.ERROR_ITEM_NOT_FOUND)
			report.check("getItemStack refuses a slot past the menu {}".format(sorted(arguments)),
					self.item_refusal(ItemQuery(slot=1000, **arguments)) == constants.ERROR_REQUEST_INVALID)

	def item_refusal(self, query):
		try:
			self.harness.getItemStack(query)
		except HarnessFailure as failure:
			return failure.error.key
		return None

	def stage_scan_blocks(self):
		harness, report = self.harness, self.report
		name = harness.getPlayer("").name
		for arguments in ({}, {"player": name}, {"dimensionId": "minecraft:overworld"}):
			result = self.scan((-5, 4, -5), (5, 8, 5), **arguments)
			report.check("scanBlocks finds the placed blocks in order {}".format(sorted(arguments)),
					[block.key for block in result.blocks] == ["minecraft:chest", "minecraft:oak_slab"]
					and result.scanned == 605 and result.unloaded == 0 and not result.truncated, repr(result))
		chests = self.scan((5, 8, 5), (-5, 4, -5), keys=["chest"], properties={"facing": "east"})
		report.check("scanBlocks filters by name and state", [block.position for block in chests.blocks]
				== [BlockPosition(-2, 4, 2)], repr(chests))
		ground = self.scan((-5, 3, -5), (5, 3, 5), maxResults=5)
		report.check("scanBlocks reports truncation", len(ground.blocks) == 5 and ground.truncated, repr(ground))
		far = self.scan((100000, 4, 100000), (100001, 4, 100001))
		report.check("scanBlocks counts unloaded positions", far.unloaded == 4 and far.scanned == 0, repr(far))
		report.check("scanBlocks rejects an oversized area", self.is_rejected(harness.scanBlocks,
				BlockScanRequest(start=BlockPosition(0, 0, 0), end=BlockPosition(100, 100, 100))))

	def stage_raytrace(self):
		harness, report = self.harness, self.report
		self.steps.run_chat_commands(("/setblock 3 3 0 minecraft:water",
				"/summon minecraft:pig 0.5 4 -2.5 {NoAI:1b}"))
		time.sleep(1.0)
		name = harness.getPlayer("").name
		before = harness.getPlayerAim("")

		for arguments in ({}, {"player": name}):
			down = harness.raytrace(RaytraceRequest(pitch=90, **arguments))
			report.check("raytrace straight down hits the top of the ground {}".format(sorted(arguments)),
					down.type == HitType.BLOCK and down.block.key == "minecraft:grass_block"
					and down.face == BlockFace.UP and abs(down.distance - 1.62) < 0.01, repr(down))
			pig = harness.raytrace(RaytraceRequest(yaw=180, pitch=21.3, **arguments))
			report.check("raytrace hits an entity {}".format(sorted(arguments)),
					pig.type == HitType.ENTITY and pig.entity.key == "minecraft:pig", repr(pig))
		through = harness.raytrace(RaytraceRequest(yaw=180, pitch=21.3, includeEntities=False))
		report.check("raytrace can ignore entities", through.type != HitType.ENTITY, repr(through))
		sky = harness.raytrace(RaytraceRequest(pitch=-90, distance=20))
		report.check("raytrace into the sky misses", sky.type == HitType.MISS and abs(sky.distance - 20) < 0.01
				and sky.block is None, repr(sky))
		water = harness.raytrace(RaytraceRequest(yaw=-90, pitch=29.8, includeFluids=True))
		dry = harness.raytrace(RaytraceRequest(yaw=-90, pitch=29.8))
		report.check("raytrace hits fluids only when asked", water.block.key == "minecraft:water"
				and dry.block.key == "minecraft:grass_block", "{} / {}".format(water, dry))
		report.check("raytrace leaves the view alone", harness.getPlayerAim("") == before)

		self.aim_at(AimAtRequest(target=Vec3d(2.5, 4.25, 2.5)))
		aimed = harness.raytrace(RaytraceRequest())
		report.check("raytrace follows the current view after aimAt", aimed.type == HitType.BLOCK
				and aimed.block.position == BlockPosition(2, 4, 2), repr(aimed))
		report.check("raytrace rejects a distance over the limit",
				self.is_rejected(harness.raytrace, RaytraceRequest(distance=500)))

	def stage_block_helpers(self):
		harness, report = self.harness, self.report
		blocks = HarnessBlocks(harness)
		self.steps.run_chat_commands(("/replaceitem entity @s weapon.mainhand minecraft:stone 64",
				"/setblock -1 4 1 minecraft:torch"))
		time.sleep(1.0)
		name = harness.getPlayer("").name

		ground = BlockPosition(2, 4, -2)
		placed = blocks.place_block(ground)
		report.check("place_block places the held block on the ground", placed.key == "minecraft:stone", repr(placed))
		report.check("the server has the placed block", self.block(2, 4, -2, player=name).key == "minecraft:stone")
		found = blocks.find_block(["stone"])
		report.check("find_block finds the placed block", found is not None and found.position == ground, repr(found))
		broken = blocks.break_block(ground)
		report.check("break_block removes it in creative", broken.isAir
				and self.block(2, 4, -2, player=name).isAir, repr(broken))

		torch = blocks.break_block(BlockPosition(-1, 4, 1))
		report.check("break_block removes a torch", torch.isAir, repr(torch))

		on_slab = blocks.place_block(BlockPosition(2, 5, 2))
		report.check("place_block builds on a slab", on_slab.key == "minecraft:stone", repr(on_slab))

		start = harness.getPlayer("").entity.position
		self.teleport(Vec3d(-1.5, 4, 0.5))
		time.sleep(0.5)
		on_chest = blocks.place_block(BlockPosition(-2, 5, 2))
		report.check("place_block builds on a chest without opening it", on_chest.key == "minecraft:stone"
				and not harness.getScreen().screen, repr(on_chest))
		self.teleport(start)
		time.sleep(0.5)

		report.check("look_at reports a block out of reach",
				self.failure(blocks.look_at, BlockPosition(0, 3, 20)) == "out_of_reach")
		report.check("place_block reports a missing support",
				self.failure(blocks.place_block, BlockPosition(0, 7, 2)) == "no_support")

		blocks.place_block(ground)
		self.steps.run_chat_command("/gamemode survival")
		time.sleep(1.0)
		began = time.monotonic()
		broken = blocks.break_block(ground)
		elapsed = time.monotonic() - began
		report.check("break_block holds the button until stone breaks in survival", broken.isAir and elapsed > 5
				and self.block(2, 4, -2, player=name).isAir, "{:.1f}s {}".format(elapsed, broken))
		self.steps.run_chat_command("/gamemode creative")

	@staticmethod
	def failure(call, *arguments):
		try:
			call(*arguments)
		except BlockError as error:
			return error.reason
		return None

	def scan(self, start, end, **options):
		return self.harness.scanBlocks(BlockScanRequest(start=BlockPosition(*start), end=BlockPosition(*end),
				**options))

	def block(self, x, y, z, **target):
		return self.harness.getBlock(BlockQuery(position=BlockPosition(x, y, z), **target))

	def tile_entity(self, x, y, z, **target):
		return self.harness.getTileEntity(BlockQuery(position=BlockPosition(x, y, z), **target))

	def tile_entity_refusal(self, x, y, z):
		try:
			self.tile_entity(x, y, z)
		except HarnessFailure as failure:
			return failure.error.key
		return None

	def set_player_aim(self, request):
		return require_success(self.harness.setPlayerAim(request, ACTION_WAIT_MILLIS), "setPlayerAim").aim

	def aim_at(self, request):
		require_success(self.harness.aimAt(request, ACTION_WAIT_MILLIS), "aimAt")

	def teleport(self, position):
		require_success(self.harness.teleportPlayer(position, "", ACTION_WAIT_MILLIS), "teleportPlayer")

	def crosshair_target(self):
		# A right click with an empty hand does nothing to plain ground, and reports the crosshair target
		result = self.harness.clickMouseButton(1, None, ACTION_WAIT_MILLIS)
		return require_success(result, "clickMouseButton").mouseButton.target

	def crosshair_is_on_a_block(self):
		target = self.crosshair_target()
		return target is not None and target.type == MouseTargetType.BLOCK

	@staticmethod
	def is_block_at(target, x, y, z):
		return (target is not None and target.type == MouseTargetType.BLOCK
				and (target.blockX, target.blockY, target.blockZ) == (x, y, z))

	@staticmethod
	def same_angle(first, second):
		return abs((first - second + 180) % 360 - 180) < 1

	@staticmethod
	def is_rejected(call, *arguments):
		try:
			call(*arguments)
		except HarnessFailure:
			return True
		return False

	def run(self):
		self.enter_world()
		self.stage_get_player_aim()
		self.stage_set_player_aim()
		self.stage_aim_at()
		self.stage_get_block()
		self.stage_get_item_stack()
		self.stage_scan_blocks()
		self.stage_raytrace()
		self.stage_block_helpers()


def check_blocks(container, harness, driver, report):
	BlockFlow(harness, driver, report).run()


if __name__ == "__main__":
	sys.exit(suite_main("block_interaction", check_blocks))
