package com.builtbroken.mc.testing.harness;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.client.Minecraft;

/**
 * Client-only load checks. Must only be referenced on the physical client (e.g.
 * through {@code DistExecutor}).
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ClientLoadCheck
{
	/**
	 * @return true once the game's loading overlay has been dismissed
	 */
	static boolean isLoadingOverlayGone()
	{
		return Minecraft.getInstance().loadingGui == null;
	}
}
