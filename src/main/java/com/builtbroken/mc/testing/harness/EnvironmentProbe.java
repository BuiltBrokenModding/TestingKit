package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import com.builtbroken.mc.testing.harness.thrift.ScreenElement;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Reads the parts of the game state that come from Forge and Minecraft, so
 * harness calls can be tested without a running game.
 */
public interface EnvironmentProbe
{
	/**
	 * Probe for when no game is running; reports nothing. As no environment can be
	 * ruled out, every endpoint counts as usable.
	 */
	EnvironmentProbe NONE = new EnvironmentProbe()
	{
		@Override
		public Set<HarnessEnvironment> activeEnvironments()
		{
			return EnumSet.allOf(HarnessEnvironment.class);
		}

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
	 * Evaluated on every call, because a client gains and loses its integrated
	 * server as worlds are opened and closed.
	 *
	 * @return the environments the game is running in right now
	 */
	Set<HarnessEnvironment> activeEnvironments();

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
	 * @return all inspectable UI items on the active screen, or an empty list when
	 *         there is no screen or the environment cannot inspect one
	 */
	default List<ScreenElement> currentScreenUIItems()
	{
		return Collections.emptyList();
	}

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
