package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.OperationPayload;
import com.builtbroken.mc.testing.harness.thrift.OperationResult;
import com.builtbroken.mc.testing.harness.thrift.OperationState;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Keeps track of the accepted operations, so that a caller can wait for one or
 * ask for its result later.
 */
@SuppressWarnings("PMD.DataflowAnomalyAnalysis") // Reports ordinary locals
final class HarnessOperationCoordinator
{
	static final int MAX_RECORDS = 256;
	static final long RETENTION_NANOS = TimeUnit.MINUTES.toNanos(5);
	static final int MAX_WAIT_MILLIS = 60_000;

	private final LongSupplier nanoClock;
	/** By id, oldest first; guarded by itself. */
	private final Map<String, Operation> operations = new LinkedHashMap<>();

	HarnessOperationCoordinator()
	{
		this(System::nanoTime);
	}

	HarnessOperationCoordinator(LongSupplier nanoClock)
	{
		this.nanoClock = nanoClock;
	}

	/**
	 * Accepts an operation, starts it and waits for it for as long as asked.
	 *
	 * @param start
	 *            queues the work and returns at once; it is not called when the
	 *            operation is refused
	 * @param payload
	 *            wraps the work's result
	 * @param waitMillis
	 *            0 to return without waiting
	 * @throws HarnessRefusal
	 *             if the wait is negative, too many operations are unfinished, or
	 *             {@code start} refused the work
	 */
	<T> OperationResult submit(Supplier<CompletableFuture<T>> start, Function<T, OperationPayload> payload,
			int waitMillis)
	{
		return submit(start, payload, waitMillis, false);
	}

	/**
	 * Like {@link #submit}, for an operation that cannot finish without the server.
	 */
	<T> OperationResult submitServer(Supplier<CompletableFuture<T>> start, Function<T, OperationPayload> payload,
			int waitMillis)
	{
		return submit(start, payload, waitMillis, true);
	}

	private <T> OperationResult submit(Supplier<CompletableFuture<T>> start, Function<T, OperationPayload> payload,
			int waitMillis, boolean usesServer)
	{
		requireWait(waitMillis);
		final String id = UUID.randomUUID().toString();
		final Operation operation = new Operation(usesServer);
		// The record is taken before the work starts, which may block, so not under the
		// lock
		synchronized (operations)
		{
			makeRoom();
			operations.put(id, operation);
		}
		operation.result.whenComplete((value, failure) -> operation.finishedNanos = nanoClock.getAsLong());
		boolean started = false;
		try
		{
			operation.follow(start.get(), payload);
			started = true;
		} finally
		{
			if (!started)
			{
				synchronized (operations)
				{
					operations.remove(id);
				}
			}
		}
		return report(id, operation, waitMillis);
	}

	/**
	 * Fails the unfinished operations, because the game or its server is going
	 * away. Work its game thread has not started yet will not run.
	 *
	 * @param key
	 *            why, one of the {@code ERROR_} constants
	 * @param serverOnly
	 *            true to leave the operations that do not need the server
	 */
	void failPending(String key, boolean serverOnly)
	{
		final List<Operation> pending;
		synchronized (operations)
		{
			pending = operations.values().stream()
					.filter(operation -> !operation.result.isDone() && (!serverOnly || operation.usesServer))
					.collect(Collectors.toList());
		}
		pending.forEach(operation -> operation.result.completeExceptionally(HarnessErrors.refusal(key)));
	}

	/**
	 * @throws HarnessRefusal
	 *             if the wait is negative or the operation is not known
	 */
	OperationResult await(String operationId, int timeoutMillis)
	{
		requireWait(timeoutMillis);
		return report(operationId, find(operationId), timeoutMillis);
	}

	/**
	 * @return the future of an operation; failing it abandons the operation
	 * @throws HarnessRefusal
	 *             if the operation is not known
	 */
	CompletableFuture<OperationPayload> completion(String operationId)
	{
		return find(operationId).result;
	}

	private Operation find(String operationId)
	{
		final Operation operation;
		synchronized (operations)
		{
			dropExpired();
			operation = operations.get(operationId);
		}
		if (operation == null)
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_OPERATION_UNKNOWN, operationId, "operationId",
					operationId);
		}
		return operation;
	}

	static void requireWait(int waitMillis)
	{
		if (waitMillis < 0)
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_REQUEST_INVALID, "A wait must not be negative");
		}
	}

	private void makeRoom()
	{
		dropExpired();
		final Iterator<Operation> oldestFirst = operations.values().iterator();
		while (operations.size() >= MAX_RECORDS && oldestFirst.hasNext())
		{
			if (oldestFirst.next().result.isDone())
			{
				oldestFirst.remove();
			}
		}
		if (operations.size() >= MAX_RECORDS)
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_OPERATION_CAPACITY);
		}
	}

	private void dropExpired()
	{
		final long now = nanoClock.getAsLong();
		operations.values()
				.removeIf(operation -> operation.result.isDone() && now - operation.finishedNanos > RETENTION_NANOS);
	}

	private static OperationResult report(String id, Operation operation, int waitMillis)
	{
		final OperationResult report = new OperationResult().setOperationId(id);
		try
		{
			if (waitMillis == 0 && !operation.result.isDone())
			{
				return report.setState(operation.unfinishedState());
			}
			final OperationPayload payload = operation.result.get(Math.min(waitMillis, MAX_WAIT_MILLIS),
					TimeUnit.MILLISECONDS);
			return report.setState(OperationState.SUCCEEDED).setPayload(payload);
		} catch (TimeoutException e)
		{
			return report.setState(operation.unfinishedState());
		} catch (InterruptedException e)
		{
			Thread.currentThread().interrupt();
			return report.setState(operation.unfinishedState());
		} catch (ExecutionException e)
		{
			final Throwable cause = e.getCause();
			if (cause instanceof SequenceRefusal)
			{
				report.setPayload(((SequenceRefusal) cause).getPayload());
			}
			return report.setState(OperationState.FAILED).setError(HarnessErrors.errorOf(cause, "operation " + id));
		}
	}

	private static final class Operation
	{
		private final boolean usesServer;
		private final CompletableFuture<OperationPayload> result = new CompletableFuture<>();
		private volatile CompletableFuture<?> work;
		private volatile long finishedNanos;

		private Operation(boolean usesServer)
		{
			this.usesServer = usesServer;
		}

		private <T> void follow(CompletableFuture<T> started, Function<T, OperationPayload> payload)
		{
			work = started;
			// Stops work that has not started from running after the operation failed,
			// also when that happened while the work was still being queued
			result.whenComplete((value, failure) ->
			{
				if (failure != null)
				{
					started.completeExceptionally(failure);
				}
			});
			started.thenApply(payload).whenComplete((value, failure) ->
			{
				if (failure == null)
				{
					result.complete(value);
				} else
				{
					result.completeExceptionally(failure);
				}
			});
		}

		private OperationState unfinishedState()
		{
			return work == null || GameThreadTasks.isQueued(work) ? OperationState.QUEUED : OperationState.RUNNING;
		}
	}
}
