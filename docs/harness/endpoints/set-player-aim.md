# setPlayerAim

Turns a player's view. Back to the [harness overview](../README.md).

## Signature

```thrift
PlayerAim setPlayerAim(1: AimRequest request)
    throws (1: EndpointUnavailable unavailable, 2: InvalidWorldRequest invalidRequest)
```

## AimRequest fields

| Field | Type | Meaning |
| --- | --- | --- |
| `yaw` | `double` | Horizontal angle in Minecraft degrees, any finite value |
| `pitch` | `double` | Vertical angle, `-90` (up) to `90` (down) |
| `player` | `string`, optional | Name or UUID for a server player; unset or empty for the local client player |
| `durationTicks` | `i32`, optional | Ticks to turn over, `0` to `200` (20 ticks are one second); unset or `0` snaps |

Returns [PlayerAim](get-player-aim.md#playeraim-fields) after the turn.

## Behavior

- The view takes the shortest way round, so the returned `yaw` can differ from the requested one by a multiple of 360.
- The call returns after the game tick that applied the last step. For the local player the crosshair target is updated too, so a click made right afterwards uses the new view.
- A turn for a named player is applied on the server, and their client follows slightly later. To click as the local player, leave `player` empty.
- A newer request for the same player cancels an unfinished turn, which gets `InvalidWorldRequest`. So does a player who leaves, or a game that stops ticking (for example a paused server).
- The player's position does not change.

## Example

```python
from testkit_harness.ttypes import AimRequest

harness.setPlayerAim(AimRequest(yaw=90, pitch=30))
harness.setPlayerAim(AimRequest(yaw=-90, pitch=0, durationTicks=40))
```

## Source and tests

- Turns are stepped by [`AimController`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/AimController.java).
- Tests: [`AimControllerTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/AimControllerTest.java) and [`HarnessAimTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessAimTest.java).
- Live check: [`check_block_interaction.py`](../../../examples/python/check_block_interaction.py).
