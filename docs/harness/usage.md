# Recommended usage

How to write a script or test runner that notices every failure and does not guess how long the game needs. Back to the [harness overview](README.md).

## Rules

1. **Check the result of every action.** A call that changes the game can fail in two ways, and only one of them is an exception:
   - A call that is refused throws `HarnessFailure`.
   - An accepted call that does not work out returns an [`OperationResult`](endpoints/wait-for-operation.md#operation-results) with `state` `FAILED` and an `error`. Nothing is thrown.
2. **Match on the error key, not the message.** See [Harness errors](errors.md).
3. **Do not repeat an unfinished call.** `QUEUED` or `RUNNING` means the action is still going to happen. Pass its `operationId` to [waitForOperation](endpoints/wait-for-operation.md).
4. **Keep `waitMillis` below the socket read timeout**, or the client gives up before the harness answers. `0` returns at once, so a script that passes `0` and never asks again learns nothing about the outcome.
5. **Wait for what you need to see, not for a length of time.** [runSequence](endpoints/run-sequence.md) waits for a screen or world change inside the game.
6. **Do not treat success as the game having used the input.** A successful input operation means the client processed the event. To confirm the effect, wait for a screen or read the game state.
7. **Release what you press or fake**, in a `finally` block: held keys, held mouse buttons and a faked window focus stay until you undo them.

## Python

`harness_client` covers rules 1 and 3:

- `require_success(result, endpoint)` returns the payload, raises `HarnessFailure` for a failed operation and `TimeoutError` for an unfinished one. Both kinds of failure are then one exception.
- `run_sequence(harness, steps)` also waits until a long sequence is finished.

```python
from harness_client import ACTION_WAIT_MILLIS, HarnessFailure, error_keys, require_success

try:
    result = harness.setGameRule("minecraft:overworld", "doDaylightCycle", "false", ACTION_WAIT_MILLIS)
    rule = require_success(result, "setGameRule").gameRule
    print(rule.previousValue, "->", rule.currentValue)
except HarnessFailure as failure:
    if failure.error.key != error_keys.ERROR_DIMENSION_NOT_LOADED:
        raise
    print(failure.error.message, failure.error.details)
```

[`check_operations.py`](../../examples/python/check_operations.py) is a complete check to copy. It reads an action's result, expects known error keys, waits later for an operation it did not wait for, and runs a sequence. [`check_client_world.py`](../../examples/python/check_client_world.py) shows the higher-level [Python helpers](python-helpers.md), which follow these rules for you.

With the Python wheel, import from `builtbroken_testkit.client.harness_client` and `builtbroken_testkit.client.testkit_harness.ttypes`.

## Java

The harness jar has the generated client but no helper for results. Copy this one into your runner; the Java examples in the endpoint pages use it.

```java
static OperationPayload requireSuccess(String endpoint, OperationResult result) throws HarnessFailure
{
	if (result.getState() == OperationState.SUCCEEDED)
	{
		return result.getPayload();
	}
	if (result.getState() == OperationState.FAILED)
	{
		throw new HarnessFailure(endpoint, result.getError());
	}
	throw new IllegalStateException(endpoint + " is still unfinished; operation " + result.getOperationId());
}
```

Handle a failure you expect by its key:

```java
try
{
	OperationResult result = client.setGameRule("minecraft:overworld", "doDaylightCycle", "false", 2000);
	GameRuleResult rule = requireSuccess("setGameRule", result).getGameRule();
	System.out.println(rule.getPreviousValue() + " -> " + rule.getCurrentValue());
} catch (HarnessFailure failure)
{
	if (!harnessConstants.ERROR_DIMENSION_NOT_LOADED.equals(failure.getError().getKey()))
	{
		throw failure;
	}
	System.out.println(failure.getError().getMessage() + " " + failure.getError().getDetails());
}
```

For an action that can take longer than one call may wait, ask again until it is finished:

```java
OperationResult result = client.teleportPlayer(new Vec3d(10.5, 4.0, -3.5), "Steve", 0);
long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
while ((result.getState() == OperationState.QUEUED || result.getState() == OperationState.RUNNING)
		&& System.nanoTime() < deadline)
{
	result = client.waitForOperation(result.getOperationId(), 2000);
}
requireSuccess("teleportPlayer", result);
```

Send a chat command as one sequence (GLFW key `84` is T and `257` is Enter):

```java
List<SequenceStep> steps = Arrays.asList(
		SequenceStep.clickKey(new ClickKeyStep(84, 0)),
		SequenceStep.awaitScreen(new AwaitScreenStep("ChatScreen", 5000)),
		SequenceStep.typeText(new TypeTextStep("/time set day")),
		SequenceStep.clickKey(new ClickKeyStep(257, 0)),
		SequenceStep.awaitScreen(new AwaitScreenStep("", 5000)));
requireSuccess("runSequence", client.runSequence(steps, 2000));
```

The waits of this sequence can add up to more than the `2000` ms of the call. For such a sequence, use the `waitForOperation` loop above before `requireSuccess`. The `2000` ms waits assume the `3000` ms socket timeout of the [Java connection example](README.md#from-java).
