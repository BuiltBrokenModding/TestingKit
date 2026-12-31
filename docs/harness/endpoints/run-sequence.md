# runSequence

Runs actions and waits in order inside the game, so a script does not need sleeps between calls. Back to the [harness overview](../README.md).

## Signature

```thrift
OperationResult runSequence(1: list<SequenceStep> steps, 2: i32 waitMillis)
    throws (1: HarnessFailure failure)
```

`steps` holds 1 to 100 steps. `waitMillis` works as in [operation results](wait-for-operation.md#operation-results); use [waitForOperation](wait-for-operation.md) for longer sequences.

## Steps

Each `SequenceStep` is a union with exactly one field set.

An action step is named after its endpoint and takes the same arguments, without `waitMillis`:

`setGameRule`, `teleportPlayer`, `setPlayerAim`, `aimAt`, `setMousePosition`, `sendMouseButtonEvent`, `clickMouseButton`, `scrollMouseWheel`, `sendKeyEvent`, `clickKey`, `typeText`, `setWindowFocus` and `clearWindowFocus`.

`setPlayerAim` and `aimAt` take an `AimRequest` and an `AimAtRequest`. The others take a struct named after the endpoint, such as `ClickKeyStep`; see [`harness.thrift`](../../../protocol/harness.thrift).

A wait step holds until the client reaches a state:

| Field | Struct | Waits until |
| --- | --- | --- |
| `awaitScreen` | `AwaitScreenStep(screen, timeoutMillis)` | The client shows the screen with this simple class name, as in [getScreen](get-screen.md); an empty name means no screen |
| `awaitWorldLoaded` | `AwaitWorldStep(timeoutMillis)` | The client has a world and a player, and is not on the terrain download screen |
| `awaitWorldUnloaded` | `AwaitWorldStep(timeoutMillis)` | The client has no world |

`timeoutMillis` is from `1` to `600000`. The condition is checked once per client tick. Wait steps only work in a physical client.

## Behavior

- Each step starts after the one before has succeeded.
- Each action is checked when its turn comes, like a call of that endpoint.
- The first step that fails ends the sequence. The steps after it are `SKIPPED`, and the steps before it are not undone.
- Each step is an operation of its own, so it counts towards the [256 operation records](wait-for-operation.md#records).

## Result

The payload is `sequence`, a `SequenceResult` with one `SequenceStepResult` for every step, in order:

| Field | Meaning |
| --- | --- |
| `index` | Position of the step in the request, from `0` |
| `outcome` | `SUCCEEDED`, `FAILED` or `SKIPPED` |
| `payload` | Set for `SUCCEEDED`; the same fields as an [operation payload](wait-for-operation.md#operation-results), without `sequence`. A wait step has `input` |
| `error` | Set for `FAILED` |

When a step fails, the operation is `FAILED`, its `error` is that step's error and its `payload` still holds the step results. An operation that fails for another reason, such as the game stopping, can have no payload.

## Errors

`runSequence` throws `HarnessFailure`, and runs nothing, with the [common keys](wait-for-operation.md#errors) or `error.request.invalid` for no steps or more than 100, a step without a field set, or a wait step timeout out of range.

A failed step reports the key its endpoint would give. A wait step that is not satisfied in time fails with `error.operation.timeout`; `details.screen` names the screen showing then. On a dedicated server a wait step fails with `error.endpoint.unsupported_environment`.

## Example

Open chat, send a command and wait for chat to close (GLFW key `84` is T and `257` is Enter):

```python
from harness_client import ACTION_WAIT_MILLIS, require_success
from testkit_harness.ttypes import AwaitScreenStep, ClickKeyStep, SequenceStep, TypeTextStep

steps = [
    SequenceStep(clickKey=ClickKeyStep(key=84, modifiers=0)),
    SequenceStep(awaitScreen=AwaitScreenStep(screen="ChatScreen", timeoutMillis=5000)),
    SequenceStep(typeText=TypeTextStep(text="/time set day")),
    SequenceStep(clickKey=ClickKeyStep(key=257, modifiers=0)),
    SequenceStep(awaitScreen=AwaitScreenStep(screen="", timeoutMillis=5000)),
]
result = harness.runSequence(steps, ACTION_WAIT_MILLIS)
require_success(result, "runSequence")
```

For a sequence that can take longer than one call may wait, use `run_sequence(harness, steps)` from `harness_client`. It waits until the sequence is finished and returns the payload; see [Python helpers](../python-helpers.md#results-and-errors).

With the Python wheel, import from `builtbroken_testkit.client.harness_client` and `builtbroken_testkit.client.testkit_harness.ttypes`.

## Source and tests

- Step checks: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java); ordering: [`SequenceRunner`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/SequenceRunner.java); waits: [`ClientTransitions`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientTransitions.java)
- Tests: [`HarnessSequenceTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessSequenceTest.java)
