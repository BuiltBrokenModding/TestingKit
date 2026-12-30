package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.builtbroken.mc.testing.harness.thrift.EndpointUnavailable;
import com.builtbroken.mc.testing.harness.thrift.PlayerAim;
import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import com.builtbroken.mc.testing.harness.thrift.Vec3d;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Harness aim calls")
class HarnessAimTest
{
	private static final String PLAYER_NAME = "Dev";

	private final FakeProbe probe = new FakeProbe();
	private final HarnessServiceHandler handler = new HarnessServiceHandler(new GameLoadState(), new GamePhaseTracker(),
			probe);

	@Test
	@DisplayName("getPlayerAim returns what the probe read for the player")
	void getPlayerAimReturnsTheProbeAim() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.DEDICATED_SERVER);

		// Act and assert
		assertEquals(Arrays.asList(probe.aimReply, PLAYER_NAME),
				Arrays.asList(handler.getPlayerAim(PLAYER_NAME), probe.requested),
				"The probe aim for the player must be returned");
	}

	@Test
	@DisplayName("a blank player reads the local client player")
	void blankPlayerMeansTheLocalPlayer() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT);

		// Act
		handler.getPlayerAim("");

		// Assert
		assertNull(probe.requested, "The probe must be asked for the local player");
	}

	@Test
	@DisplayName("reading the local aim is refused on a dedicated server")
	void localAimNeedsAClient()
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.DEDICATED_SERVER);

		// Act and assert
		assertThrows(EndpointUnavailable.class, () -> handler.getPlayerAim(""), "The local player needs a client");
	}

	private static class FakeProbe implements EnvironmentProbe
	{
		private final PlayerAim aimReply = new PlayerAim().setYaw(90).setPitch(15)
				.setEyePosition(new Vec3d(0.5, 65.62, 0.5)).setReach(5);
		private Set<HarnessEnvironment> environments;
		private String requested;

		@Override
		public Set<HarnessEnvironment> activeEnvironments()
		{
			return environments;
		}

		@Override
		public PlayerAim playerAim(String player)
		{
			requested = player;
			return aimReply;
		}

		@Override
		public String side()
		{
			return "CLIENT";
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
	}
}
