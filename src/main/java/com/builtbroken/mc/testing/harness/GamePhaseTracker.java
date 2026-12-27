package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.PhaseTransition;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.LongSupplier;

/**
 * Records the lifecycle phases the game goes through, with timestamps. Phases
 * arrive from Forge's loading threads and are read from the Thrift server
 * threads, so every method is synchronized.
 */
public class GamePhaseTracker
{
	private final LongSupplier clock;
	private final long jvmStartMillis;
	private final List<PhaseTransition> transitions = new ArrayList<>();
	private GamePhase latest;

	public GamePhaseTracker()
	{
		this(System::currentTimeMillis, ManagementFactory.getRuntimeMXBean().getStartTime());
	}

	/**
	 * @param clock
	 *            source of the current time in milliseconds since the Unix epoch
	 * @param jvmStartMillis
	 *            when the JVM started, in milliseconds since the Unix epoch
	 */
	GamePhaseTracker(LongSupplier clock, long jvmStartMillis)
	{
		this.clock = clock;
		this.jvmStartMillis = jvmStartMillis;
	}

	/**
	 * Records that the game entered a phase. Entering the phase it is already in is
	 * ignored, because Forge fires some events (such as registry events) many times
	 * in a row.
	 *
	 * @return true if this changed the current phase
	 */
	public synchronized boolean record(GamePhase phase)
	{
		if (phase == latest)
		{
			return false;
		}
		final long now = clock.getAsLong();
		transitions.add(new PhaseTransition(phase.name(), now, now - jvmStartMillis));
		latest = phase;
		return true;
	}

	public synchronized Optional<GamePhase> current()
	{
		return Optional.ofNullable(latest);
	}

	/**
	 * @return a copy of every phase change so far, oldest first
	 */
	public synchronized List<PhaseTransition> history()
	{
		final List<PhaseTransition> copy = new ArrayList<>(transitions.size());
		for (PhaseTransition transition : transitions)
		{
			copy.add(new PhaseTransition(transition));
		}
		return copy;
	}

	public long jvmUptimeMillis()
	{
		return clock.getAsLong() - jvmStartMillis;
	}
}
