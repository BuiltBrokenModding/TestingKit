package com.builtbroken.mc.testing.harness;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.client.gui.screen.MainMenuScreen;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Client-only lifecycle hooks. Must only be referenced on the physical client
 * (e.g. through {@code DistExecutor}).
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ClientPhaseHooks
{
	static void register(GamePhaseTracker tracker, IEventBus modEventBus)
	{
		modEventBus.addListener((FMLClientSetupEvent event) -> tracker.record(GamePhase.SIDED_SETUP));
		MinecraftForge.EVENT_BUS.addListener((GuiOpenEvent event) ->
		{
			if (event.getGui() instanceof MainMenuScreen)
			{
				tracker.record(GamePhase.MAIN_MENU);
			}
		});
		if (ClientInputBlock.isRequested())
		{
			// The game registers its GLFW callbacks after mod construction, so block once
			// ticking
			MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent event) -> ClientInputBlock.apply());
		}
	}
}
