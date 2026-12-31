# raytrace

Reports what a player's line of sight meets, without moving their view. Back to the [harness overview](../README.md).

## Signature

```thrift
RaytraceResult raytrace(1: RaytraceRequest request)
    throws (1: HarnessFailure failure)
```

## RaytraceRequest fields

Every field is optional.

| Field | Type | Meaning |
| --- | --- | --- |
| `yaw`, `pitch` | `double` | Direction in Minecraft degrees; default to the player's current view |
| `distance` | `double` | Above `0`, at most `128`; default is the player's [reach](get-player-aim.md#playeraim-fields) |
| `player` | `string` | Name or UUID for a server player; unset or empty for the local client player |
| `includeFluids` | `bool` | Hit water and lava; default `false` |
| `includeEntities` | `bool` | Hit entities; default `true` |

## RaytraceResult fields

| Field | Type | Meaning |
| --- | --- | --- |
| `type` | `HitType` | `MISS`, `BLOCK` or `ENTITY` |
| `hit` | `Vec3d` | Point that was hit, or where a miss ended |
| `distance` | `double` | From the eyes to `hit` |
| `block` | `BlockInfo` | [Block details](get-block.md#blockinfo-fields), for `BLOCK` |
| `face` | `BlockFace` | Side that was hit, for `BLOCK` |
| `entity` | `EntityInfo` | [Entity details](get-entity.md#entityinfo-fields), for `ENTITY` |

Blocks are hit by their outline shape, as with the crosshair. The line stops at the first chunk that is not loaded, so a miss there is shorter than `distance`. No chunk is loaded.

## Errors

The call throws `HarnessFailure`, see [Harness errors](../errors.md):

- `error.request.invalid`: the request is missing, or yaw, pitch or distance is out of range
- `error.world.not_loaded`: the local player is used and there is none
- `error.player.not_found`: no online player matches
- `error.endpoint.unsupported_environment`, `error.server.not_running`, `error.server.stopping` or `error.game.stopping`

## Example

```python
from testkit_harness.ttypes import HitType, RaytraceRequest

result = harness.raytrace(RaytraceRequest(pitch=90))
if result.type == HitType.BLOCK:
    print(result.block.key, result.face, result.distance)
```

## Source and tests

- Lines of sight are followed by [`RayTracer`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/RayTracer.java).
- Tests: [`RayTracerTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/RayTracerTest.java) and [`HarnessAimTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessAimTest.java).
- Live check: [`check_block_interaction.py`](../../../examples/python/check_block_interaction.py).
