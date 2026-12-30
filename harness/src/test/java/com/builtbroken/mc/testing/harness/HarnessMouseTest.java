package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.builtbroken.mc.testing.harness.thrift.HarnessService;
import com.builtbroken.mc.testing.harness.thrift.InvalidMouseButton;
import com.builtbroken.mc.testing.harness.thrift.InvalidMouseScroll;
import com.builtbroken.mc.testing.harness.thrift.MouseButtonAction;
import com.builtbroken.mc.testing.harness.thrift.MouseButtonResult;
import com.builtbroken.mc.testing.harness.thrift.MouseButtonTarget;
import com.builtbroken.mc.testing.harness.thrift.MousePosition;
import com.builtbroken.mc.testing.harness.thrift.MousePositionMismatch;
import com.builtbroken.mc.testing.harness.thrift.MouseTargetType;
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
import org.junit.jupiter.api.function.Executable;

@DisplayName("Harness mouse endpoints")
class HarnessMouseTest
{
	private static final String INTEGRATION = "integration";
	private static final String BUTTON_RANGE_MESSAGE = "Mouse button must be between 0 and 7";
	private static final String SCROLL_RANGE_MESSAGE = "Mouse scroll offsets must be finite";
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
	@DisplayName("sends horizontal and vertical scroll offsets through the environment probe")
	void scrollsMouseWheel() throws Exception
	{
		// Act
		handler.scrollMouseWheel(-0.25, 1.5);

		// Assert
		assertEquals(Arrays.asList(-0.25, 1.5), probe.scrollOffsets,
				"Both scroll offsets must reach the probe unchanged");
	}

	@Test
	@DisplayName("rejects non-finite scroll offsets as a typed error")
	void rejectsNonFiniteScrollOffsets()
	{
		// Act
		final InvalidMouseScroll thrown = thrownBy(InvalidMouseScroll.class,
				() -> handler.scrollMouseWheel(0, Double.POSITIVE_INFINITY));

		// Assert
		assertEquals(new InvalidMouseScroll().setHorizontal(0).setVertical(Double.POSITIVE_INFINITY).setReason(
				SCROLL_RANGE_MESSAGE), thrown, "The typed error must include rejected offsets and the reason");
	}

	@Test
	@DisplayName("does not delegate non-finite scroll offsets")
	void doesNotDelegateNonFiniteScrollOffsets()
	{
		// Act
		thrownBy(InvalidMouseScroll.class, () -> handler.scrollMouseWheel(Double.NaN, 0));

		// Assert
		assertTrue(probe.scrollOffsets.isEmpty(), "Invalid scroll offsets must not reach the environment probe");
	}

	@Test
	@DisplayName("sends a button press through the environment probe")
	void pressesMouseButton() throws Exception
	{
		// Act
		handler.sendMouseButtonEvent(1, MouseButtonAction.PRESS, null);

		// Assert
		assertEquals(Arrays.asList("1:PRESS"), probe.buttonEvents,
				"The endpoint must pass the button and its action to the probe");
	}

	@Test
	@DisplayName("sends a button release through the environment probe")
	void releasesMouseButton() throws Exception
	{
		// Act
		handler.sendMouseButtonEvent(0, MouseButtonAction.PRESS, null);
		handler.sendMouseButtonEvent(0, MouseButtonAction.RELEASE, null);

		// Assert
		assertEquals(Arrays.asList("0:PRESS", "0:RELEASE"), probe.buttonEvents,
				"Press and release must reach the probe in order");
	}

	@Test
	@DisplayName("returns the probe's result for a button transition")
	void returnsTransitionResult() throws Exception
	{
		// Arrange
		probe.result = new MouseButtonResult().setPosition(new MousePosition().setX(10).setY(20))
				.setTarget(new MouseButtonTarget().setType(MouseTargetType.SCREEN_ELEMENT).setIdentifier("Button"));

		// Act
		final MouseButtonResult result = handler.sendMouseButtonEvent(0, MouseButtonAction.PRESS, null);

		// Assert
		assertEquals(probe.result, result, "The sampled position and target must reach the caller unchanged");
	}

	@Test
	@DisplayName("forwards the expected position of a button press")
	void forwardsExpectedPositionForTransition() throws Exception
	{
		// Arrange
		final MousePosition expected = new MousePosition().setX(30).setY(40);

		// Act
		handler.sendMouseButtonEvent(0, MouseButtonAction.PRESS, expected);

		// Assert
		assertEquals(expected, probe.expectedPosition, "The precondition must reach the probe so it can be checked");
	}

	@Test
	@DisplayName("clicks a button through the environment probe")
	void clicksMouseButton() throws Exception
	{
		// Act
		handler.clickMouseButton(2, null);

		// Assert
		assertEquals(Arrays.asList("2:CLICK"), probe.buttonEvents, "A click must reach the probe as one operation");
	}

