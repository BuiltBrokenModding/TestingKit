package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.PlayerAim;
import com.builtbroken.mc.testing.harness.thrift.Vec3d;
import java.util.EnumSet;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.network.play.server.SPlayerPositionLookPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;

/**
 * Turns the view of players on the logical server. {@link #turn} must be called
 * on the server thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
@SuppressWarnings("PMD.CloseResource") // Minecraft and Forge own the server.
final class ServerAimAccess
{
	private static final AimController CONTROLLER = new AimController();

	static void register()
	{
		MinecraftForge.EVENT_BUS.addListener(ServerAimAccess::onTick);
	}

	/** @return the running turn, or null when there is no such player */
	static CompletableFuture<PlayerAim> turn(MinecraftServer server, String identifier,
			Function<Vec3d, AimAngles> target, int durationTicks)
	{
		final ServerPlayerEntity player = ServerEntityAccess.findPlayer(server, identifier);
		if (player == null)
		{
			return null;
		}
		final ServerView view = new ServerView(server, player);
		return CONTROLLER.start(player.getUniqueID(), view, target.apply(view.aim().getEyePosition()), durationTicks);
	}

	private static void onTick(TickEvent.ServerTickEvent event)
	{
		if (event.phase == TickEvent.Phase.START)
		{
			CONTROLLER.onTickStart();
		} else
		{
			CONTROLLER.onTickEnd();
		}
	}

	@RequiredArgsConstructor
	private static final class ServerView implements AimController.Subject
	{
		private final MinecraftServer server;
		private final ServerPlayerEntity player;

		// Entity equality is by network id, which a respawned player keeps, so only
		// identity shows it is the same player object.
		@Override
		@SuppressWarnings("PMD.CompareObjectsWithEquals")
		public boolean isAvailable()
		{
			return server.getPlayerList().getPlayerByUUID(player.getUniqueID()) == player;
		}

		@Override
		public float yaw()
		{
			return player.rotationYaw;
		}

		@Override
		public float pitch()
		{
			return player.rotationPitch;
		}

		@Override
		public void look(float yaw, float pitch)
		{
			// Relative position flags with the current position send a zero offset, so
			// only the client's view changes.
			player.connection.setPlayerLocation(player.posX, player.posY, player.posZ, yaw, pitch,
					EnumSet.of(SPlayerPositionLookPacket.Flags.X, SPlayerPositionLookPacket.Flags.Y,
							SPlayerPositionLookPacket.Flags.Z));
			player.setRotationYawHead(yaw);
		}

		@Override
		public PlayerAim aim()
		{
			return EntityInfoFactory.aim(player, player.isCreative());
		}
	}
}
