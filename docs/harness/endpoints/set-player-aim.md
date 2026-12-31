# setPlayerAim

Turns a player's view. Back to the [harness overview](../README.md).

## Signature

```thrift
OperationResult setPlayerAim(1: AimRequest request, 2: i32 waitMillis)
    throws (1: HarnessFailure failure)
```

## AimRequest fields

| Field | Type | Meaning |
| --- | --- | --- |
| `yaw` | `double` | Horizontal angle in Minecraft degrees, any finite value |
| `pitch` | `double` | Vertical angle, `-90` (up) to `90` (down) |
| `player` | `string`, optional | Name or UUID for a server player; unset or empty for the local client player |
| `durationTicks` | `i32`, optional | Ticks to turn over, `0` to `200` (20 ticks are one second); unset or `0` snaps |

`waitMillis` is described in [operation results](wait-for-operation.md#operation-results). The payload is `aim`, the [PlayerAim](get-player-aim.md#playeraim-fields) after the turn.

## Behavior

- The view takes the shortest way round, so the returned `yaw` can differ from the requested one by a multiple of 360.
- The operation succeeds after the game tick that applied the last step. For the local player the crosshair target is updated too, so a click made right afterwards uses the new view.
- A turn for a named player is applied on the server, and their client follows slightly later. To click as the local player, leave `player` empty.
- A newer request for the same player cancels an unfinished turn.
- A turn advances on game ticks, so it stays unfinished while the game does not tick (for example a paused server).
- The player's position does not change.

## Errors

Besides the [common keys](wait-for-operation.md#errors), the call throws `HarnessFailure` with `error.request.invalid` for a yaw, pitch or `durationTicks` out of range, and for a named player `error.server.not_running` or `error.server.stopping`.

A `FAILED` result has one of:

- `error.world.not_loaded`: there is no local player
- `error.player.not_found`: no online player matches, or the player left before the turn finished
- `error.operation.cancelled`: a newer aim request for this player replaced this one

## Example

```python
from harness_client import ACTION_WAIT_MILLIS, require_success
from testkit_harness.ttypes import AimRequest

require_success(harness.setPlayerAim(AimRequest(yaw=90, pitch=30), ACTION_WAIT_MILLIS), "setPlayerAim")
result = harness.setPlayerAim(AimRequest(yaw=-90, pitch=0, durationTicks=40), ACTION_WAIT_MILLIS)
print(require_success(result, "setPlayerAim").aim.yaw)
```

## Source and tests

- Turns are stepped by [`AimController`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/AimController.java).
- Tests: [`AimControllerTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/AimControllerTest.java) and [`HarnessAimTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessAimTest.java).
- Live check: [`check_block_interaction.py`](../../../examples/python/check_block_interaction.py).
