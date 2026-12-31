package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.builtbroken.mc.testing.harness.thrift.HarnessFailure;
import com.builtbroken.mc.testing.harness.thrift.HarnessService;
import com.builtbroken.mc.testing.harness.thrift.InputResult;
import com.builtbroken.mc.testing.harness.thrift.KeyAction;
import com.builtbroken.mc.testing.harness.thrift.OperationResult;
import com.builtbroken.mc.testing.harness.thrift.OperationState;
import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import org.apache.thrift.transport.TSocket;
import org.apache.thrift.transport.TTransport;
import org.apache.thrift.transport.TTransportException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

@DisplayName("Harness keyboard endpoints")
class HarnessKeyboardTest
{
	private static final String INTEGRATION = "integration";
	private static final String KEY_RANGE_MESSAGE = "Key must be between 0 and 348";
	private static final int KEY_E = 69;
	private static final int MOD_SHIFT = 1;

	private FakeProbe probe;
	private HarnessServiceHandler handler;

	@BeforeEach
	void setUp()
	{
		probe = new FakeProbe();
		final GameLoadState loadState = new GameLoadState();
		loadState.markLoaded();
		handler = new HarnessServiceHandler(loadState, new GamePhaseTracker(), probe);
	}

	@Test
	@DisplayName("sends a key press through the environment probe")
	void pressesKey() throws Exception
	{
		// Act
		final OperationResult result = handler.sendKeyEvent(KEY_E, KeyAction.PRESS, MOD_SHIFT, 0);

		// Assert
		assertInput(Arrays.asList("69:PRESS:1"), result,
				"The endpoint must pass the key, its action and the modifiers to the probe");
	}

	@Test
	@DisplayName("sends key transitions in order")
	void keepsTransitionOrder() throws Exception
	{
		// Act
		handler.sendKeyEvent(KEY_E, KeyAction.PRESS, 0, 0);
		handler.sendKeyEvent(KEY_E, KeyAction.RELEASE, 0, 0);

		// Assert
		assertEquals(Arrays.asList("69:PRESS:0", "69:RELEASE:0"), probe.events,
				"Press and release must reach the probe in order");
	}

	@Test
	@DisplayName("clicks a key through the environment probe")
	void clicksKey() throws Exception
	{
		// Act
		final OperationResult result = handler.clickKey(KEY_E, MOD_SHIFT, 0);

		// Assert
		assertInput(Arrays.asList("69:CLICK:1"), result, "A click must reach the probe as one operation");
	}

	@Test
	@DisplayName("types text through the environment probe")
	void typesText() throws Exception
	{
		// Act
		final OperationResult result = handler.typeText("/help", 0);

		// Assert
		assertInput(Arrays.asList("TYPE:/help"), result, "The text must reach the probe unchanged");
	}

	@Test
	@DisplayName("reports typing that failed on the client as a failed operation")
	void reportsFailedTyping() throws Exception
	{
		// Arrange
		probe.asyncFailure = HarnessErrors.refusal(harnessConstants.ERROR_INPUT_NO_TARGET, "No screen is open");

		// Act
		final OperationResult result = handler.typeText("text", 1000);

		// Assert
		assertEquals(Arrays.asList(OperationState.FAILED, probe.asyncFailure.getError()),
				Arrays.asList(result.getState(), result.getError()), "The failure must be reported with its error");
	}

	@Test
	@DisplayName("maps invalid key input on a transition to the invalid key error")
	void rejectsInvalidTransition()
	{
		// Arrange
		probe.failure = HarnessErrors.refusal(harnessConstants.ERROR_INPUT_INVALID_KEY, KEY_RANGE_MESSAGE, "key", "-1");

		// Act
		final HarnessFailure thrown = thrownBy(HarnessFailure.class,
				() -> handler.sendKeyEvent(-1, KeyAction.PRESS, 0, 0));

		// Assert
		assertEquals(new HarnessFailure(EndpointRegistry.SEND_KEY_EVENT, probe.failure.getError()), thrown,
				"The probe's refusal must become the typed exception with its reason");
	}

	@Test
	@DisplayName("maps invalid key input on a click to the invalid key error")
	void rejectsInvalidClick()
	{
		// Arrange
		probe.failure = HarnessErrors.refusal(harnessConstants.ERROR_INPUT_INVALID_KEY, KEY_RANGE_MESSAGE, "key",
				"999");

		// Act
		final HarnessFailure thrown = thrownBy(HarnessFailure.class, () -> handler.clickKey(999, 0, 0));

		// Assert
		assertEquals(new HarnessFailure(EndpointRegistry.CLICK_KEY, probe.failure.getError()), thrown,
				"A click must report invalid input the same way as a transition");
	}

