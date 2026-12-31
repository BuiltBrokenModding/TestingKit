# scanBlocks

Finds blocks in an area. Back to the [harness overview](../README.md).

## Signature

```thrift
BlockScanResult scanBlocks(1: BlockScanRequest request)
    throws (1: HarnessFailure failure)
```

## BlockScanRequest fields

| Field | Type | Meaning |
| --- | --- | --- |
| `start`, `end` | `BlockPosition` | Inclusive corners, in any order; at most 32768 positions |
| `keys` | `list<string>`, optional | Only these registry names; `minecraft:` may be left out |
| `properties` | `map<string, string>`, optional | Only blocks whose state has all these values |
| `includeAir` | `bool`, optional | Return air too; air is also returned when `keys` asks for it |
| `maxResults` | `i32`, optional | `1` to `32768`, default `1024` |
| `player`, `dimensionId` | `string`, optional | World to read, as in [getBlock](get-block.md#blockquery-fields) |

## BlockScanResult fields

| Field | Type | Meaning |
| --- | --- | --- |
| `blocks` | `list<BlockInfo>` | Matches as [BlockInfo](get-block.md#blockinfo-fields), ordered by `y`, then `z`, then `x` |
| `scanned` | `i32` | Loaded positions looked at |
| `unloaded` | `i32` | Positions skipped because the chunk is not loaded; chunks are never loaded by a scan |
| `truncated` | `bool` | More blocks matched than `maxResults` |

## Errors

The call throws `HarnessFailure` with the keys of [getBlock](get-block.md#errors). `error.request.invalid` also covers an area of more than 32768 positions and `maxResults` out of range.

## Example

```python
from testkit_harness.ttypes import BlockPosition, BlockScanRequest

result = harness.scanBlocks(BlockScanRequest(start=BlockPosition(-5, 4, -5), end=BlockPosition(5, 8, 5),
        keys=["chest"]))
for block in result.blocks:
    print(block.position, block.properties)
```

## Source and tests

- Areas are searched by [`BlockScanner`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/BlockScanner.java).
- Tests: [`BlockScannerTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/BlockScannerTest.java) and [`HarnessBlockTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessBlockTest.java).
- Live check: [`check_block_interaction.py`](../../../examples/python/check_block_interaction.py).
