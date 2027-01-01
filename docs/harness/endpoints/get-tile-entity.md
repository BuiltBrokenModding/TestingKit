# getTileEntity

Reads the tile entity (BlockEntity) of one block, including its NBT. Back to the [harness overview](../README.md).

## Signature

```thrift
TileEntityInfo getTileEntity(1: BlockQuery query)
    throws (1: HarnessFailure failure)
```

`BlockQuery` and the choice of world are the same as for [getBlock](get-block.md#blockquery-fields).

## Errors

The call throws `HarnessFailure`, see [Harness errors](../errors.md):

- `error.tile_entity.not_found`: there is no tile entity at the position. `details` holds `position`
- `error.chunk.not_loaded`: the chunk is not loaded; nothing is loaded to answer. `details` holds `position`
- `error.tile_entity.save_failed`: the tile entity threw while saving. `details` holds `tileEntity`, `className` and `position`; the stack trace is in the game log
- `error.request.invalid`: both `player` and `dimensionId` are set, or the position is missing or out of range
- `error.world.not_loaded`: the local world is read and there is none
- `error.player.not_found`, `error.dimension.unknown` or `error.dimension.not_loaded`
- `error.endpoint.unsupported_environment`, `error.server.not_running`, `error.server.stopping` or `error.game.stopping`

## TileEntityInfo fields

The result has the [TileEntityInfo fields](get-block.md#tileentityinfo-fields), with `nbt` set. Reading does not create a missing tile entity.

## NBT

`nbt` is the result of calling the tile entity's save method, `TileEntity.write`, nested the same way as in the game. A client world only holds the data the server synced to it, which often leaves out inventories. Set `player` or `dimensionId` to read what the server would save.

`NbtTag` is a union: exactly one field is set, and which one it is gives the type of the tag.

| Field | Type | Game tag |
| --- | --- | --- |
| `byteValue` | `i8` | Byte, also used for booleans |
| `shortValue` | `i16` | Short |
| `intValue` | `i32` | Int |
| `longValue` | `i64` | Long |
| `floatValue` | `double` | Float |
| `doubleValue` | `double` | Double |
| `byteArrayValue` | `binary` | Byte array |
| `stringValue` | `string` | String |
| `listValue` | `list<NbtTag>` | List |
| `compoundValue` | `map<string, NbtTag>` | Compound |
| `intArrayValue` | `list<i32>` | Int array |
| `longArrayValue` | `list<i64>` | Long array |

A value can be `0` or empty, so in Python test which field is set with `is not None`.

## Example

```python
from testkit_harness.ttypes import BlockPosition, BlockQuery

chest = harness.getTileEntity(BlockQuery(position=BlockPosition(-2, 4, 2),
        dimensionId="minecraft:overworld"))
for item in chest.nbt["Items"].listValue:
    print(item.compoundValue["id"].stringValue, item.compoundValue["Count"].byteValue)
```

## Source and tests

- Tile entities are read by [`TileEntityInspector`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/TileEntityInspector.java) and their NBT by [`NbtConverter`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/NbtConverter.java).
- Tests: [`TileEntityInspectorTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/TileEntityInspectorTest.java), [`NbtConverterTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/NbtConverterTest.java) and [`HarnessBlockTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessBlockTest.java).
- Live check: [`check_block_interaction.py`](../../../examples/python/check_block_interaction.py).
