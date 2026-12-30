package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.BlockFace;
import com.builtbroken.mc.testing.harness.thrift.HitType;
import com.builtbroken.mc.testing.harness.thrift.PlayerAim;
import com.builtbroken.mc.testing.harness.thrift.RaytraceRequest;
import com.builtbroken.mc.testing.harness.thrift.RaytraceResult;
import java.util.Optional;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.BlockRayTraceResult;
import net.minecraft.util.math.RayTraceContext;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * Follows a player's line of sight, the same way for client and server worlds.
 * Must be called on the thread that owns the player. The request must already
 * be valid. Never loads chunks.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
// Keeps the closest hit while searching, and Minecraft owns the worlds
@SuppressWarnings(
{"PMD.DataflowAnomalyAnalysis", "PMD.CloseResource"})
final class RayTracer
{
	/** Small enough that the line cannot skip a chunk. */
	private static final double LOADED_CHECK_STEP = 0.5;

	static RaytraceResult trace(PlayerEntity player, boolean creative, RaytraceRequest request)
	{
		final PlayerAim aim = EntityInfoFactory.aim(player, creative);
		final Vec3d eye = new Vec3d(aim.getEyePosition().getX(), aim.getEyePosition().getY(),
				aim.getEyePosition().getZ());
		final Vec3d direction = direction(request.isSetYaw() ? request.getYaw() : aim.getYaw(),
				request.isSetPitch() ? request.getPitch() : aim.getPitch());
		final World world = player.world;
		final double distance = loadedDistance(world, eye, direction,
				request.isSetDistance() ? request.getDistance() : aim.getReach());
		final Vec3d end = eye.add(direction.scale(distance));

		final BlockRayTraceResult block = world.rayTraceBlocks(new RayTraceContext(eye, end,
				RayTraceContext.BlockMode.OUTLINE,
				request.isIncludeFluids() ? RayTraceContext.FluidMode.ANY : RayTraceContext.FluidMode.NONE, player));
		final boolean hitBlock = block.getType() == RayTraceResult.Type.BLOCK;
		final Vec3d blockEnd = hitBlock ? block.getHitVec() : end;

		if (!request.isSetIncludeEntities() || request.isIncludeEntities())
		{
			final Optional<RaytraceResult> entity = closestEntity(player, eye, blockEnd);
			if (entity.isPresent())
			{
				return entity.get();
			}
		}
		if (!hitBlock)
		{
			return result(HitType.MISS, eye, end);
		}
		return result(HitType.BLOCK, eye, blockEnd).setBlock(BlockInspector.describe(world, block.getPos()))
				.setFace(BlockFace.valueOf(block.getFace().name()));
	}

	/** @return the unit vector for Minecraft look angles in degrees */
	static Vec3d direction(double yaw, double pitch)
	{
		final double yawRadians = Math.toRadians(yaw);
		final double pitchRadians = Math.toRadians(pitch);
		final double horizontal = Math.cos(pitchRadians);
		return new Vec3d(-Math.sin(yawRadians) * horizontal, -Math.sin(pitchRadians),
				Math.cos(yawRadians) * horizontal);
	}

	/**
	 * @return how far the line can go, up to {@code distance}, before it reaches a
	 *         chunk that is not loaded
	 */
	static double loadedDistance(World world, Vec3d eye, Vec3d direction, double distance)
	{
		double loaded = 0;
		while (loaded < distance)
		{
			final double next = Math.min(distance, loaded + LOADED_CHECK_STEP);
			if (!BlockInspector.isLoaded(world, new BlockPos(eye.add(direction.scale(next)))))
			{
				break;
			}
			loaded = next;
		}
		return loaded;
	}

	private static Optional<RaytraceResult> closestEntity(Entity viewer, Vec3d eye, Vec3d end)
	{
		Entity closest = null;
		Vec3d closestHit = end;
		for (Entity entity : viewer.world.getEntitiesInAABBexcluding(viewer, new AxisAlignedBB(eye, end).grow(1),
				candidate -> !candidate.isSpectator() && candidate.canBeCollidedWith()))
		{
			final AxisAlignedBB box = entity.getBoundingBox().grow(entity.getCollisionBorderSize());
			final Optional<Vec3d> hit = box.contains(eye) ? Optional.of(eye) : box.rayTrace(eye, end);
			if (hit.isPresent() && eye.squareDistanceTo(hit.get()) < eye.squareDistanceTo(closestHit))
			{
				closest = entity;
				closestHit = hit.get();
			}
		}
		if (closest == null)
		{
			return Optional.empty();
		}
		return Optional.of(result(HitType.ENTITY, eye, closestHit).setEntity(EntityInfoFactory.fromEntity(closest)));
	}

	private static RaytraceResult result(HitType type, Vec3d eye, Vec3d hit)
	{
		return new RaytraceResult(type, new com.builtbroken.mc.testing.harness.thrift.Vec3d(hit.x, hit.y, hit.z),
				eye.distanceTo(hit));
	}
}
