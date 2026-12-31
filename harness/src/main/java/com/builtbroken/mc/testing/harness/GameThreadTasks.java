package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** Hands work to a game thread. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class GameThreadTasks
{
	/**
	 * Queues work without waiting for it. Work is run in the order it was queued.
	 *
	 * @return completed with the work's result or failure
	 */
	static <T> CompletableFuture<T> submit(Executor gameThread, Supplier<T> work)
	{
		return submitAsync(gameThread, () -> CompletableFuture.completedFuture(work.get()));
	}

	/**
	 * Like {@link #submit}, for work that only starts something on the game thread,
	 * such as a turn over several ticks.
	 *
	 * @return completed when what the work returns is
	 */
	static <T> CompletableFuture<T> submitAsync(Executor gameThread, Supplier<CompletionStage<T>> work)
	{
		final Task<T> task = new Task<>(work);
		gameThread.execute(task);
		return task;
	}

	/** @return true for submitted work that its game thread has not started */
	static boolean isQueued(CompletableFuture<?> work)
	{
		return work instanceof Task && !work.isDone() && !((Task<?>) work).started;
	}
	/**
	 * @param task
	 *            already queued on the game thread; cancelled when the wait gives
	 *            up, so that it does not run after the failure was reported
	 * @param timeoutSeconds
	 *            longest time to wait
	 * @param thread
	 *            name of the game thread, for the error message
	 * @return the task's result
	 */
	static <T> T await(FutureTask<T> task, long timeoutSeconds, String thread)
	{
		try
		{
			return task.get(timeoutSeconds, TimeUnit.SECONDS);
		} catch (InterruptedException e)
		{
			Thread.currentThread().interrupt();
			task.cancel(false);
			throw refusal(harnessConstants.ERROR_OPERATION_CANCELLED,
					"interrupted while waiting for the Minecraft " + thread + " thread", e);
		} catch (ExecutionException e)
		{
			final Throwable cause = e.getCause();
			if (cause instanceof RuntimeException)
			{
				throw (RuntimeException) cause;
			}
			if (cause instanceof Error)
			{
				throw (Error) cause;
			}
			throw new IllegalStateException("Unable to run the request on the Minecraft " + thread + " thread", e);
		} catch (TimeoutException e)
		{
			task.cancel(false);
			throw refusal(harnessConstants.ERROR_OPERATION_TIMEOUT,
					"the Minecraft " + thread + " thread did not answer within " + timeoutSeconds + " seconds", e);
		}
	}

	private static HarnessRefusal refusal(String key, String reason, Exception cause)
	{
		final HarnessRefusal refusal = HarnessErrors.refusal(key, reason);
		refusal.initCause(cause);
		return refusal;
	}

	private static final class Task<T> extends CompletableFuture<T> implements Runnable
	{
		private final Supplier<CompletionStage<T>> work;
		private volatile boolean started;

		private Task(Supplier<CompletionStage<T>> work)
		{
			super();
			this.work = work;
		}

		@Override
		@SuppressWarnings("PMD.AvoidCatchingThrowable") // Every failure has to reach the waiting caller
		public void run()
		{
			// Already failed, for example because the game is stopping
			if (isDone())
			{
				return;
			}
			started = true;
			try
			{
				work.get().whenComplete((value, failure) ->
				{
					if (failure == null)
					{
						complete(value);
					} else
					{
						completeExceptionally(failure);
					}
				});
			} catch (Throwable failure)
			{
				completeExceptionally(failure);
			}
		}
	}
}
