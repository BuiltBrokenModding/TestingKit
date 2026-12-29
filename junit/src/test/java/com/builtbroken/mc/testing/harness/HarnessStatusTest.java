package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.builtbroken.mc.testing.harness.thrift.GameStatus;
import com.builtbroken.mc.testing.harness.thrift.PhaseTransition;
import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import org.apache.thrift.TException;
import org.apache.thrift.transport.TSocket;
import org.apache.thrift.transport.TTransport;
import org.apache.thrift.transport.TTransportException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@DisplayName("Harness status")
class HarnessStatusTest
{
	private static final long JVM_START = 1_000L;
	private static final String LOADING_MODS = "Loading mods";

	private GameLoadState loadState;
	private AtomicLong now;
	private GamePhaseTracker tracker;
	private FakeProbe probe;
	private HarnessServiceHandler handler;

	@BeforeEach
	void setUp()
	{
		loadState = new GameLoadState();
		now = new AtomicLong(JVM_START);
		tracker = new GamePhaseTracker(now::get, JVM_START);
		probe = new FakeProbe();
		handler = new HarnessServiceHandler(loadState, tracker, probe);
	}

	@Test
	void statusIsNotReadyWhileGameIsLoading() throws TException
	{
		// Act
		final GameStatus status = handler.getStatus();

		// Assert
		assertFalse(status.isReady(), "Status must not be ready while loading");
	}

	@Test
	void statusIsReadyOnceGameIsFullyLoaded() throws TException
	{
		// Arrange
		loadState.markLoaded();

		// Act
		final GameStatus status = handler.getStatus();

		// Assert
		assertTrue(status.isReady(), "Status must be ready once loaded");
	}

	@Test
	void statusReportsTheLatestPhase() throws TException
	{
		// Arrange
		tracker.record(GamePhase.MOD_CONSTRUCT);
		tracker.record(GamePhase.COMMON_SETUP);

		// Act
		final GameStatus status = handler.getStatus();

		// Assert
		assertEquals("COMMON_SETUP", status.getPhase(), "Phase must be the latest one recorded");
	}

	@Test
	void statusReportsUnknownPhaseWhenNothingWasRecorded() throws TException
	{
		// Act
		final GameStatus status = handler.getStatus();

		// Assert
		assertEquals("UNKNOWN", status.getPhase(), "Phase must be UNKNOWN before any is recorded");
	}

	@Test
	void statusTimelineListsThePhasesOldestFirst() throws TException
	{
		// Arrange
		tracker.record(GamePhase.MOD_CONSTRUCT);
		tracker.record(GamePhase.LOAD_COMPLETE);

		// Act
		final GameStatus status = handler.getStatus();

		// Assert
		assertEquals(Arrays.asList("MOD_CONSTRUCT", "LOAD_COMPLETE"), phaseNames(status),
				"Timeline must list the recorded phases");
	}

	@Test
	void statusTimelineShowsTimeSinceJvmStart() throws TException
	{
		// Arrange
		now.set(3_000L);
		tracker.record(GamePhase.MOD_CONSTRUCT);
		now.set(4_000L);
		tracker.record(GamePhase.LOAD_COMPLETE);

		// Act
		final GameStatus status = handler.getStatus();

		// Assert
		assertEquals(Arrays.asList(2_000L, 3_000L), offsets(status), "Timeline must show how long boot took");
	}

	@Test
	void statusReportsJvmUptime() throws TException
	{
		// Arrange
		now.set(9_000L);

		// Act
		final GameStatus status = handler.getStatus();

		// Assert
		assertEquals(8_000L, status.getJvmUptimeMillis(), "Uptime is the clock minus the JVM start time");
	}

	@Test
	void statusReportsTheSide() throws TException
	{
		// Arrange
		probe.sideName = "DEDICATED_SERVER";

		// Act
		final GameStatus status = handler.getStatus();

		// Assert
		assertEquals("DEDICATED_SERVER", status.getSide(), "Side must come from the environment");
	}

