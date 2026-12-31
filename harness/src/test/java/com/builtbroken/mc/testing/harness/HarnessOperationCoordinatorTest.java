package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.builtbroken.mc.testing.harness.thrift.GameRuleResult;
import com.builtbroken.mc.testing.harness.thrift.OperationPayload;
import com.builtbroken.mc.testing.harness.thrift.OperationResult;
import com.builtbroken.mc.testing.harness.thrift.OperationState;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

// False positive: PMD reports locals that are only read by assertions and lambdas.
@SuppressWarnings("PMD.DataflowAnomalyAnalysis")
class HarnessOperationCoordinatorTest
{
	private static final GameRuleResult RULE = new GameRuleResult("keepInventory", "false", "true", true);
	private static final int CAPACITY = 256;

	private long now;
	private final HarnessOperationCoordinator coordinator = new HarnessOperationCoordinator(() -> now);

	@Test
	@DisplayName("reports the payload of a finished operation")
	void reportsAFinishedOperation()
	{
		final OperationResult result = submit(CompletableFuture.completedFuture(RULE), 1000);

		assertEquals(Arrays.asList(OperationState.SUCCEEDED, RULE, false),
				Arrays.asList(result.getState(), result.getPayload().getGameRule(), result.isSetError()),
				"The operation must succeed with its payload and no error");
	}

	@Test
	@DisplayName("leaves an operation running when the wait expires, and it can be awaited later")
	void anExpiredWaitKeepsTheOperationRunning()
	{
		final CompletableFuture<GameRuleResult> work = new CompletableFuture<>();

		final OperationResult pending = submit(work, 1);
		work.complete(RULE);
		final OperationResult finished = coordinator.await(pending.getOperationId(), 0);

		assertEquals(Arrays.asList(OperationState.RUNNING, OperationState.SUCCEEDED),
				Arrays.asList(pending.getState(), finished.getState()),
				"The operation must be running when the wait expires and succeed later");
	}

	@Test
	@DisplayName("reports work its game thread has not started as queued")
	void reportsUnstartedWorkAsQueued()
	{
		final Queue<Runnable> gameThread = new ArrayDeque<>();

		final OperationResult queued = submit(GameThreadTasks.submit(gameThread::add, () -> RULE), 0);
		gameThread.remove().run();

		assertEquals(Arrays.asList(OperationState.QUEUED, OperationState.SUCCEEDED),
				Arrays.asList(queued.getState(), coordinator.await(queued.getOperationId(), 0).getState()),
				"Unstarted work must be queued, then succeed once run");
	}

