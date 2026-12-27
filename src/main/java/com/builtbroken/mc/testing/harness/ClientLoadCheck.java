package com.builtbroken.mc.testing.harness;

import java.lang.reflect.Field;
import java.util.List;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraftforge.fml.client.gui.LoadingErrorScreen;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Client-only load checks. Must only be referenced on the physical client (e.g.
 * through {@code DistExecutor}).
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ClientLoadCheck
{
	private static final Logger LOGGER = LogManager.getLogger(ClientLoadCheck.class);

	/**
	 * @return true once the game's loading overlay has been dismissed
	 */
	static boolean isLoadingOverlayGone()
	{
		return Minecraft.getInstance().loadingGui == null;
	}

	/**
	 * @return true while the client hosts an integrated server, that is, while a
	 *         single-player world (which can be opened to LAN) is loaded
	 */
	static boolean isIntegratedServerRunning()
	{
		return Minecraft.getInstance().getIntegratedServer() != null;
	}

	/**
	 * @return simple class name of the screen being shown, or an empty string when
	 *         there is none (or Minecraft is not created yet)
	 */
	static String currentScreenName()
	{
		final Screen screen = currentScreen();
		return screen == null ? "" : screen.getClass().getSimpleName();
	}

	/**
	 * Forge uses the same screen to show mod loading errors and mod loading
	 * warnings; only the errors mean that loading failed. Forge keeps the errors in
	 * a private field, so it is read reflectively. If that fails, a shown screen is
	 * reported as a failure, since hiding a real failure would be worse.
	 *
	 * @return true if Forge replaced the game with a screen listing mod loading
	 *         errors
	 */
	static boolean hasLoadingErrors()
	{
		final Screen screen = currentScreen();
		if (!(screen instanceof LoadingErrorScreen))
		{
			return false;
		}
		try
		{
			final Field errors = LoadingErrorScreen.class.getDeclaredField("modLoadErrors");
			errors.setAccessible(true); // NOPMD - Forge exposes no accessor for the loading errors
			return !((List<?>) errors.get(screen)).isEmpty();
		} catch (ReflectiveOperationException | RuntimeException e)
		{
			LOGGER.warn("Unable to read Forge's loading errors; reporting the loading error screen as a failure", e);
			return true;
		}
	}

	private static Screen currentScreen()
	{
		return Minecraft.getInstance().currentScreen;
	}
}
