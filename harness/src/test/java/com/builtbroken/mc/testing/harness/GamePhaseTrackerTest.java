package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.builtbroken.mc.testing.harness.thrift.PhaseTransition;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GamePhaseTrackerTest
{
	private static final long JVM_START = 1_000L;

	private AtomicLong now;
	private GamePhaseTracker tracker;

	@BeforeEach
	void setUp()
	{
		now = new AtomicLong(JVM_START);
		tracker = new GamePhaseTracker(now::get, JVM_START);
	}

	@Test
	void hasNoCurrentPhaseBeforeAnythingIsRecorded()
	{
		// Assert - nothing was recorded yet
		assertFalse(tracker.current().isPresent(), "No phase should be current before one is recorded");
	}

	@Test
	void hasEmptyHistoryBeforeAnythingIsRecorded()
	{
		// Assert - nothing was recorded yet
		assertTrue(tracker.history().isEmpty(), "History should start empty");
	}

	@Test
	void firstRecordChangesThePhase()
	{
		// Act
		final boolean changed = tracker.record(GamePhase.MOD_CONSTRUCT);

		// Assert
		assertTrue(changed, "First record must change the phase");
	}

	@Test
	void recordedTransitionNamesThePhase()
	{
		// Act
		tracker.record(GamePhase.MOD_CONSTRUCT);

		// Assert
		assertEquals("MOD_CONSTRUCT", tracker.history().get(0).getPhase(), "Transition must carry the phase name");
	}

	@Test
	void recordedTransitionHasTheWallClockTime()
	{
		// Arrange
		now.set(5_000L);

		// Act
		tracker.record(GamePhase.MOD_CONSTRUCT);

		// Assert
		assertEquals(5_000L, tracker.history().get(0).getEpochMillis(), "Transition must carry the clock time");
	}

	@Test
	void recordedTransitionHasTheOffsetFromJvmStart()
	{
		// Arrange - the phase happens 4 seconds after the JVM started
		now.set(5_000L);

		// Act
		tracker.record(GamePhase.MOD_CONSTRUCT);

		// Assert
		assertEquals(4_000L, tracker.history().get(0).getMillisSinceJvmStart(), "Offset is time since JVM start");
	}

	@Test
	void currentIsTheMostRecentlyRecordedPhase()
	{
		// Act
		tracker.record(GamePhase.MOD_CONSTRUCT);
		tracker.record(GamePhase.COMMON_SETUP);

		// Assert
		assertEquals(GamePhase.COMMON_SETUP, tracker.current().get(), "Current must be the latest phase");
	}

	@Test
	void historyIsOrderedOldestFirst()
	{
		// Act
		tracker.record(GamePhase.MOD_CONSTRUCT);
		tracker.record(GamePhase.REGISTRIES_CREATED);
		tracker.record(GamePhase.LOAD_COMPLETE);

		// Assert
		assertEquals(Arrays.asList("MOD_CONSTRUCT", "REGISTRIES_CREATED", "LOAD_COMPLETE"), phaseNames(),
				"History must list phases in the order they were recorded");
	}

	@Test
	void recordingTheCurrentPhaseAgainReportsNoChange()
	{
		// Arrange
		tracker.record(GamePhase.REGISTRY_POPULATION);

		// Act - Forge fires one registry event per registry, so repeats are expected
		final boolean changed = tracker.record(GamePhase.REGISTRY_POPULATION);

		// Assert
		assertFalse(changed, "A repeated phase is not a change");
	}

	@Test
	void recordingTheCurrentPhaseAgainAddsNoHistoryEntry()
	{
		// Arrange
		tracker.record(GamePhase.REGISTRY_POPULATION);

		// Act
		tracker.record(GamePhase.REGISTRY_POPULATION);

		// Assert
		assertEquals(1, tracker.history().size(), "A repeated phase must not be added again");
	}

	@Test
	void aPhaseCanReturnAfterAnotherOneHappened()
	{
		// Act - the main menu opens again after leaving a world
		tracker.record(GamePhase.MAIN_MENU);
		tracker.record(GamePhase.SERVER_STARTED);
		tracker.record(GamePhase.MAIN_MENU);

		// Assert
		assertEquals(3, tracker.history().size(), "A returning phase is a new change");
	}

	@Test
	void laterChangesDoNotGrowAnEarlierSnapshot()
	{
		// Arrange
		tracker.record(GamePhase.MOD_CONSTRUCT);
		final List<PhaseTransition> snapshot = tracker.history();

		// Act
		tracker.record(GamePhase.COMMON_SETUP);

		// Assert
		assertEquals(1, snapshot.size(), "Earlier snapshot must not grow");
	}

	@Test
	void editingASnapshotDoesNotAlterHistory()
	{
		// Arrange
		tracker.record(GamePhase.MOD_CONSTRUCT);

		// Act
		tracker.history().get(0).setPhase("CHANGED");

		// Assert
		assertEquals("MOD_CONSTRUCT", tracker.history().get(0).getPhase(), "Snapshots must be copies");
	}

	@Test
	void jvmUptimeIsTimeSinceJvmStart()
	{
		// Act
		now.set(7_500L);

		// Assert
		assertEquals(6_500L, tracker.jvmUptimeMillis(), "Uptime is the clock minus the JVM start time");
	}

	private List<String> phaseNames()
	{
		final List<String> names = new ArrayList<>();
		for (PhaseTransition transition : tracker.history())
		{
			names.add(transition.getPhase());
		}
		return names;
	}
}
