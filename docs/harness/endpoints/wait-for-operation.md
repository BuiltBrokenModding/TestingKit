# waitForOperation

Waits for an operation to finish, or reads how far it has got. Back to the [harness overview](../README.md).

## Signature

```thrift
OperationResult waitForOperation(1: string operationId, 2: i32 timeoutMillis)
    throws (1: HarnessFailure failure)
```

- `operationId` comes from the `OperationResult` of an earlier call.
- `timeoutMillis` is the longest time to wait. `0` reads the state now, and values above `60000` are treated as `60000`.

## Operation results

Every call that changes the game, including [runSequence](run-sequence.md), takes a last argument `waitMillis` and returns an `OperationResult`. It waits for at most `waitMillis`, with the same `0` and `60000` rules as `timeoutMillis`. Keep the wait below the client's socket read timeout, or the client gives up before the harness answers.

| Field | Meaning |
| --- | --- |
| `operationId` | Pass to `waitForOperation` |
| `state` | `QUEUED` (accepted, not started), `RUNNING`, `SUCCEEDED` or `FAILED` |
| `payload` | Set for `SUCCEEDED`, and for a sequence that failed because of one of its steps |
| `error` | Set for `FAILED`, a `HarnessError` with `key`, `message` and `details` |

A `QUEUED` or `RUNNING` operation is not a failure: it continues, and `waitForOperation` picks it up. Do not repeat the call, or the action can happen twice. See [Recommended usage](../usage.md).

`payload` is a union; the field that is set depends on the endpoint:

| Field | Type | Endpoints |
| --- | --- | --- |
| `gameRule` | `GameRuleResult` | [setGameRule](set-game-rule.md) |
| `player` | `PlayerInfo` | [teleportPlayer](teleport-player.md) |
| `aim` | `PlayerAim` | [setPlayerAim](set-player-aim.md), [aimAt](aim-at.md) |
| `mouseButton` | `MouseButtonResult` | [sendMouseButtonEvent](send-mouse-button-event.md), [clickMouseButton](click-mouse-button.md) |
| `windowFocus` | `WindowFocusState` | [setWindowFocus](set-window-focus.md), [clearWindowFocus](clear-window-focus.md) |
| `input` | `InputResult` | [scrollMouseWheel](scroll-mouse-wheel.md), [sendKeyEvent](send-key-event.md), [clickKey](click-key.md), [typeText](type-text.md) |
| `mousePosition` | `MousePosition` | [setMousePosition](set-mouse-position.md) |
| `sequence` | `SequenceResult` | [runSequence](run-sequence.md) |

`InputResult` has `screenBefore` and `screenAfter`, the simple class names of the client screen around the input event. An empty name means no screen.

## Records

- A finished operation is kept for 5 minutes after it finishes.
- At most 256 operations are kept. A new one drops the oldest finished records; when all 256 are unfinished, the new call is refused with `error.operation.capacity`.
- When the game is stopping, unfinished operations fail with `error.game.stopping`. When the server is stopping, unfinished operations that need the server fail with `error.server.stopping`.

## Errors

A problem is reported in one of two ways. A call that cannot be accepted throws `HarnessFailure` and creates no operation. An accepted operation that does not work out returns `state` `FAILED` with `error`. See [Harness errors](../errors.md) for the keys.

Any call that changes the game can throw:

- `error.game.not_ready` or `error.game.loading_failed`: the game has not finished loading, or mod loading failed.
- `error.game.stopping`: the game is shutting down.
- `error.endpoint.unsupported_environment`: the endpoint does not work in the active environments.
- `error.request.invalid`: `waitMillis` is negative.
- `error.operation.capacity`: see [Records](#records).

`waitForOperation` itself works in every environment and throws `error.operation.unknown` for an id that is not known or has expired, and `error.request.invalid` for a negative `timeoutMillis`.

## Example

```python
result = harness.teleportPlayer(Vec3d(10.5, 4.0, -3.5), "Steve", 0)
result = harness.waitForOperation(result.operationId, 10000)
moved = require_success(result, "teleportPlayer").player
```

`require_success` is in `harness_client`. It returns the payload of a succeeded operation, raises `HarnessFailure` for a failed one and `TimeoutError` for an unfinished one. `harness_client` also exports `HarnessFailure`, the key constants as `error_keys`, and `ACTION_WAIT_MILLIS` (`20000`), the wait the Python helpers use.

## Source and tests

- Operation records: [`HarnessOperationCoordinator`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessOperationCoordinator.java)
- Tests: [`HarnessOperationCoordinatorTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessOperationCoordinatorTest.java)
