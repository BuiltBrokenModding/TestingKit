package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import java.util.Collections;
import java.util.List;

/**
 * Reads the parts of the game status that come from Forge and Minecraft, so the
 * status call can be tested without a running game.
 */
public interface EnvironmentProbe
{
	/** Probe for when no game is running; reports nothing. */
	EnvironmentProbe NONE = new EnvironmentProbe()
	{
		@Override
		public String side()
		{
			return "UNKNOWN";
		}

		@Override
		public String currentScreen()
		{
			return "";
		}

		@Override
		public boolean loadingFailed()
		{
			return false;
		}

		@Override
		public int loadingWarnings()
		{
			return 0;
		}

		@Override
		public List<StartupMessage> startupMessages()
		{
			return Collections.emptyList();
		}
	};

	/**
	 * @return {@code CLIENT} or {@code DEDICATED_SERVER}
	 */
	String side();

	/**
	 * @return simple class name of the screen the client is showing, or an empty
	 *         string when there is none (or on a server)
	 */
	String currentScreen();

	/**
	 * @return true if Forge reported that mod loading failed
	 */
	boolean loadingFailed();

	/**
	 * @return number of mod loading warnings Forge has recorded
	 */
	int loadingWarnings();

	/**
	 * @return Forge's startup progress messages, oldest first
	 */
	List<StartupMessage> startupMessages();
}
