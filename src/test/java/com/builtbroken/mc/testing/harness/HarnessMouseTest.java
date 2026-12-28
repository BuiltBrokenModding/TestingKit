package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.builtbroken.mc.testing.harness.thrift.HarnessService;
import com.builtbroken.mc.testing.harness.thrift.MousePosition;
import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.apache.thrift.transport.TSocket;
import org.apache.thrift.transport.TTransport;
import org.apache.thrift.transport.TTransportException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@DisplayName("Harness mouse endpoints")
class HarnessMouseTest
{
	private FakeProbe probe;
	private HarnessServiceHandler handler;

	@BeforeEach
	void setUp()
	{
		probe = new FakeProbe();
		handler = new HarnessServiceHandler(new GameLoadState(), new GamePhaseTracker(), probe);
	}

	@Test
	@DisplayName("reports the probe's cursor position")
	void reportsCurrentMousePosition() throws Exception
	{
		// Arrange
		probe.position = new MousePosition().setX(45.5).setY(87.25);

		// Act
		final MousePosition position = handler.getMousePosition();

		// Assert
		assertEquals(probe.position, position, "The endpoint must expose the current cursor position");
	}

	@Test
	@DisplayName("moves the cursor through the environment probe")
	void changesMousePosition() throws Exception
	{
		// Act
		handler.setMousePosition(45.5, 87.25);

		// Assert
		assertEquals(new MousePosition().setX(45.5).setY(87.25), probe.position,
				"The endpoint must pass both requested coordinates to the probe");
	}

	@Test
	@DisplayName("sends a button press through the environment probe")
	void pressesMouseButton() throws Exception
	{
		// Act
		handler.setMouseButton(1, true);

		// Assert
		assertEquals(Arrays.asList("1:true"), probe.buttonEvents,
				"The endpoint must pass the button and its pressed state to the probe");
	}

	@Test
	@DisplayName("sends a button release through the environment probe")
	void releasesMouseButton() throws Exception
	{
		// Act
		handler.setMouseButton(0, true);
		handler.setMouseButton(0, false);

		// Assert
		assertEquals(Arrays.asList("0:true", "0:false"), probe.buttonEvents,
				"Press and release must reach the probe in order");
	}

	@Test
	@Tag("integration")
	@DisplayName("sends mouse button events over Thrift")
	void mouseButtonSurvivesAThriftRoundTrip() throws Exception
	{
		// Arrange
		final HarnessThriftServer server = new HarnessThriftServer(0, handler, HarnessThriftTestClient.TEST_TOKEN);
		server.start();

		// Act
		try (TTransport transport = openTransport(server.getPort()))
		{
			final HarnessService.Client client = HarnessThriftTestClient.authenticated(transport,
					HarnessThriftTestClient.TEST_TOKEN);
			client.setMouseButton(2, true);
			client.setMouseButton(2, false);
		} finally
		{
			server.stop();
		}

		// Assert
		assertEquals(Arrays.asList("2:true", "2:false"), probe.buttonEvents,
				"Button events must be preserved across the Thrift wire");
	}

	@Test
	@Tag("integration")
	@DisplayName("gets and sets cursor coordinates over Thrift")
	void mousePositionSurvivesAThriftRoundTrip() throws Exception
	{
		// Arrange
		final HarnessThriftServer server = new HarnessThriftServer(0, handler, HarnessThriftTestClient.TEST_TOKEN);
		server.start();

		// Act
		final MousePosition position;
		try (TTransport transport = openTransport(server.getPort()))
		{
			final HarnessService.Client client = HarnessThriftTestClient.authenticated(transport,
					HarnessThriftTestClient.TEST_TOKEN);
			client.setMousePosition(123.5, 64.25);
			position = client.getMousePosition();
		} finally
		{
			server.stop();
		}

		// Assert
		assertEquals(new MousePosition().setX(123.5).setY(64.25), position,
				"Cursor coordinates must be preserved across the Thrift wire");
	}

	private static TTransport openTransport(int port) throws TTransportException
	{
		final TTransport transport = new TSocket(InetAddress.getLoopbackAddress().getHostAddress(), port, 5000);
		transport.open();
		return transport;
	}

	private static class FakeProbe implements EnvironmentProbe
	{
		private MousePosition position = new MousePosition().setX(0).setY(0);
		private final List<String> buttonEvents = new ArrayList<>();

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
		public MousePosition currentMousePosition()
		{
			return position;
		}

		@Override
		public void setMousePosition(double x, double y)
		{
			position = new MousePosition().setX(x).setY(y);
		}

		@Override
		public void setMouseButton(int button, boolean pressed)
		{
			buttonEvents.add(button + ":" + pressed);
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