	@Test
	@DisplayName("maps invalid text to the invalid request error")
	void rejectsInvalidText()
	{
		// Arrange
		probe.failure = HarnessErrors.refusal(harnessConstants.ERROR_REQUEST_INVALID, "Text must not be empty");

		// Act
		final HarnessFailure thrown = thrownBy(HarnessFailure.class, () -> handler.typeText("", 0));

		// Assert
		assertEquals(new HarnessFailure(EndpointRegistry.TYPE_TEXT, probe.failure.getError()), thrown,
				"Typing must report invalid text with the typed exception");
	}

	@Test
	@Tag(INTEGRATION)
	@DisplayName("keeps key events in order over Thrift")
	void keyEventsKeepTheirOrderOverThrift() throws Exception
	{
		// Act
		overThrift(client ->
		{
			client.sendKeyEvent(KEY_E, KeyAction.PRESS, MOD_SHIFT, 1000);
			client.sendKeyEvent(KEY_E, KeyAction.RELEASE, MOD_SHIFT, 1000);
			client.clickKey(256, 0, 1000);
			client.typeText("h\u00E9llo \uD83D\uDE00", 1000);
			return null;
		});

		// Assert
		assertEquals(Arrays.asList("69:PRESS:1", "69:RELEASE:1", "256:CLICK:0", "TYPE:h\u00E9llo \uD83D\uDE00"),
				probe.events, "Key events and non-ASCII text must keep their order and content across the wire");
	}

	@Test
	@Tag(INTEGRATION)
	@DisplayName("reports invalid keyboard input over Thrift")
	void invalidInputSurvivesAThriftRoundTrip() throws Exception
	{
		// Arrange
		probe.failure = HarnessErrors.refusal(harnessConstants.ERROR_INPUT_INVALID_KEY, "bad key", "key", "42000");

		// Act
		final HarnessFailure thrown = overThrift(
				client -> thrownBy(HarnessFailure.class, () -> client.sendKeyEvent(42000, KeyAction.PRESS, 0, 1000)));

		// Assert
		assertEquals(new HarnessFailure(EndpointRegistry.SEND_KEY_EVENT, probe.failure.getError()), thrown,
				"The typed invalid-input error must survive the Thrift wire");
	}

	private void assertInput(List<String> events, OperationResult result, String message)
	{
		assertEquals(Arrays.asList(events, OperationState.SUCCEEDED, new InputResult("before", "after")),
				Arrays.asList(probe.events, result.getState(), result.getPayload().getInput()), message);
	}

	private static <T extends Exception> T thrownBy(Class<T> type, Executable call)
	{
		return assertThrows(type, call, "The call must fail with " + type.getSimpleName());
	}

	/** Runs the call against an authenticated client of a started test server. */
	private <T> T overThrift(ThriftCall<T> call) throws Exception
	{
		final HarnessThriftServer server = new HarnessThriftServer(0, handler, HarnessThriftTestClient.TEST_TOKEN);
		server.start();
		try (TTransport transport = openTransport(server.getPort()))
		{
			return call.run(HarnessThriftTestClient.authenticated(transport, HarnessThriftTestClient.TEST_TOKEN));
		} finally
		{
			server.stop();
		}
	}

	@FunctionalInterface
	private interface ThriftCall<T>
	{
		T run(HarnessService.Client client) throws Exception;
	}

	private static TTransport openTransport(int port) throws TTransportException
	{
		final TTransport transport = new TSocket(InetAddress.getLoopbackAddress().getHostAddress(), port, 5000);
		transport.open();
		return transport;
	}

	private static class FakeProbe implements EnvironmentProbe
	{
		private final List<String> events = new ArrayList<>();
		private HarnessRefusal failure;
		private HarnessRefusal asyncFailure;

		@Override
		public Set<HarnessEnvironment> activeEnvironments()
		{
			return EnumSet.of(HarnessEnvironment.CLIENT);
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
		public CompletableFuture<InputResult> sendKeyEvent(int key, KeyAction action, int modifiers)
		{
			return record(key + ":" + action + ":" + modifiers);
		}

		@Override
		public CompletableFuture<InputResult> clickKey(int key, int modifiers)
		{
			return record(key + ":CLICK:" + modifiers);
		}

		@Override
		public CompletableFuture<InputResult> typeText(String text)
		{
			return record("TYPE:" + text);
		}

		private CompletableFuture<InputResult> record(String event)
		{
			if (failure != null)
			{
				throw failure;
			}
			final CompletableFuture<InputResult> result = new CompletableFuture<>();
			if (asyncFailure != null)
			{
				result.completeExceptionally(asyncFailure);
				return result;
			}
			events.add(event);
			result.complete(new InputResult("before", "after"));
			return result;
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
