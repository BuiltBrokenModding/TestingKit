package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TickConditionsTest
{
	private long now;
	private boolean reached;
	private final TickConditions conditions = new TickConditions(() -> now);

	@Test
	@DisplayName("completes on the first tick after the condition is true")
	void completesWhenTheConditionIsTrue()
	{
		final CompletableFuture<Void> wait = await(100);

		conditions.onTick();
		final boolean doneEarly = wait.isDone();
		reached = true;
		conditions.onTick();

		assertEquals(Arrays.asList(false, true, false),
				Arrays.asList(doneEarly, wait.isDone(), wait.isCompletedExceptionally()),
				"The wait must succeed only once the condition is true");
	}

	@Test
	@DisplayName("fails with the given reason when the condition takes too long")
	void failsAfterTheTimeout()
	{
		final CompletableFuture<Void> wait = await(100);

		now = 100;
		conditions.onTick();

		assertEquals(harnessConstants.ERROR_OPERATION_TIMEOUT, failureKey(wait),
				"The wait must fail with the given reason");
	}

	// False positive: the failure is read by the rethrowing lambda.
	@SuppressWarnings("PMD.DataflowAnomalyAnalysis")
	private static String failureKey(CompletableFuture<?> wait)
	{
		final ExecutionException failure = assertThrows(ExecutionException.class, wait::get,
				"The wait must have failed");
		return assertThrows(HarnessRefusal.class, () ->
		{
			throw failure.getCause();
		}, "The wait must fail with a refusal").getError().getKey();
	}

	private CompletableFuture<Void> await(long timeoutNanos)
	{
		return conditions.await(() -> reached, timeoutNanos,
				() -> HarnessErrors.refusal(harnessConstants.ERROR_OPERATION_TIMEOUT));
	}
}
