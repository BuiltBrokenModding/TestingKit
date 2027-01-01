package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.EntityInfo;
import com.builtbroken.mc.testing.harness.thrift.ItemStack;
import com.builtbroken.mc.testing.harness.thrift.PlayerAim;
import com.builtbroken.mc.testing.harness.thrift.PlayerInfo;
import com.builtbroken.mc.testing.harness.thrift.RaytraceRequest;
import com.builtbroken.mc.testing.harness.thrift.RaytraceResult;
import com.builtbroken.mc.testing.harness.thrift.Vec3d;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.server.ServerWorld;

/**
 * Finds and moves entities on the logical server. Every method must be called
 * on the server thread and returns null when the target does not exist.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
@SuppressWarnings("PMD.CloseResource") // Minecraft and Forge own the server and its worlds.
final class ServerEntityAccess
{
	static EntityInfo entity(MinecraftServer server, String identifier)
	{
		final Entity entity = find(server, identifier);
		return entity == null ? null : EntityInfoFactory.fromEntity(entity);
	}

	static PlayerInfo player(MinecraftServer server, String identifier)
	{
		final ServerPlayerEntity player = findPlayer(server, identifier);
		return player == null ? null : info(player);
	}

	static PlayerAim aim(MinecraftServer server, String identifier)
	{
		final ServerPlayerEntity player = findPlayer(server, identifier);
		return player == null ? null : EntityInfoFactory.aim(player, player.isCreative());
	}

	static RaytraceResult raytrace(MinecraftServer server, String identifier, RaytraceRequest request)
	{
		final ServerPlayerEntity player = findPlayer(server, identifier);
		return player == null ? null : RayTracer.trace(player, player.isCreative(), request);
	}

	static ItemStack itemStack(MinecraftServer server, String identifier, int slot)
	{
		final ServerPlayerEntity player = findPlayer(server, identifier);
		return player == null ? null : ItemStackInspector.read(player.openContainer, slot);
	}

	/** @return what was read, or null when the target has no loaded world */
	static <T> T readWorld(MinecraftServer server, WorldTarget target, Function<World, T> read)
	{
		if (target.getPlayer() != null)
		{
			final ServerPlayerEntity player = findPlayer(server, target.getPlayer());
			return player == null ? null : read.apply(player.world);
		}
		for (ServerWorld world : server.getWorlds())
		{
			if (target.getDimensionId().equals(WorldSnapshotFactory.dimensionId(world)))
			{
				return read.apply(world);
			}
		}
		return null;
	}

	static PlayerInfo teleport(MinecraftServer server, Vec3d position, String identifier)
	{
		final ServerPlayerEntity player = findPlayer(server, identifier);
		if (player == null)
		{
			return null;
		}
		if (player.isSleeping())
		{
			player.wakeUpPlayer(true, true, false);
		}
		player.stopRiding();
		player.connection.setPlayerLocation(position.getX(), position.getY(), position.getZ(), player.rotationYaw,
				player.rotationPitch);
		// Momentum and fall distance from before the move must not carry over to the
		// new position.
		player.setMotion(net.minecraft.util.math.Vec3d.ZERO);
		player.fallDistance = 0;
		return info(player);
	}

	private static PlayerInfo info(ServerPlayerEntity player)
	{
		return EntityInfoFactory.fromPlayer(player, player.interactionManager.getGameType());
	}

	static ServerPlayerEntity findPlayer(MinecraftServer server, String identifier)
	{
		final Optional<UUID> uuid = EntityIdentifier.uuid(identifier);
		return uuid.isPresent()
				? server.getPlayerList().getPlayerByUUID(uuid.get())
				: server.getPlayerList().getPlayerByUsername(identifier);
	}

	private static Entity find(MinecraftServer server, String identifier)
	{
		final ServerPlayerEntity player = findPlayer(server, identifier);
		final Optional<UUID> uuid = EntityIdentifier.uuid(identifier);
		if (player != null || !uuid.isPresent())
		{
			return player;
		}
		for (ServerWorld world : server.getWorlds())
		{
			final Entity entity = world.getEntityByUuid(uuid.get());
			if (entity != null)
			{
				return entity;
			}
		}
		return null;
	}
}
