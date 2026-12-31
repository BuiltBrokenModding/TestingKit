package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.HarnessError;
import com.builtbroken.mc.testing.harness.thrift.HarnessFailure;
import com.builtbroken.mc.testing.harness.thrift.OperationPayload;
import com.builtbroken.mc.testing.harness.thrift.SequenceResult;
import com.builtbroken.mc.testing.harness.thrift.SequenceStepResult;
import com.builtbroken.mc.testing.harness.thrift.StepOutcome;
import com.builtbroken.mc.testing.harness.thrift.StepPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import lombok.RequiredArgsConstructor;

/**
 * Runs the steps of a sequence one after another. Steps are started on the
 * given executor, never on the game thread that finished the step before, as
 * starting one may wait for a game thread.
 */
@RequiredArgsConstructor
@SuppressWarnings("PMD.DataflowAnomalyAnalysis") // Reports ordinary locals
final class SequenceRunner
{
	/** Starts one step, checking it first like a call of its endpoint. */
	@FunctionalInterface
	interface Step
	{
		CompletableFuture<OperationPayload> start() throws HarnessFailure;
	}

	private final Executor executor;

	SequenceRunner()
	{
		this(daemonThreads());
	}

	/**
	 * @return completed with the sequence payload, or failed with a
	 *         {@link SequenceRefusal} at the first failed step. Completing it from
	 *         outside abandons the running step.
	 */
	CompletableFuture<OperationPayload> run(List<Step> steps)
	{
		final CompletableFuture<OperationPayload> sequence = new CompletableFuture<>();
		executor.execute(() -> next(steps, new ArrayList<>(), sequence));
		return sequence;
	}

	private void next(List<Step> steps, List<SequenceStepResult> results, CompletableFuture<OperationPayload> sequence)
	{
		final int index = results.size();
		if (sequence.isDone())
		{
			return;
		}
		if (index == steps.size())
		{
			sequence.complete(OperationPayload.sequence(new SequenceResult(results)));
			return;
		}
		final CompletableFuture<OperationPayload> running = start(steps.get(index));
		sequence.whenComplete((value, failure) ->
		{
			if (failure != null)
			{
				running.completeExceptionally(failure);
			}
		});
		running.whenCompleteAsync((payload, failure) ->
		{
			if (failure == null)
			{
				results.add(new SequenceStepResult(index, StepOutcome.SUCCEEDED).setPayload(stepPayload(payload)));
				next(steps, results, sequence);
			} else
			{
				fail(steps.size(), results, failure, sequence);
			}
		}, executor);
	}

	@SuppressWarnings("PMD.AvoidCatchingGenericException") // Every failure has to reach the waiting caller
	private static CompletableFuture<OperationPayload> start(Step step)
	{
		final CompletableFuture<OperationPayload> failed = new CompletableFuture<>();
		try
		{
			return step.start();
		} catch (HarnessFailure failure)
		{
			failed.completeExceptionally(new HarnessRefusal(failure.getError()));
		} catch (RuntimeException e)
		{
			failed.completeExceptionally(e);
		}
		return failed;
	}

	private static void fail(int stepCount, List<SequenceStepResult> results, Throwable failure,
			CompletableFuture<OperationPayload> sequence)
	{
		final Throwable cause = failure instanceof CompletionException ? failure.getCause() : failure;
		final int index = results.size();
		final HarnessError error = HarnessErrors.errorOf(cause, "sequence step " + index);
		results.add(new SequenceStepResult(index, StepOutcome.FAILED).setError(error));
		for (int skipped = index + 1; skipped < stepCount; skipped++)
		{
			results.add(new SequenceStepResult(skipped, StepOutcome.SKIPPED));
		}
		sequence.completeExceptionally(
				new SequenceRefusal(error, OperationPayload.sequence(new SequenceResult(results))));
	}

	/** The two unions share their field ids. */
	private static StepPayload stepPayload(OperationPayload payload)
	{
		return new StepPayload(StepPayload._Fields.findByThriftId(payload.getSetField().getThriftFieldId()),
				payload.getFieldValue());
	}

	private static ExecutorService daemonThreads()
	{
		return Executors.newCachedThreadPool(task ->
		{
			final Thread thread = new Thread(task, "testkit-harness-sequence");
			thread.setDaemon(true);
			return thread;
		});
	}
}
