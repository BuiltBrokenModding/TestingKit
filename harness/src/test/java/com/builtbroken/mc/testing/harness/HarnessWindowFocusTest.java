package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.builtbroken.mc.testing.harness.thrift.HarnessService;
import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import com.builtbroken.mc.testing.harness.thrift.WindowFocusState;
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

@DisplayName("Harness window focus endpoints")
class HarnessWindowFocusTest
{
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
	@DisplayName("reports the probe's focus state")
	void reportsFocusState() throws Exception
	{
		// Arrange
		probe.state = new WindowFocusState().setFocused(true).setOverridden(true).setOsFocused(false);

		// Act
		final WindowFocusState state = handler.getWindowFocus();

		// Assert
		assertEquals(probe.state, state, "The endpoint must expose the probe's focus state unchanged");
	}

	@Test
	@DisplayName("passes a faked focus value to the probe")
	void forwardsFocusValue() throws Exception
	{
		// Act
		handler.setWindowFocus(true, 0);
		handler.setWindowFocus(false, 0);

		// Assert
		assertEquals(Arrays.asList("set:true", "set:false"), probe.calls,
				"Each requested focus value must reach the probe in order");
	}

	@Test
	@DisplayName("returns the state the probe reports after faking focus")
	void returnsStateAfterSet() throws Exception
	{
		// Act
		final WindowFocusState state = handler.setWindowFocus(true, 0).getPayload().getWindowFocus();

		// Assert
		assertEquals(new WindowFocusState().setFocused(true).setOverridden(true).setOsFocused(false), state,
				"The caller must see the focus the game now has");
	}

	@Test
	@DisplayName("clears the fake through the probe")
	void clearsFocusOverride() throws Exception
	{
		// Act
		handler.clearWindowFocus(0);

		// Assert
		assertEquals(Arrays.asList("clear"), probe.calls, "Clearing must reach the probe");
	}

	@Test
	@DisplayName("returns the state the probe reports after clearing the fake")
	void returnsStateAfterClear() throws Exception
	{
		// Act
		final WindowFocusState state = handler.clearWindowFocus(0).getPayload().getWindowFocus();

		// Assert
		assertEquals(new WindowFocusState().setFocused(false).setOverridden(false).setOsFocused(false), state,
				"The caller must see the state after the fake was removed");
	}

	@Test
	@Tag("integration")
	@DisplayName("sets, reads and clears focus over Thrift")
	void focusSurvivesAThriftRoundTrip() throws Exception
	{
		// Arrange
		final HarnessThriftServer server = new HarnessThriftServer(0, handler, HarnessThriftTestClient.TEST_TOKEN);
		server.start();

		// Act
		final List<WindowFocusState> states;
		try (TTransport transport = openTransport(server.getPort()))
		{
			final HarnessService.Client client = HarnessThriftTestClient.authenticated(transport,
					HarnessThriftTestClient.TEST_TOKEN);
			states = Arrays.asList(client.setWindowFocus(true, 1000).getPayload().getWindowFocus(),
					client.getWindowFocus(), client.clearWindowFocus(1000).getPayload().getWindowFocus());
		} finally
		{
			server.stop();
		}

		// Assert
		assertEquals(
				Arrays.asList(new WindowFocusState().setFocused(true).setOverridden(true).setOsFocused(false),
						new WindowFocusState().setFocused(true).setOverridden(true).setOsFocused(false),
						new WindowFocusState().setFocused(false).setOverridden(false).setOsFocused(false)),
				states, "Focus state must be preserved across the Thrift wire");
	}

	private static TTransport openTransport(int port) throws TTransportException
	{
		final TTransport transport = new TSocket(InetAddress.getLoopbackAddress().getHostAddress(), port, 5000);
		transport.open();
		return transport;
	}

	private static class FakeProbe implements EnvironmentProbe
	{
		private WindowFocusState state = new WindowFocusState().setFocused(false).setOverridden(false)
				.setOsFocused(false);
		private final List<String> calls = new ArrayList<>();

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
		public WindowFocusState windowFocus()
		{
			return state;
		}

		@Override
		public CompletableFuture<WindowFocusState> setWindowFocus(boolean focused)
		{
			calls.add("set:" + focused);
			state = new WindowFocusState().setFocused(focused).setOverridden(true).setOsFocused(false);
			return CompletableFuture.completedFuture(state);
		}

		@Override
		public CompletableFuture<WindowFocusState> clearWindowFocus()
		{
			calls.add("clear");
			state = new WindowFocusState().setFocused(false).setOverridden(false).setOsFocused(false);
			return CompletableFuture.completedFuture(state);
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
