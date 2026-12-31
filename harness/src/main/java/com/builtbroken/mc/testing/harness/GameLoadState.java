package com.builtbroken.mc.testing.harness;

import java.util.function.BooleanSupplier;

/**
 * Tracks whether the game has finished loading.
 * <p>
 * The game counts as fully loaded once {@link #markLoaded()} has been called
 * (Forge's load-complete event) and the optional additional check passes (for
 * example, the client's loading overlay being gone).
 * <p>
 * It also tracks whether the game, or the current server, is shutting down.
 */
public class GameLoadState
{
	private final BooleanSupplier additionalCheck;
	private final BooleanSupplier shutdownCheck;
	private volatile boolean loaded;
	private volatile boolean stopping;
	private volatile boolean serverStopping;

	public GameLoadState()
	{
		this(() -> true);
	}

	public GameLoadState(BooleanSupplier additionalCheck)
	{
		this(additionalCheck, () -> false);
	}

	public GameLoadState(BooleanSupplier additionalCheck, BooleanSupplier shutdownCheck)
	{
		this.additionalCheck = additionalCheck;
		this.shutdownCheck = shutdownCheck;
	}

	public void markStopping()
	{
		stopping = true;
	}

	public boolean isStopping()
	{
		return stopping || shutdownCheck.getAsBoolean();
	}

	public void markServerStopping()
	{
		serverStopping = true;
	}

	public void markServerStopped()
	{
		serverStopping = false;
	}

	public boolean isServerStopping()
	{
		return serverStopping;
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
