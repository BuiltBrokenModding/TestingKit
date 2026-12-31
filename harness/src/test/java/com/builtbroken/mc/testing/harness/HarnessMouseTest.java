package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.builtbroken.mc.testing.harness.thrift.HarnessFailure;
import com.builtbroken.mc.testing.harness.thrift.HarnessService;
import com.builtbroken.mc.testing.harness.thrift.InputResult;
import com.builtbroken.mc.testing.harness.thrift.MouseButtonAction;
import com.builtbroken.mc.testing.harness.thrift.MouseButtonResult;
import com.builtbroken.mc.testing.harness.thrift.MouseButtonTarget;
import com.builtbroken.mc.testing.harness.thrift.MousePosition;
import com.builtbroken.mc.testing.harness.thrift.MouseTargetType;
import com.builtbroken.mc.testing.harness.thrift.OperationResult;
import com.builtbroken.mc.testing.harness.thrift.OperationState;
import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
		final GameLoadState loadState = new GameLoadState();
		loadState.markLoaded();
		handler = new HarnessServiceHandler(loadState, new GamePhaseTracker(), probe);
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
		final OperationResult result = handler.setMousePosition(45.5, 87.25, 0);

		// Assert
		assertEquals(
				Arrays.asList(new MousePosition().setX(45.5).setY(87.25), OperationState.SUCCEEDED, probe.position),
				Arrays.asList(probe.position, result.getState(), result.getPayload().getMousePosition()),
				"Both requested coordinates must reach the probe and the new cursor position must be returned");
	}

	@Test
	@DisplayName("sends horizontal and vertical scroll offsets through the environment probe")
	void scrollsMouseWheel() throws Exception
	{
		// Act
		final OperationResult result = handler.scrollMouseWheel(-0.25, 1.5, 0);

		// Assert
		assertEquals(
				Arrays.asList(Arrays.asList(-0.25, 1.5), OperationState.SUCCEEDED, new InputResult("before", "after")),
				Arrays.asList(probe.scrollOffsets, result.getState(), result.getPayload().getInput()),
				"Both scroll offsets must reach the probe unchanged and the input result must be returned");
	}

	@Test
	@DisplayName("rejects non-finite scroll offsets as a typed error")
	void rejectsNonFiniteScrollOffsets()
	{
		// Act
		final HarnessFailure thrown = thrownBy(HarnessFailure.class,
				() -> handler.scrollMouseWheel(0, Double.POSITIVE_INFINITY, 0));

		// Assert
		assertEquals(infiniteScrollFailure(), thrown, "The typed error must include rejected offsets and the reason");
	}

	@Test
	@DisplayName("does not delegate non-finite scroll offsets")
	void doesNotDelegateNonFiniteScrollOffsets()
	{
		// Act
		final HarnessFailure thrown = thrownBy(HarnessFailure.class, () -> handler.scrollMouseWheel(Double.NaN, 0, 0));

		// Assert
		assertEquals(Arrays.asList(harnessConstants.ERROR_INPUT_INVALID_SCROLL, Collections.emptyList()),
				Arrays.asList(thrown.getError().getKey(), probe.scrollOffsets),
				"Invalid scroll offsets must be refused and not reach the environment probe");
	}

	@Test
	@DisplayName("sends a button press through the environment probe")
	void pressesMouseButton() throws Exception
	{
		// Act
		handler.sendMouseButtonEvent(1, MouseButtonAction.PRESS, null, 0);

		// Assert
		assertEquals(Arrays.asList("1:PRESS"), probe.buttonEvents,
				"The endpoint must pass the button and its action to the probe");
	}

	@Test
	@DisplayName("sends a button release through the environment probe")
	void releasesMouseButton() throws Exception
	{
		// Act
		handler.sendMouseButtonEvent(0, MouseButtonAction.PRESS, null, 0);
		handler.sendMouseButtonEvent(0, MouseButtonAction.RELEASE, null, 0);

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
		final OperationResult result = handler.sendMouseButtonEvent(0, MouseButtonAction.PRESS, null, 0);

		// Assert
		assertEquals(probe.result, result.getPayload().getMouseButton(),
				"The sampled position and target must reach the caller unchanged");
	}

	@Test
	@DisplayName("forwards the expected position of a button press")
	void forwardsExpectedPositionForTransition() throws Exception
	{
		// Arrange
		final MousePosition expected = new MousePosition().setX(30).setY(40);

		// Act
		handler.sendMouseButtonEvent(0, MouseButtonAction.PRESS, expected, 0);

		// Assert
		assertEquals(expected, probe.expectedPosition, "The precondition must reach the probe so it can be checked");
	}

	@Test
	@DisplayName("clicks a button through the environment probe")
	void clicksMouseButton() throws Exception
	{
		// Act
		handler.clickMouseButton(2, null, 0);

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
		final OperationResult result = handler.clickMouseButton(0, null, 0);

		// Assert
		assertEquals(probe.result, result.getPayload().getMouseButton(), "A click must report the result of its press");
	}

	@Test
	@DisplayName("forwards the expected position of a click")
	void forwardsExpectedPositionForClick() throws Exception
	{
		// Arrange
		final MousePosition expected = new MousePosition().setX(7).setY(8);

		// Act
		handler.clickMouseButton(0, expected, 0);

		// Assert
		assertEquals(expected, probe.expectedPosition, "The click precondition must reach the probe");
	}

	@Test
	@DisplayName("reports a position mismatch from a guarded press")
	void reportsPositionMismatch() throws Exception
	{
		// Arrange
		probe.asyncFailure = mismatch("1.0", "9.0", false);

		// Act
		final OperationResult result = handler.sendMouseButtonEvent(0, MouseButtonAction.PRESS,
				new MousePosition().setX(1).setY(1), 0);

		// Assert
		assertFailed(probe.asyncFailure, result, "The expected and actual positions must reach the caller");
	}

	@Test
	@DisplayName("reports a position mismatch from a guarded click")
	void reportsClickPositionMismatch() throws Exception
	{
		// Arrange
		probe.asyncFailure = mismatch("2.0", "3.0", true);

		// Act
		final OperationResult result = handler.clickMouseButton(0, new MousePosition().setX(2).setY(2), 0);

		// Assert
		assertFailed(probe.asyncFailure, result, "A click mismatch must reach the caller with the grabbed flag");
	}

	@Test
	@DisplayName("maps an unsupported button on a transition to the invalid button error")
	void rejectsInvalidTransitionButton()
	{
		// Arrange
		probe.failure = invalidButton(BUTTON_RANGE_MESSAGE, "9");

		// Act
		final HarnessFailure thrown = thrownBy(HarnessFailure.class,
				() -> handler.sendMouseButtonEvent(9, MouseButtonAction.PRESS, null, 0));

		// Assert
		assertEquals(new HarnessFailure(EndpointRegistry.SEND_MOUSE_BUTTON_EVENT, probe.failure.getError()), thrown,
				"The probe's refusal must become the typed exception with the rejected button");
	}

	@Test
	@DisplayName("maps an unsupported button on a click to the invalid button error")
	void rejectsInvalidClickButton()
	{
		// Arrange
		probe.failure = invalidButton(BUTTON_RANGE_MESSAGE, "-1");

		// Act
		final HarnessFailure thrown = thrownBy(HarnessFailure.class, () -> handler.clickMouseButton(-1, null, 0));

		// Assert
		assertEquals(new HarnessFailure(EndpointRegistry.CLICK_MOUSE_BUTTON, probe.failure.getError()), thrown,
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
		final OperationResult result = overThrift(client -> client.sendMouseButtonEvent(2, MouseButtonAction.PRESS,
				new MousePosition().setX(1).setY(2), 1000));

		// Assert
		assertEquals(probe.result, result.getPayload().getMouseButton(),
				"The result, including its target, must survive the Thrift wire");
	}

	@Test
	@Tag(INTEGRATION)
	@DisplayName("keeps button transitions in order over Thrift")
	void buttonTransitionsKeepTheirOrderOverThrift() throws Exception
	{
		// Act
		overThrift(client ->
		{
			client.sendMouseButtonEvent(2, MouseButtonAction.PRESS, null, 1000);
			client.sendMouseButtonEvent(2, MouseButtonAction.RELEASE, null, 1000);
			return client.clickMouseButton(1, null, 1000);
		});

		// Assert
		assertEquals(Arrays.asList("2:PRESS", "2:RELEASE", "1:CLICK"), probe.buttonEvents,
				"Button events must keep their order across the Thrift wire");
	}

	@Test
	@Tag(INTEGRATION)
	@DisplayName("clicks and reports a mismatch over Thrift")
	// False positive: the expected position is read by the client call lambda.
	@SuppressWarnings("PMD.DataflowAnomalyAnalysis")
	void clickAndMismatchSurviveAThriftRoundTrip() throws Exception
	{
		// Arrange
		final MousePosition expected = new MousePosition().setX(4).setY(5);
		probe.asyncFailure = mismatch("4.0", "8.0", true);

		// Act
		final OperationResult result = overThrift(client -> client.clickMouseButton(0, expected, 1000));

		// Assert
		assertFailed(probe.asyncFailure, result,
				"The mismatch positions and grabbed flag must survive the Thrift wire");
	}

	@Test
	@Tag(INTEGRATION)
	@DisplayName("reports an invalid button over Thrift")
	void invalidButtonSurvivesAThriftRoundTrip() throws Exception
	{
		// Arrange
		probe.failure = invalidButton("bad button", "42");

		// Act
		final HarnessFailure thrown = overThrift(client -> thrownBy(HarnessFailure.class,
				() -> client.sendMouseButtonEvent(42, MouseButtonAction.PRESS, null, 1000)));

		// Assert
		assertEquals(new HarnessFailure(EndpointRegistry.SEND_MOUSE_BUTTON_EVENT, probe.failure.getError()), thrown,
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
			client.setMousePosition(123.5, 64.25, 1000);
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
			client.scrollMouseWheel(-0.25, 1.5, 1000);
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
		final HarnessFailure thrown = overThrift(client -> thrownBy(HarnessFailure.class,
				() -> client.scrollMouseWheel(0, Double.POSITIVE_INFINITY, 1000)));

		// Assert
		assertEquals(infiniteScrollFailure(), thrown,
				"The typed error must preserve rejected offsets and the reason across the wire");
	}

	@Test
	@Tag(INTEGRATION)
	@DisplayName("does not delegate invalid scroll offsets received over Thrift")
	void invalidScrollOffsetsAreNotDelegatedOverAThriftRoundTrip() throws Exception
	{
		// Act
		final HarnessFailure thrown = overThrift(client -> thrownBy(HarnessFailure.class,
				() -> client.scrollMouseWheel(0, Double.POSITIVE_INFINITY, 1000)));

		// Assert
		assertEquals(Arrays.asList(harnessConstants.ERROR_INPUT_INVALID_SCROLL, Collections.emptyList()),
				Arrays.asList(thrown.getError().getKey(), probe.scrollOffsets),
				"Invalid wire offsets must be refused and not reach the environment probe");
	}

	private static <T extends Exception> T thrownBy(Class<T> type, Executable call)
	{
		return assertThrows(type, call, "The call must fail with " + type.getSimpleName());
	}

	private static void assertFailed(HarnessRefusal expected, OperationResult result, String message)
	{
		assertEquals(Arrays.asList(OperationState.FAILED, expected.getError()),
				Arrays.asList(result.getState(), result.getError()), message);
	}

	private static HarnessFailure infiniteScrollFailure()
	{
		final Map<String, String> details = new HashMap<>();
		details.put("horizontal", "0.0");
		details.put("vertical", "Infinity");
		return new HarnessFailure(EndpointRegistry.SCROLL_MOUSE_WHEEL,
				HarnessErrors.error(harnessConstants.ERROR_INPUT_INVALID_SCROLL, SCROLL_RANGE_MESSAGE, details));
	}

	private static HarnessRefusal invalidButton(String reason, String button)
	{
		return HarnessErrors.refusal(harnessConstants.ERROR_INPUT_INVALID_BUTTON, reason, "button", button);
	}

	/** A refused press, with the same value on both axes of each position. */
	private static HarnessRefusal mismatch(String expected, String actual, boolean cursorGrabbed)
	{
		return HarnessErrors.refusal(harnessConstants.ERROR_INPUT_POSITION_MISMATCH, null, "expectedX", expected,
				"expectedY", expected, "actualX", actual, "actualY", actual, "cursorGrabbed",
				String.valueOf(cursorGrabbed));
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
		public MousePosition currentMousePosition()
		{
			return position;
		}

		@Override
		public CompletableFuture<MousePosition> setMousePosition(double x, double y)
		{
			position = new MousePosition().setX(x).setY(y);
			return CompletableFuture.completedFuture(position);
		}

		@Override
		public CompletableFuture<InputResult> scrollMouseWheel(double horizontal, double vertical)
		{
			scrollOffsets.add(horizontal);
			scrollOffsets.add(vertical);
			return CompletableFuture.completedFuture(new InputResult("before", "after"));
		}

		@Override
		public CompletableFuture<MouseButtonResult> sendMouseButtonEvent(int button, MouseButtonAction action,
				MousePosition expected)
		{
			return record(button + ":" + action, expected);
		}

		@Override
		public CompletableFuture<MouseButtonResult> clickMouseButton(int button, MousePosition expected)
		{
			return record(button + ":CLICK", expected);
		}

		private CompletableFuture<MouseButtonResult> record(String event, MousePosition expected)
		{
			if (failure != null)
			{
				throw failure;
			}
			final CompletableFuture<MouseButtonResult> reply = new CompletableFuture<>();
			if (asyncFailure != null)
			{
				reply.completeExceptionally(asyncFailure);
				return reply;
			}
			expectedPosition = expected;
			buttonEvents.add(event);
			reply.complete(result);
			return reply;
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
