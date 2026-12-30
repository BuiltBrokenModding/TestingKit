# aimAt

Turns a player to look at a point in the world. Back to the [harness overview](../README.md).

## Signature

```thrift
PlayerAim aimAt(1: AimAtRequest request)
    throws (1: EndpointUnavailable unavailable, 2: InvalidWorldRequest invalidRequest)
```

## AimAtRequest fields

| Field | Type | Meaning |
| --- | --- | --- |
| `target` | `Vec3d` | Point to look at, in the player's dimension |
| `player` | `string`, optional | Name or UUID for a server player; unset or empty for the local client player |
| `durationTicks` | `i32`, optional | Ticks to turn over, `0` to `200`; unset or `0` snaps |

The angles are worked out from the player's eye position when the call starts. Turning, cancelling and the returned [PlayerAim](get-player-aim.md#playeraim-fields) work as in [setPlayerAim](set-player-aim.md#behavior).

Aiming does not check that the point is visible or in reach.

## Example

The middle of the top face of the block at `2, 3, 0`:

```python
from testkit_harness.ttypes import AimAtRequest, Vec3d

harness.aimAt(AimAtRequest(target=Vec3d(2.5, 4.0, 0.5)))
```

## Source and tests

- Angles are calculated in [`AimAngles`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/AimAngles.java).
- Tests: [`AimAnglesTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/AimAnglesTest.java) and [`HarnessAimTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessAimTest.java).
- Live check: [`check_block_interaction.py`](../../../examples/python/check_block_interaction.py).
