# getPlayerAim

Reads where a player is looking. Back to the [harness overview](../README.md).

## Signature

```thrift
PlayerAim getPlayerAim(1: string player)
    throws (1: HarnessFailure failure)
```

`player` is a name or UUID and is resolved as in [getEntity](get-entity.md#choosing-the-entity): empty means the local client player, anything else is read from the server. An unmatched player fails with `error.player.not_found`, and a missing local player with `error.world.not_loaded`; see [Harness errors](../errors.md).

## PlayerAim fields

| Field | Type | Meaning |
| --- | --- | --- |
| `yaw` | `double` | Horizontal look angle in Minecraft degrees, not normalised. `0` is south (+Z), `90` is west (-X) |
| `pitch` | `double` | Vertical look angle, `-90` (up) to `90` (down) |
| `eyePosition` | `Vec3d` | Point the player looks from |
| `reach` | `double` | Block reach for the current game mode; in vanilla `5.0` in creative and `4.5` otherwise |

## Example

```python
aim = harness.getPlayerAim("")
print(aim.yaw, aim.pitch, aim.eyePosition, aim.reach)
```

## Source and tests

- Values are read in [`EntityInfoFactory`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EntityInfoFactory.java).
- Tests: [`HarnessAimTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessAimTest.java), which uses a stand-in probe.
- Live check: [`check_block_interaction.py`](../../../examples/python/check_block_interaction.py).
