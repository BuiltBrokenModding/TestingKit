package com.builtbroken.mc.testing.harness;

import java.util.function.BooleanSupplier;

/**
 * Tracks whether the game has finished loading.
 * <p>
 * The game counts as fully loaded once {@link #markLoaded()} has been called
 * (Forge's load-complete event) and the optional additional check passes (for
 * example, the client's loading overlay being gone).
 */
public class GameLoadState
{
	private final BooleanSupplier additionalCheck;
	private volatile boolean loaded;

	public GameLoadState()
	{
		this(() -> true);
	}

	public GameLoadState(BooleanSupplier additionalCheck)
	{
		this.additionalCheck = additionalCheck;
	}

	public void markLoaded()
	{
		loaded = true;
	}

	public boolean isFullyLoaded()
	{
		return loaded && additionalCheck.getAsBoolean();
	}
}
