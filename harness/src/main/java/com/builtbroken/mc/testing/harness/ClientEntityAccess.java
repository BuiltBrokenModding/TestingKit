package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.EntityInfo;
import com.builtbroken.mc.testing.harness.thrift.BlockTypeInfo;
import com.builtbroken.mc.testing.harness.thrift.EntityTypeInfo;
import com.builtbroken.mc.testing.harness.thrift.Item;
import com.builtbroken.mc.testing.harness.thrift.ItemStack;
import com.builtbroken.mc.testing.harness.thrift.PlayerAim;
import com.builtbroken.mc.testing.harness.thrift.PlayerInfo;
import com.builtbroken.mc.testing.harness.thrift.RaytraceRequest;
import com.builtbroken.mc.testing.harness.thrift.RaytraceResult;
import com.builtbroken.mc.testing.harness.thrift.Vec3d;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.player.ClientPlayerEntity;
import net.minecraft.world.World;

/**
 * Reads the local player as the client sees it. Must only be referenced on the
 * physical client. Methods return null when no world is loaded.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ClientEntityAccess
{
	private static final long ARRIVAL_TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(5);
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

	static ItemStack itemStack(int slot)
	{
		return ClientMouseCheck.callOnClientThread(() ->
		{
			final ClientPlayerEntity player = Minecraft.getInstance().player;
			return player == null ? null : ItemStackInspector.read(player.openContainer, slot);
		});
	}

	static Item itemInfo(String key)
	{
		return ClientMouseCheck.callOnClientThread(() -> new ItemInfoInspector().lookup(key));
	}

	static BlockTypeInfo blockInfo(String key)
	{
		return ClientMouseCheck.callOnClientThread(() -> new BlockTypeInfoInspector().lookup(key));
	}

	static List<BlockTypeInfo> registeredBlocks()
	{
		return ClientMouseCheck.callOnClientThread(() -> new BlockCatalogInspector().all());
	}

	static List<Item> registeredItems()
	{
		return ClientMouseCheck.callOnClientThread(() -> new ItemCatalogInspector().all());
	}

	static EntityTypeInfo entityTypeInfo(String key)
	{
		return ClientMouseCheck.callOnClientThread(() -> new EntityTypeInfoInspector().lookup(key));
	}

	static List<EntityTypeInfo> registeredEntityTypes()
	{
		return ClientMouseCheck.callOnClientThread(() -> new EntityTypeCatalogInspector().all());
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
	 * @return completed once the server's teleport has reached the client, so that
	 *         a following client call does not act from the old position
	 */
	static CompletableFuture<Void> arrival(Vec3d position)
	{
		return ClientTickWaits.CONDITIONS.await(() -> isAt(position), ARRIVAL_TIMEOUT_NANOS,
				() -> HarnessErrors.refusal(harnessConstants.ERROR_OPERATION_TIMEOUT,
						"the server moved the player, but the client did not follow within 5 seconds"));
	}

	private static boolean isAt(Vec3d position)
	{
		final ClientPlayerEntity player = Minecraft.getInstance().player;
		return player != null && Math.abs(player.posX - position.getX()) < HORIZONTAL_TOLERANCE
				&& Math.abs(player.posZ - position.getZ()) < HORIZONTAL_TOLERANCE
				&& Math.abs(player.posY - position.getY()) < VERTICAL_TOLERANCE;
	}
}