	@Test
	@DisplayName("reports why an accepted operation failed")
	void reportsAFailedOperation()
	{
		final CompletableFuture<GameRuleResult> work = GameThreadTasks.submit(Runnable::run, () ->
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_GAMERULE_UNKNOWN);
		});

		final OperationResult result = submit(work, 0);

		assertEquals(Arrays.asList(OperationState.FAILED, harnessConstants.ERROR_GAMERULE_UNKNOWN),
				Arrays.asList(result.getState(), result.getError().getKey()), "The failure must be reported with why");
	}

	@Test
	@DisplayName("reports an unexpected exception of an operation as an internal error")
	void reportsAnUnexpectedExceptionAsInternal()
	{
		final CompletableFuture<GameRuleResult> work = GameThreadTasks.submit(Runnable::run, () ->
		{
			throw new IllegalStateException("boom");
		});

		assertEquals(harnessConstants.ERROR_INTERNAL, submit(work, 0).getError().getKey(),
				"An unexpected exception must be an internal error");
	}

	@Test
	@DisplayName("forgets a finished operation after five minutes")
	void forgetsFinishedOperations()
	{
		final String id = submit(CompletableFuture.completedFuture(RULE), 0).getOperationId();

		now += TimeUnit.MINUTES.toNanos(5) + 1;

		assertKey(harnessConstants.ERROR_OPERATION_UNKNOWN, () -> coordinator.await(id, 0));
	}

	@Test
	@DisplayName("drops the oldest finished operation to make room")
	void makesRoomByDroppingTheOldestFinished()
	{
		final String oldest = submit(CompletableFuture.completedFuture(RULE), 0).getOperationId();
		for (int count = 0; count < CAPACITY; count++)
		{
			submit(CompletableFuture.completedFuture(RULE), 0);
		}

		assertKey(harnessConstants.ERROR_OPERATION_UNKNOWN, () -> coordinator.await(oldest, 0));
	}

	@Test
	@DisplayName("refuses another operation, without starting it, when all records are unfinished")
	void refusesWorkOverCapacity()
	{
		for (int count = 0; count < CAPACITY; count++)
		{
			submit(new CompletableFuture<>(), 0);
		}
		final boolean[] started = new boolean[1];

		final String key = refusalKey(() -> coordinator.submit(() ->
		{
			started[0] = true;
			return CompletableFuture.completedFuture(RULE);
		}, OperationPayload::gameRule, 0));
		assertEquals(Arrays.asList(harnessConstants.ERROR_OPERATION_CAPACITY, false), Arrays.asList(key, started[0]),
				"Work over capacity must be refused without starting it");
	}

	@Test
	@DisplayName("never runs work that was failed while it was still being queued")
	void doesNotRunWorkFailedWhileStarting()
	{
		final Queue<Runnable> gameThread = new ArrayDeque<>();
		final boolean[] ran = new boolean[1];

		final OperationResult result = coordinator.submitServer(() ->
		{
			coordinator.failPending(harnessConstants.ERROR_SERVER_STOPPING, true);
			return GameThreadTasks.submit(gameThread::add, () ->
			{
				ran[0] = true;
				return RULE;
			});
		}, OperationPayload::gameRule, 0);
		gameThread.remove().run();

		assertEquals(Arrays.asList(harnessConstants.ERROR_SERVER_STOPPING, false),
				Arrays.asList(result.getError().getKey(), ran[0]), "A reported failure must not apply afterwards");
	}

	@Test
	@DisplayName("refuses a negative wait without starting the work")
	void refusesANegativeWait()
	{
		assertKey(harnessConstants.ERROR_REQUEST_INVALID, () -> submit(CompletableFuture.completedFuture(RULE), -1));
	}

	@Test
	@DisplayName("fails only the pending server operations when the server stops, and never runs their work")
	void failPendingCanLeaveOperationsThatDoNotNeedTheServer()
	{
		final Queue<Runnable> gameThread = new ArrayDeque<>();
		final boolean[] ran = new boolean[2];
		final OperationResult server = coordinator.submitServer(() -> GameThreadTasks.submit(gameThread::add, () ->
		{
			ran[0] = true;
			return RULE;
		}), OperationPayload::gameRule, 0);
		final OperationResult client = submit(GameThreadTasks.submit(gameThread::add, () ->
		{
			ran[1] = true;
			return RULE;
		}), 0);

		coordinator.failPending(harnessConstants.ERROR_SERVER_STOPPING, true);
		gameThread.forEach(Runnable::run);
		final OperationResult failed = coordinator.await(server.getOperationId(), 0);
		final OperationResult finished = coordinator.await(client.getOperationId(), 0);

		assertEquals(
				Arrays.asList(OperationState.FAILED, harnessConstants.ERROR_SERVER_STOPPING, false,
						OperationState.SUCCEEDED, true),
				Arrays.asList(failed.getState(), failed.getError().getKey(), ran[0], finished.getState(), ran[1]),
				"Only the server operation must fail, without running; other work must still run");
	}

	private OperationResult submit(CompletableFuture<GameRuleResult> work, int waitMillis)
	{
		return coordinator.submit(() -> work, OperationPayload::gameRule, waitMillis);
	}

	private static void assertKey(String key, Executable call)
	{
		assertEquals(key, refusalKey(call), "The call must be refused with the expected key");
	}

	private static String refusalKey(Executable call)
	{
		return assertThrows(HarnessRefusal.class, call, "The call must be refused").getError().getKey();
	}
}
