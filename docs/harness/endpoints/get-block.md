# getBlock

Reads one block and describes its tile entity (BlockEntity). [getTileEntity](get-tile-entity.md) reads the tile entity's NBT. Back to the [harness overview](../README.md).

## Signature

```thrift
BlockInfo getBlock(1: BlockQuery query)
    throws (1: HarnessFailure failure)
```

## BlockQuery fields

| Field | Type | Meaning |
| --- | --- | --- |
| `position` | `BlockPosition` | Integer `x`, `y`, `z` of the block |
| `player` | `string`, optional | Name or UUID; reads the server world that player is in |
| `dimensionId` | `string`, optional | Loaded server dimension, such as `minecraft:overworld` |

With neither `player` nor `dimensionId` the local client's world is read, which needs `CLIENT`. Either of them needs a server. Setting both is refused with `error.request.invalid`.

## Errors

The call throws `HarnessFailure`, see [Harness errors](../errors.md):

- `error.request.invalid`: both `player` and `dimensionId` are set, or the position is missing or out of range
- `error.world.not_loaded`: the local world is read and there is none
- `error.player.not_found`, `error.dimension.unknown` or `error.dimension.not_loaded`
- `error.endpoint.unsupported_environment`, `error.server.not_running`, `error.server.stopping` or `error.game.stopping`

## BlockInfo fields

| Field | Type | Meaning |
| --- | --- | --- |
| `position` | `BlockPosition` | The queried position |
| `loaded` | `bool` | `false` when the chunk is not loaded. Nothing is loaded to answer, and the fields below are unset or empty |
| `key` | `string` | Registry name, such as `minecraft:oak_slab` |
| `name` | `string` | Translated name; a dedicated server only has English |
| `properties` | `map<string, string>` | Block state, such as `facing` = `north` |
| `tags` | `list<string>` | Block tags, sorted |
| `isAir` | `bool` | Whether the block is air |
| `isReplaceable` | `bool` | Whether placing a block here replaces this one |
| `hasTileEntity` | `bool` | Whether the block state declares a tile entity |
| `hardness` | `double` | Block hardness, `-1` for unbreakable blocks |
| `aimPoint` | `Vec3d` | Middle of the largest box of the outline shape; unset without a shape, such as air |
| `tileEntity` | `TileEntityInfo` | The tile entity at the position; unset when there is none. Only `getBlock` sets it |

Match on `key` rather than `name`, which depends on the language. `aimPoint` is inside the block, but does not promise that the block is visible.

## TileEntityInfo fields

| Field | Type | Meaning |
| --- | --- | --- |
| `key` | `string`, optional | Registry name of the type, such as `minecraft:chest`; unset for an unregistered type |
| `className` | `string` | Java class of the tile entity |
| `isTicking` | `bool` | Whether the class implements `ITickableTileEntity` |
| `nbt` | `map<string, NbtTag>`, optional | Never set by `getBlock`; see [getTileEntity](get-tile-entity.md) |

Reading does not create a missing tile entity, so `tileEntity` can be unset while `hasTileEntity` is `true`.

## Example

```python
from harness_client import ACTION_WAIT_MILLIS, require_success
from testkit_harness.ttypes import AimAtRequest, BlockPosition, BlockQuery

block = harness.getBlock(BlockQuery(position=BlockPosition(2, 4, 2)))
if block.loaded and not block.isAir:
    require_success(harness.aimAt(AimAtRequest(target=block.aimPoint), ACTION_WAIT_MILLIS), "aimAt")
```

## Source and tests

- Blocks are read by [`BlockInspector`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/BlockInspector.java) and tile entities by [`TileEntityInspector`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/TileEntityInspector.java).
- Tests: [`BlockInspectorTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/BlockInspectorTest.java), [`TileEntityInspectorTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/TileEntityInspectorTest.java) and [`HarnessBlockTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessBlockTest.java).
- Live check: [`check_block_interaction.py`](../../../examples/python/check_block_interaction.py).
