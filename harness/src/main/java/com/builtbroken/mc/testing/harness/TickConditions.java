package com.builtbroken.mc.testing.harness;

import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;

/**
 * Completes futures once something about the game becomes true, checking once
 * per game tick on the thread that calls {@link #onTick()}.
 */
@RequiredArgsConstructor
final class TickConditions
{
	private final LongSupplier nanoClock;
	private final Queue<Pending> pending = new ConcurrentLinkedQueue<>();

	TickConditions()
	{
		this(System::nanoTime);
	}

	/**
	 * May be called from any thread.
	 *
	 * @param condition
	 *            only checked on the ticking thread
	 * @param timeoutNanos
	 *            how long the condition has to become true
	 * @param onTimeout
	 *            why the future fails when it does not
	 */
	CompletableFuture<Void> await(BooleanSupplier condition, long timeoutNanos, Supplier<HarnessRefusal> onTimeout)
	{
		final Pending wait = new Pending(condition, nanoClock.getAsLong() + timeoutNanos, onTimeout);
		pending.add(wait);
		return wait.result;
	}

	void onTick()
	{
		pending.removeIf(wait -> wait.check(nanoClock.getAsLong()));
	}

	@RequiredArgsConstructor
	private static final class Pending
	{
		private final BooleanSupplier condition;
		private final long deadline;
		private final Supplier<HarnessRefusal> onTimeout;
		private final CompletableFuture<Void> result = new CompletableFuture<>();

		/** @return true once there is nothing left to wait for */
		private boolean check(long now)
		{
			if (result.isDone())
			{
				return true;
			}
			try
			{
				if (condition.getAsBoolean())
				{
					result.complete(null);
				} else if (now - deadline >= 0)
				{
					result.completeExceptionally(onTimeout.get());
				}
			} catch (RuntimeException e)
			{
				result.completeExceptionally(e);
			}
			return result.isDone();
		}
	}
}