	@Test
	void statusReportsALoadingFailure() throws TException
	{
		// Arrange
		probe.failed = true;

		// Act
		final GameStatus status = handler.getStatus();

		// Assert
		assertTrue(status.isLoadingFailed(), "Failure must come from the environment");
	}

	@Test
	void statusReportsTheLoadingWarningCount() throws TException
	{
		// Arrange
		probe.warnings = 3;

		// Act
		final GameStatus status = handler.getStatus();

		// Assert
		assertEquals(3, status.getLoadingWarnings(), "Warning count must come from the environment");
	}

	@Test
	void statusPassesOnTheStartupMessagesInOrder() throws TException
	{
		// Arrange
		probe.messages = Arrays.asList(new StartupMessage(LOADING_MODS, 900L),
				new StartupMessage("Creating registries", 400L));

		// Act
		final GameStatus status = handler.getStatus();

		// Assert
		assertEquals(probe.messages, status.getStartupMessages(), "Messages must be passed on unchanged");
	}

	@Test
	@DisplayName("keeps screen identity out of game status")
	void statusDoesNotContainScreenIdentity()
	{
		// Assert
		assertNull(GameStatus._Fields.findByName("screen"),
				"Screen identity must be reported by the screen endpoint, not game status");
	}

	@Test
	@DisplayName("keeps screen elements out of game status")
	void statusDoesNotContainScreenElements()
	{
		// Assert
		assertNull(GameStatus._Fields.findByName("elements"),
				"Screen elements must be reported by the screen endpoint, not game status");
	}

	@Test
	@Tag("integration")
	@DisplayName("preserves status over the Thrift wire")
	void statusSurvivesARoundTripOverTheWire() throws Exception
	{
		// Arrange
		now.set(2_000L);
		tracker.record(GamePhase.MOD_CONSTRUCT);
		probe.sideName = "DEDICATED_SERVER";
		probe.messages = Collections.singletonList(new StartupMessage(LOADING_MODS, 10L));
		final HarnessThriftServer server = new HarnessThriftServer(0, handler, HarnessThriftTestClient.TEST_TOKEN);
		server.start();

		// Act
		final GameStatus status;
		try (TTransport transport = openTransport(server.getPort()))
		{
			status = HarnessThriftTestClient.authenticated(transport, HarnessThriftTestClient.TEST_TOKEN).getStatus();
		} finally
		{
			server.stop();
		}

		// Assert
		assertEquals(handler.getStatus().setJvmUptimeMillis(status.getJvmUptimeMillis()), status,
				"Status received over the wire must equal the one built by the handler");
	}

	private static List<String> phaseNames(GameStatus status)
	{
		final List<String> names = new ArrayList<>();
		for (PhaseTransition transition : status.getPhases())
		{
			names.add(transition.getPhase());
		}
		return names;
	}

	private static List<Long> offsets(GameStatus status)
	{
		final List<Long> offsets = new ArrayList<>();
		for (PhaseTransition transition : status.getPhases())
		{
			offsets.add(transition.getMillisSinceJvmStart());
		}
		return offsets;
	}

	private static TTransport openTransport(int port) throws TTransportException
	{
		final TTransport transport = new TSocket(InetAddress.getLoopbackAddress().getHostAddress(), port, 5000);
		transport.open();
		return transport;
	}

	private static class FakeProbe implements EnvironmentProbe
	{
		private String sideName = "CLIENT";
		private boolean failed;
		private int warnings;
		private List<StartupMessage> messages = Collections.emptyList();

		@Override
		public Set<HarnessEnvironment> activeEnvironments()
		{
			return EnumSet.of(HarnessEnvironment.CLIENT);
		}

		@Override
		public String side()
		{
			return sideName;
		}

		@Override
		public String currentScreen()
		{
			return "";
		}

		@Override
		public boolean loadingFailed()
		{
			return failed;
		}

		@Override
		public int loadingWarnings()
		{
			return warnings;
		}

		@Override
		public List<StartupMessage> startupMessages()
		{
			return messages;
		}
	}
}
