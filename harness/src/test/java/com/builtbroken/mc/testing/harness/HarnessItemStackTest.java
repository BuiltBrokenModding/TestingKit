package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.builtbroken.mc.testing.harness.thrift.HarnessFailure;
import com.builtbroken.mc.testing.harness.thrift.Item;
import com.builtbroken.mc.testing.harness.thrift.ItemQuery;
import com.builtbroken.mc.testing.harness.thrift.ItemStack;
import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

@DisplayName("Harness item stack calls")
class HarnessItemStackTest
{
	private static final String PLAYER_NAME = "Dev";
	private static final int SLOT = 36;

	private final FakeProbe probe = new FakeProbe();
	private final HarnessServiceHandler handler = new HarnessServiceHandler(new GameLoadState(), new GamePhaseTracker(),
			probe);

	@Test
	@DisplayName("a query without a player reads the local client's copy")
	void noPlayerReadsTheLocalCopy() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT);

		// Act
		final ItemStack stack = handler.getItemStack(new ItemQuery().setSlot(SLOT));

		// Assert
		assertEquals(Arrays.asList(probe.reply, SLOT, null), Arrays.asList(stack, probe.slot, probe.player),
				"The local player's slot must be read");
	}

	@Test
	@DisplayName("a named player is read from the server")
	void playerReadsTheServerCopy() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.DEDICATED_SERVER);

		// Act
		handler.getItemStack(new ItemQuery().setSlot(SLOT).setPlayer(PLAYER_NAME));

		// Assert
		assertEquals(PLAYER_NAME, probe.player, "The player must reach the probe");
	}

	@Test
	@DisplayName("a negative slot is rejected")
	void rejectsNegativeSlots()
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT);

		// Act and assert
		assertRefused(harnessConstants.ERROR_REQUEST_INVALID, () -> handler.getItemStack(new ItemQuery().setSlot(-1)),
				"The slot must be rejected");
	}

	@Test
	@DisplayName("a missing query is rejected")
	void rejectsMissingQuery()
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT);

		// Act and assert
		assertRefused(harnessConstants.ERROR_REQUEST_INVALID, () -> handler.getItemStack(null), "A query is required");
	}

	private static void assertRefused(String key, Executable call, String message)
	{
		final HarnessFailure failure = assertThrows(HarnessFailure.class, call, message);
		assertEquals(Arrays.asList(EndpointRegistry.GET_ITEM_STACK, key),
				Arrays.asList(failure.getEndpoint(), failure.getError().getKey()), message);
	}

	private static class FakeProbe implements EnvironmentProbe
	{
		private final ItemStack reply = new ItemStack().setItem(new Item("minecraft:stone", "Stone")).setCount(1);
		private Set<HarnessEnvironment> environments;
		private int slot;
		private String player;

		@Override
		public Set<HarnessEnvironment> activeEnvironments()
		{
			return environments;
		}

		@Override
		public ItemStack itemStack(int requestedSlot, String requestedPlayer)
		{
			slot = requestedSlot;
			player = requestedPlayer;
			return reply;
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
