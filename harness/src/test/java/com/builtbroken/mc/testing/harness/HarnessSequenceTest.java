package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.builtbroken.mc.testing.harness.thrift.AwaitScreenStep;
import com.builtbroken.mc.testing.harness.thrift.ClickKeyStep;
import com.builtbroken.mc.testing.harness.thrift.HarnessFailure;
import com.builtbroken.mc.testing.harness.thrift.InputResult;
import com.builtbroken.mc.testing.harness.thrift.OperationResult;
import com.builtbroken.mc.testing.harness.thrift.OperationState;
import com.builtbroken.mc.testing.harness.thrift.SequenceStep;
import com.builtbroken.mc.testing.harness.thrift.SequenceStepResult;
import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import com.builtbroken.mc.testing.harness.thrift.StepOutcome;
import com.builtbroken.mc.testing.harness.thrift.TypeTextStep;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class HarnessSequenceTest
{
	private static final int WAIT = 5000;
	private static final String CHAT_SCREEN = "ChatScreen";

	private final FakeProbe probe = new FakeProbe();
	private final HarnessServiceHandler handler = loadedHandler();

	@Test
	@DisplayName("runs the steps in order and reports each result")
	// False positive: the result is read by the assertion.
	@SuppressWarnings("PMD.DataflowAnomalyAnalysis")
	void runsStepsInOrder() throws HarnessFailure
	{
		final OperationResult result = handler
				.runSequence(Arrays.asList(clickKey(84), awaitScreen(CHAT_SCREEN), typeText("hi")), WAIT);

		assertEquals(
				Arrays.asList(OperationState.SUCCEEDED, Arrays.asList("CLICK:84", "AWAIT:ChatScreen", "TYPE:hi"),
						Arrays.asList(StepOutcome.SUCCEEDED, StepOutcome.SUCCEEDED, StepOutcome.SUCCEEDED)),
				Arrays.asList(result.getState(), probe.events, outcomes(result)), "Every step must succeed in order");
	}

	@Test
	@DisplayName("stops at the first failed step and skips the rest")
	// False positive: the result is read by the assertion.
	@SuppressWarnings("PMD.DataflowAnomalyAnalysis")
	void skipsStepsAfterAFailure() throws HarnessFailure
	{
		probe.waitFails = true;

		final OperationResult result = handler
				.runSequence(Arrays.asList(clickKey(84), awaitScreen(CHAT_SCREEN), typeText("hi")), WAIT);

		assertEquals(
				Arrays.asList(OperationState.FAILED, harnessConstants.ERROR_OPERATION_TIMEOUT,
						Arrays.asList("CLICK:84", "AWAIT:ChatScreen"),
						Arrays.asList(StepOutcome.SUCCEEDED, StepOutcome.FAILED, StepOutcome.SKIPPED)),
				Arrays.asList(result.getState(), result.getError().getKey(), probe.events, outcomes(result)),
				"The failed step must end the sequence and skip the rest");
	}

	@Test
	@DisplayName("reports a step that is refused when its turn comes")
	void reportsARefusedStep() throws HarnessFailure
	{
		final OperationResult result = handler.runSequence(Arrays.asList(awaitScreen(CHAT_SCREEN), clickKey(-1)), WAIT);

		final SequenceStepResult refused = result.getPayload().getSequence().getSteps().get(1);
		assertEquals(Arrays.asList(StepOutcome.FAILED, harnessConstants.ERROR_INPUT_INVALID_KEY),
				Arrays.asList(refused.getOutcome(), refused.getError().getKey()),
				"The refused step must report why it failed");
	}

	@Test
	@DisplayName("refuses a sequence with no steps, an unset step or a wait without a timeout")
	void refusesInvalidSequences()
	{
		final List<List<SequenceStep>> invalid = Arrays.asList(Collections.emptyList(),
				Collections.singletonList(new SequenceStep()),
				Collections.singletonList(SequenceStep.awaitScreen(new AwaitScreenStep(CHAT_SCREEN, 0))));

		assertEquals(
				Arrays.asList(harnessConstants.ERROR_REQUEST_INVALID, harnessConstants.ERROR_REQUEST_INVALID,
						harnessConstants.ERROR_REQUEST_INVALID, Collections.emptyList()),
				Arrays.asList(refusalKey(invalid.get(0)), refusalKey(invalid.get(1)), refusalKey(invalid.get(2)),
						probe.events),
				"Every invalid sequence must be refused without running a step");
	}

	private String refusalKey(List<SequenceStep> steps)
	{
		return assertThrows(HarnessFailure.class, () -> handler.runSequence(steps, WAIT),
				"The sequence must be refused").getError().getKey();
	}

	private HarnessServiceHandler loadedHandler()
	{
		final GameLoadState loadState = new GameLoadState();
		loadState.markLoaded();
		return new HarnessServiceHandler(loadState, new GamePhaseTracker(), probe);
	}

	private static List<StepOutcome> outcomes(OperationResult result)
	{
		return result.getPayload().getSequence().getSteps().stream().map(SequenceStepResult::getOutcome)
				.collect(Collectors.toList());
	}

	private static SequenceStep clickKey(int key)
	{
		return SequenceStep.clickKey(new ClickKeyStep(key, 0));
	}

	private static SequenceStep typeText(String text)
	{
		return SequenceStep.typeText(new TypeTextStep(text));
	}

	private static SequenceStep awaitScreen(String screen)
	{
		return SequenceStep.awaitScreen(new AwaitScreenStep(screen, 1000));
	}

	private static final class FakeProbe implements EnvironmentProbe
	{
		private final List<String> events = Collections.synchronizedList(new ArrayList<>());
		private boolean waitFails;

		@Override
		public CompletableFuture<InputResult> clickKey(int key, int modifiers)
		{
			ClientKeyboardCheck.validateKey(key, modifiers);
			events.add("CLICK:" + key);
			return CompletableFuture.completedFuture(new InputResult("", ""));
		}

		@Override
		public CompletableFuture<InputResult> typeText(String text)
		{
			events.add("TYPE:" + text);
			return CompletableFuture.completedFuture(new InputResult("ChatScreen", "ChatScreen"));
		}

		@Override
		public CompletableFuture<InputResult> awaitScreen(String screen, long timeoutMillis)
		{
			events.add("AWAIT:" + screen);
			final CompletableFuture<InputResult> result = new CompletableFuture<>();
			if (waitFails)
			{
				result.completeExceptionally(HarnessErrors.refusal(harnessConstants.ERROR_OPERATION_TIMEOUT));
			} else
			{
				result.complete(new InputResult("", screen));
			}
			return result;
		}

		@Override
		public Set<HarnessEnvironment> activeEnvironments()
		{
			return EnumSet.allOf(HarnessEnvironment.class);
		}

		@Override
		public String side()
		{
			return "CLIENT";
		}

		@Override
		public String currentScreen()
		{
			return "";
		}

		@Override
		public boolean loadingFailed()
		{
			return false;
		}

		@Override
		public int loadingWarnings()
		{
			return 0;
		}

		@Override
		public List<StartupMessage> startupMessages()
		{
			return Collections.emptyList();
		}
	}
}
