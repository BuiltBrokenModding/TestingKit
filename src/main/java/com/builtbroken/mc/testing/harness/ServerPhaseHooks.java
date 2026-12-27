package com.builtbroken.mc.testing.harness;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLDedicatedServerSetupEvent;

/**
 * Dedicated-server-only lifecycle hooks. Must only be referenced on a dedicated
 * server (e.g. through {@code DistExecutor}).
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ServerPhaseHooks
{
	static void register(GamePhaseTracker tracker, IEventBus modEventBus)
	{
		modEventBus.addListener((FMLDedicatedServerSetupEvent event) -> tracker.record(GamePhase.SIDED_SETUP));
	}
}