	@Test
	@DisplayName("returns the press result for a click")
	void returnsClickResult() throws Exception
	{
		// Arrange
		probe.result = new MouseButtonResult().setPosition(new MousePosition().setX(5).setY(6)).setCursorGrabbed(true);

		// Act
		final MouseButtonResult result = handler.clickMouseButton(0, null);

		// Assert
		assertEquals(probe.result, result, "A click must report the result of its press");
	}

	@Test
	@DisplayName("forwards the expected position of a click")
	void forwardsExpectedPositionForClick() throws Exception
	{
		// Arrange
		final MousePosition expected = new MousePosition().setX(7).setY(8);

		// Act
		handler.clickMouseButton(0, expected);

		// Assert
		assertEquals(expected, probe.expectedPosition, "The click precondition must reach the probe");
	}

	@Test
	@DisplayName("reports a position mismatch from a guarded press")
	void reportsPositionMismatch()
	{
		// Arrange
		probe.mismatch = new MousePositionMismatch().setExpected(new MousePosition().setX(1).setY(1))
				.setActual(new MousePosition().setX(9).setY(9)).setCursorGrabbed(false);

		// Act
		final MousePositionMismatch thrown = thrownBy(MousePositionMismatch.class,
				() -> handler.sendMouseButtonEvent(0, MouseButtonAction.PRESS, new MousePosition().setX(1).setY(1)));

		// Assert
		assertEquals(probe.mismatch, thrown, "The expected and actual positions must reach the caller");
	}

	@Test
	@DisplayName("reports a position mismatch from a guarded click")
	void reportsClickPositionMismatch()
	{
		// Arrange
		probe.mismatch = new MousePositionMismatch().setExpected(new MousePosition().setX(2).setY(2))
				.setActual(new MousePosition().setX(3).setY(3)).setCursorGrabbed(true);

		// Act
		final MousePositionMismatch thrown = thrownBy(MousePositionMismatch.class,
				() -> handler.clickMouseButton(0, new MousePosition().setX(2).setY(2)));

		// Assert
		assertEquals(probe.mismatch, thrown, "A click mismatch must reach the caller with the grabbed flag");
	}

	@Test
	@DisplayName("maps an unsupported button on a transition to InvalidMouseButton")
	void rejectsInvalidTransitionButton()
	{
		// Arrange
		probe.failure = new IllegalArgumentException(BUTTON_RANGE_MESSAGE);

		// Act
		final InvalidMouseButton thrown = thrownBy(InvalidMouseButton.class,
				() -> handler.sendMouseButtonEvent(9, MouseButtonAction.PRESS, null));

		// Assert
		assertEquals(new InvalidMouseButton().setButton(9).setReason(BUTTON_RANGE_MESSAGE), thrown,
				"The probe's argument error must become the typed exception with the rejected button");
	}

	@Test
	@DisplayName("maps an unsupported button on a click to InvalidMouseButton")
	void rejectsInvalidClickButton()
	{
		// Arrange
		probe.failure = new IllegalArgumentException(BUTTON_RANGE_MESSAGE);

		// Act
		final InvalidMouseButton thrown = thrownBy(InvalidMouseButton.class, () -> handler.clickMouseButton(-1, null));

		// Assert
		assertEquals(new InvalidMouseButton().setButton(-1).setReason(BUTTON_RANGE_MESSAGE), thrown,
				"A click must report an invalid button the same way as a transition");
	}

	@Test
	@Tag(INTEGRATION)
	@DisplayName("sends mouse button events over Thrift")
	void mouseButtonSurvivesAThriftRoundTrip() throws Exception
	{
		// Arrange
		probe.result = new MouseButtonResult().setPosition(new MousePosition().setX(12.5).setY(34.5))
				.setTarget(new MouseButtonTarget().setType(MouseTargetType.BLOCK).setIdentifier("minecraft:stone")
						.setBlockX(1).setBlockY(2).setBlockZ(3))
				.setCursorGrabbed(true);

		// Act
		final MouseButtonResult result = overThrift(
				client -> client.sendMouseButtonEvent(2, MouseButtonAction.PRESS, new MousePosition().setX(1).setY(2)));

		// Assert
		assertEquals(probe.result, result, "The result, including its target, must survive the Thrift wire");
	}

	@Test
	@Tag(INTEGRATION)
	@DisplayName("keeps button transitions in order over Thrift")
	void buttonTransitionsKeepTheirOrderOverThrift() throws Exception
	{
		// Act
		overThrift(client ->
		{
			client.sendMouseButtonEvent(2, MouseButtonAction.PRESS, null);
			client.sendMouseButtonEvent(2, MouseButtonAction.RELEASE, null);
			return client.clickMouseButton(1, null);
		});

		// Assert
		assertEquals(Arrays.asList("2:PRESS", "2:RELEASE", "1:CLICK"), probe.buttonEvents,
				"Button events must keep their order across the Thrift wire");
	}

