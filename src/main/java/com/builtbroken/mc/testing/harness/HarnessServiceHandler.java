package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.GameStatus;
import com.builtbroken.mc.testing.harness.thrift.HarnessService;

/**
 * Implementation of the {@link HarnessService} Thrift API.
 */
public class HarnessServiceHandler implements HarnessService.Iface
{
	/** Phase reported before the harness has recorded any. */
	static final String UNKNOWN_PHASE = "UNKNOWN";

	private final GameLoadState loadState;
	private final GamePhaseTracker phaseTracker;
	private final EnvironmentProbe probe;

	public HarnessServiceHandler(GameLoadState loadState)
	{
		this(loadState, new GamePhaseTracker(), EnvironmentProbe.NONE);
	}

	public HarnessServiceHandler(GameLoadState loadState, GamePhaseTracker phaseTracker, EnvironmentProbe probe)
	{
		this.loadState = loadState;
		this.phaseTracker = phaseTracker;
		this.probe = probe;
	}

	@Override
	public boolean isReady()
	{
		return loadState.isFullyLoaded();
	}

	@Override
	public GameStatus getStatus()
	{
		final GameStatus status = new GameStatus();
		status.setReady(isReady());
		status.setPhase(phaseTracker.current().map(GamePhase::name).orElse(UNKNOWN_PHASE));
		status.setSide(probe.side());
		status.setJvmUptimeMillis(phaseTracker.jvmUptimeMillis());
		status.setPhases(phaseTracker.history());
		status.setStartupMessages(probe.startupMessages());
		status.setScreen(probe.currentScreen());
		status.setLoadingFailed(probe.loadingFailed());
		status.setLoadingWarnings(probe.loadingWarnings());
		return status;
	}
}
