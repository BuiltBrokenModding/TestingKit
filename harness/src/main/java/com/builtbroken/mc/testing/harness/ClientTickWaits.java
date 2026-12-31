package com.builtbroken.mc.testing.harness;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;

/**
 * The client's {@link TickConditions}. Must only be registered on the physical
 * client.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ClientTickWaits
{
	static final TickConditions CONDITIONS = new TickConditions();

	/**
	 * @param afterTick
	 *            run at the end of every client tick, after the waits
	 */
	static void register(Runnable afterTick)
	{
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent event) ->
		{
			if (event.phase == TickEvent.Phase.END)
			{
				CONDITIONS.onTick();
				afterTick.run();
			}
		});
	}
}