	@Test
	@Tag(INTEGRATION)
	@DisplayName("clicks and reports a mismatch over Thrift")
	void clickAndMismatchSurviveAThriftRoundTrip() throws Exception
	{
		// Arrange
		final MousePosition expected = new MousePosition().setX(4).setY(5);
		probe.mismatch = new MousePositionMismatch().setExpected(expected)
				.setActual(new MousePosition().setX(8).setY(9)).setCursorGrabbed(true);

		// Act
		final MousePositionMismatch thrown = overThrift(
				client -> thrownBy(MousePositionMismatch.class, () -> client.clickMouseButton(0, expected)));

		// Assert
		assertEquals(probe.mismatch, thrown, "The mismatch positions and grabbed flag must survive the Thrift wire");
	}

	@Test
	@Tag(INTEGRATION)
	@DisplayName("reports an invalid button over Thrift")
	void invalidButtonSurvivesAThriftRoundTrip() throws Exception
	{
		// Arrange
		probe.failure = new IllegalArgumentException("bad button");

		// Act
		final InvalidMouseButton thrown = overThrift(client -> thrownBy(InvalidMouseButton.class,
				() -> client.sendMouseButtonEvent(42, MouseButtonAction.PRESS, null)));

		// Assert
		assertEquals(new InvalidMouseButton().setButton(42).setReason("bad button"), thrown,
				"The typed invalid-button error must survive the Thrift wire");
	}

	@Test
	@Tag(INTEGRATION)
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

	@Test
	@Tag(INTEGRATION)
	@DisplayName("sends scroll offsets over Thrift")
	void scrollOffsetsSurviveAThriftRoundTrip() throws Exception
	{
		// Act
		overThrift(client ->
		{
			client.scrollMouseWheel(-0.25, 1.5);
			return null;
		});

		// Assert
		assertEquals(Arrays.asList(-0.25, 1.5), probe.scrollOffsets,
				"Both scroll offsets must survive the Thrift wire");
	}

	@Test
	@Tag(INTEGRATION)
	@DisplayName("returns invalid scroll offsets as a typed error over Thrift")
	void invalidScrollOffsetsSurviveAThriftRoundTrip() throws Exception
	{
		// Act
		final InvalidMouseScroll thrown = overThrift(client -> thrownBy(InvalidMouseScroll.class,
				() -> client.scrollMouseWheel(0, Double.POSITIVE_INFINITY)));

		// Assert
		assertEquals(
				new InvalidMouseScroll().setHorizontal(0).setVertical(Double.POSITIVE_INFINITY)
						.setReason(SCROLL_RANGE_MESSAGE),
				thrown, "The typed error must preserve rejected offsets and the reason across the wire");
	}

	@Test
	@Tag(INTEGRATION)
	@DisplayName("does not delegate invalid scroll offsets received over Thrift")
	void invalidScrollOffsetsAreNotDelegatedOverAThriftRoundTrip() throws Exception
	{
		// Act
		overThrift(client ->
		{
			thrownBy(InvalidMouseScroll.class, () -> client.scrollMouseWheel(0, Double.POSITIVE_INFINITY));
			return null;
		});

		// Assert
		assertTrue(probe.scrollOffsets.isEmpty(), "Invalid wire offsets must not reach the environment probe");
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
		private MousePosition position = new MousePosition().setX(0).setY(0);
		private final List<Double> scrollOffsets = new ArrayList<>();
		private final List<String> buttonEvents = new ArrayList<>();
		private MouseButtonResult result = new MouseButtonResult().setPosition(new MousePosition().setX(0).setY(0));
		private MousePosition expectedPosition;
		private MousePositionMismatch mismatch;
		private IllegalArgumentException failure;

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
		public void scrollMouseWheel(double horizontal, double vertical)
		{
			scrollOffsets.add(horizontal);
			scrollOffsets.add(vertical);
		}

		@Override
		public MouseButtonResult sendMouseButtonEvent(int button, MouseButtonAction action, MousePosition expected)
				throws MousePositionMismatch
		{
			return record(button + ":" + action, expected);
		}

		@Override
		public MouseButtonResult clickMouseButton(int button, MousePosition expected) throws MousePositionMismatch
		{
			return record(button + ":CLICK", expected);
		}

		private MouseButtonResult record(String event, MousePosition expected) throws MousePositionMismatch
		{
			if (failure != null)
			{
				throw failure;
			}
			if (mismatch != null)
			{
				throw mismatch;
			}
			expectedPosition = expected;
			buttonEvents.add(event);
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
