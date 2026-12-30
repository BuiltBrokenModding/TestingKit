package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.EntityInfo;
import com.builtbroken.mc.testing.harness.thrift.PlayerAim;
import com.builtbroken.mc.testing.harness.thrift.PlayerInfo;
import com.builtbroken.mc.testing.harness.thrift.RaytraceRequest;
import com.builtbroken.mc.testing.harness.thrift.RaytraceResult;
import com.builtbroken.mc.testing.harness.thrift.Vec3d;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.player.ClientPlayerEntity;
import net.minecraft.world.World;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Reads the local player as the client sees it. Must only be referenced on the
 * physical client. Methods return null when no world is loaded.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ClientEntityAccess
{
	private static final Logger LOGGER = LogManager.getLogger(ClientEntityAccess.class);
	private static final long ARRIVAL_TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(5);
	private static final long ARRIVAL_POLL_MILLIS = 20;
	private static final double HORIZONTAL_TOLERANCE = 0.5;
	/** Wider than horizontally, as the player may already be falling. */
	private static final double VERTICAL_TOLERANCE = 1;

	static EntityInfo localEntity()
	{
		return ClientMouseCheck.callOnClientThread(() ->
		{
			final ClientPlayerEntity player = Minecraft.getInstance().player;
			return player == null ? null : EntityInfoFactory.fromEntity(player);
		});
	}

	static PlayerInfo localPlayer()
	{
		return ClientMouseCheck.callOnClientThread(() ->
		{
			final Minecraft minecraft = Minecraft.getInstance();
			return minecraft.player == null || minecraft.playerController == null
					? null
					: EntityInfoFactory.fromPlayer(minecraft.player, minecraft.playerController.getCurrentGameType());
		});
	}

	static PlayerAim localAim()
	{
		return ClientMouseCheck.callOnClientThread(() ->
		{
			final Minecraft minecraft = Minecraft.getInstance();
			return minecraft.player == null || minecraft.playerController == null
					? null
					: EntityInfoFactory.aim(minecraft.player,
							minecraft.playerController.getCurrentGameType().isCreative());
		});
	}

	static RaytraceResult raytrace(RaytraceRequest request)
	{
		return ClientMouseCheck.callOnClientThread(() ->
		{
			final Minecraft minecraft = Minecraft.getInstance();
			return minecraft.player == null || minecraft.playerController == null
					? null
					: RayTracer.trace(minecraft.player, minecraft.playerController.getCurrentGameType().isCreative(),
							request);
		});
	}

	/** @return what was read from the client's world, or null without one */
	static <T> T readWorld(Function<World, T> read)
	{
		return ClientMouseCheck.callOnClientThread(() ->
		{
			final World world = Minecraft.getInstance().world;
			return world == null ? null : read.apply(world);
		});
	}

	/**
	 * Waits for the server's teleport to reach the client, so that a following
	 * client call does not act from the old position. Gives up after a few seconds,
	 * as the move has already happened on the server.
	 */
	@SuppressWarnings("PMD.DataflowAnomalyAnalysis")
	static void awaitArrival(Vec3d position)
	{
		final long deadline = System.nanoTime() + ARRIVAL_TIMEOUT_NANOS;
		while (!ClientMouseCheck.callOnClientThread(() -> isAt(position)))
		{
			if (System.nanoTime() - deadline > 0)
			{
				LOGGER.warn("The client has not moved to the teleport position yet");
				return;
			}
			try
			{
				Thread.sleep(ARRIVAL_POLL_MILLIS);
			} catch (InterruptedException e)
			{
				Thread.currentThread().interrupt();
				return;
			}
		}
	}

	private static boolean isAt(Vec3d position)
	{
		final ClientPlayerEntity player = Minecraft.getInstance().player;
		return player != null && Math.abs(player.posX - position.getX()) < HORIZONTAL_TOLERANCE
				&& Math.abs(player.posZ - position.getZ()) < HORIZONTAL_TOLERANCE
				&& Math.abs(player.posY - position.getY()) < VERTICAL_TOLERANCE;
	}
}
