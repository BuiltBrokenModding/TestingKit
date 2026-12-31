package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.builtbroken.mc.testing.harness.thrift.GameRuleResult;
import com.builtbroken.mc.testing.harness.thrift.HarnessFailure;
import com.builtbroken.mc.testing.harness.thrift.InputResult;
import com.builtbroken.mc.testing.harness.thrift.OperationState;
import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

class HarnessPreconditionsTest
{
	private static final String DIMENSION = "minecraft:overworld";

	private final FakeProbe probe = new FakeProbe();
	private final GameLoadState loadState = new GameLoadState();
	private final HarnessServiceHandler handler = new HarnessServiceHandler(loadState, new GamePhaseTracker(), probe);

	@Test
	@DisplayName("refuses a change while the game is still loading, and changes nothing")
	void refusesActionsBeforeTheGameIsReady()
	{
		assertEquals(Arrays.asList(harnessConstants.ERROR_GAME_NOT_READY, harnessConstants.ERROR_GAME_NOT_READY, false),
				Arrays.asList(refusalKey(this::setGameRule), refusalKey(() -> handler.typeText("text", 0)),
						probe.changed),
				"Both calls must be refused as not ready, and a refused call must not reach the game");
	}

	@Test
	@DisplayName("reports failed mod loading instead of a game that is not ready")
	void refusesActionsAfterLoadingFailed()
	{
		probe.modLoadingFailed = true;

		assertKey(harnessConstants.ERROR_GAME_LOADING_FAILED, this::setGameRule);
	}

	@Test
	@DisplayName("refuses calls that use the game while it is shutting down")
	void refusesCallsWhileTheGameIsStopping()
	{
		loadState.markLoaded();
		loadState.markStopping();

		assertEquals(Arrays.asList(harnessConstants.ERROR_GAME_STOPPING, harnessConstants.ERROR_GAME_STOPPING, false),
				Arrays.asList(refusalKey(this::setGameRule), refusalKey(handler::getScreen), probe.changed),
				"Both calls must be refused as stopping, and a refused call must not reach the game");
	}

	@Test
	@DisplayName("refuses server calls, but not client input, while the server is stopping")
	void refusesServerCallsWhileTheServerIsStopping() throws HarnessFailure
	{
		loadState.markLoaded();
		loadState.markServerStopping();

		// The list is evaluated in order, so probe.changed is read before the accepted
		// client input changes it.
		assertEquals(
				Arrays.asList(harnessConstants.ERROR_SERVER_STOPPING, harnessConstants.ERROR_SERVER_STOPPING,
						harnessConstants.ERROR_SERVER_STOPPING, false, OperationState.SUCCEEDED),
				Arrays.asList(refusalKey(this::setGameRule), refusalKey(handler::getWorlds),
						refusalKey(() -> handler.getPlayer("Steve")), probe.changed,
						handler.typeText("text", 0).getState()),
				"Server calls must be refused without reaching the game, and client input must still succeed");
	}

	@Test
	@DisplayName("still answers status calls while the game is stopping")
	void answersStatusCallsWhileStopping() throws HarnessFailure
	{
		loadState.markStopping();

		assertFalse(handler.isReady(), "A stopping game must not report itself ready");
		handler.getStatus();
		handler.getEndpoints();
	}

	@Test
	@DisplayName("reports an unexpected exception as an internal error naming the endpoint")
	void reportsUnexpectedErrorsAsInternal()
	{
		loadState.markLoaded();
		probe.broken = true;

		final HarnessFailure failure = failureOf(this::setGameRule);

		assertEquals(Arrays.asList(harnessConstants.ERROR_INTERNAL, "setGameRule"),
				Arrays.asList(failure.getError().getKey(), failure.getEndpoint()),
				"The failure must be internal and name the endpoint");
	}

	@Test
	@DisplayName("has a message for every published error key")
	void everyKeyHasAMessage() throws IllegalAccessException
	{
		final List<String> keys = new ArrayList<>();
		for (Field field : harnessConstants.class.getFields())
		{
			if (field.getName().startsWith("ERROR_"))
			{
				keys.add((String) field.get(null));
			}
		}

		assertEquals(Collections.emptyList(), keys.stream()
				.filter(key -> HarnessErrors.error(key).getMessage().isEmpty()).collect(Collectors.toList()),
				"Every published error key needs a message");
	}

	private void setGameRule() throws HarnessFailure
	{
		handler.setGameRule(DIMENSION, "doDaylightCycle", "false", 0);
	}

	private static void assertKey(String key, Executable call)
	{
		assertEquals(key, refusalKey(call), "The call must be refused with the expected key");
	}

	private static String refusalKey(Executable call)
	{
		return failureOf(call).getError().getKey();
	}

	private static HarnessFailure failureOf(Executable call)
	{
		return assertThrows(HarnessFailure.class, call, "The call must be refused");
	}

	private static final class FakeProbe implements EnvironmentProbe
	{
		private boolean modLoadingFailed;
		private boolean broken;
		private boolean changed;

		@Override
		public CompletableFuture<GameRuleResult> setGameRule(String dimensionId, String ruleName, String value)
		{
			if (broken)
			{
				throw new IllegalStateException("boom");
			}
			changed = true;
			return CompletableFuture.completedFuture(new GameRuleResult(ruleName, "true", value, true));
		}

		@Override
		public CompletableFuture<InputResult> typeText(String text)
		{
			changed = true;
			return CompletableFuture.completedFuture(new InputResult("", ""));
		}

		@Override
		public Set<HarnessEnvironment> activeEnvironments()
		{
			return EnumSet.allOf(HarnessEnvironment.class);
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
			return modLoadingFailed;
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
