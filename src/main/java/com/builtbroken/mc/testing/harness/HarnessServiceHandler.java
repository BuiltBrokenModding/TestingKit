package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.HarnessService;

/**
 * Implements the Thrift {@link HarnessService} API on top of the game's load
 * state.
 */
public class HarnessServiceHandler implements HarnessService.Iface
{
	private final GameLoadState loadState;

	public HarnessServiceHandler(GameLoadState loadState)
	{
		this.loadState = loadState;
	}

	@Override
	public boolean isReady()
	{
		return loadState.isFullyLoaded();
	}
}
