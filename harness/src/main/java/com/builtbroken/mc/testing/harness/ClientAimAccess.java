package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.PlayerAim;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.player.ClientPlayerEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import com.builtbroken.mc.testing.harness.thrift.Vec3d;

/**
 * Turns the local player's view. Must only be referenced on the physical
 * client.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ClientAimAccess
{
	private static final AimController CONTROLLER = new AimController();

	static void register()
	{
		MinecraftForge.EVENT_BUS.addListener(ClientAimAccess::onTick);
	}

	/**
	 * @return completed when the turn is; fails with a {@link HarnessRefusal} when
	 *         no world is loaded
	 */
	@SuppressWarnings("PMD.CloseResource") // Minecraft is a process-wide client singleton managed by Forge.
	static CompletableFuture<PlayerAim> turn(Function<Vec3d, AimAngles> target, int durationTicks)
	{
		return GameThreadTasks.submitAsync(Minecraft.getInstance(), () ->
		{
			final ClientPlayerEntity player = Minecraft.getInstance().player;
			if (player == null || Minecraft.getInstance().playerController == null)
			{
				throw HarnessErrors.refusal(harnessConstants.ERROR_WORLD_NOT_LOADED, "There is no local player");
			}
			final LocalView view = new LocalView(player);
			return CONTROLLER.start(player.getUniqueID(), view, target.apply(view.aim().getEyePosition()),
					durationTicks);
		});
	}

	private static void onTick(TickEvent.ClientTickEvent event)
	{
		if (event.phase == TickEvent.Phase.START)
		{
			CONTROLLER.onTickStart();
			return;
		}
		// The crosshair target is otherwise only updated when the next tick or frame
		// starts, and a click right after the turn must see the new view.
		Minecraft.getInstance().gameRenderer.getMouseOver(1.0F);
		CONTROLLER.onTickEnd();
	}

	@RequiredArgsConstructor
	private static final class LocalView implements AimController.Subject
	{
		private final ClientPlayerEntity player;

		// Entity equality is by network id, so only identity shows it is the same
		// player object.
		@Override
		@SuppressWarnings("PMD.CompareObjectsWithEquals")
		public boolean isAvailable()
		{
			return Minecraft.getInstance().player == player && Minecraft.getInstance().playerController != null;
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
			player.rotationYaw = yaw;
			player.rotationPitch = pitch;
			player.rotationYawHead = yaw;
			player.prevRotationYaw = yaw;
			player.prevRotationPitch = pitch;
			player.prevRotationYawHead = yaw;
		}

		@Override
		public PlayerAim aim()
		{
			return EntityInfoFactory.aim(player,
					Minecraft.getInstance().playerController.getCurrentGameType().isCreative());
		}
	}
}
