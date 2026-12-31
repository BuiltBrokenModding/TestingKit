# Design a harness endpoint

Read this before adding or changing an endpoint of `HarnessService` in [`protocol/harness.thrift`](../../protocol/harness.thrift). A script calling the harness must learn what happened and, when it could not happen, why.

## Results

- An endpoint that changes game state returns an `OperationResult`. It never returns `void`, a bare `bool`, or a lone value.
- Every such endpoint takes `waitMillis` as its last argument and can also be awaited with `waitForOperation`. `0` or unset returns without waiting.
- The result payload describes the resulting state, for example the previous and current value of a setting and whether it changed.
- Report success only for what was observed. Processing an input event does not prove that a screen or text field accepted it.
- A read returns structured data. A simple type, such as the `bool` of `isReady`, needs a stated reason.

## Failures

- Every known refusal has an error key and an English message that a person can act on.
- Check the game, then the server, then the world, before changing anything. A refused call changes nothing.
- No silent no-ops: do not ignore a request because the side, screen, or target is missing.
- Do not report an error from a guess. Use a key only when its condition was observed.
- A call refused before it is accepted throws `HarnessFailure`. An accepted operation that fails carries the same `HarnessError` in its result.
- A wait that expires is not a failure. The operation is returned as still running.
- A task that timed out on a game thread must not apply after its failure was reported. Cancel it, or keep the operation running.

## Error keys

A key has the form `error.<area>.<cause>` in lower snake case, for example `error.game.stopping` with the message "Call failed due to game server shutting down".

- Declare each key as a `const string` in the Thrift file, so Java and Python share it.
- Add its message to `HarnessErrors`, the one place that builds a `HarnessError`.
- Put values a script may need, such as a rule name, in `details` instead of parsing the message.
- A published key is never renamed or reused. Its message may be reworded, so scripts match on keys only.
- Reuse an existing key when its meaning fits. The list is in the [harness error reference](../harness/errors.md).

## Checklist

1. Define the call and its types in `protocol/harness.thrift`.
2. Regenerate the Java and Python bindings with the tasks in [`gradle/thrift.gradle`](../../gradle/thrift.gradle) and commit them.
3. Add the endpoint to `EndpointRegistry`.
4. Add the Python wrapper in `python/client/harness_client.py`.
5. Add a page under [`docs/harness/endpoints`](../harness/README.md) listing its result and error keys.
6. For an action, add a `SequenceStep` field and its case in `HarnessServiceHandler`, so that `runSequence` can call it.
7. Test every refusal path as well as success.
