# scanEntities

Finds entities in a box. Back to the [harness overview](../README.md).

## Signature

```thrift
EntityScanResult scanEntities(1: EntityScanRequest request)
    throws (1: HarnessFailure failure)
```

## EntityScanRequest fields

| Field | Type | Meaning |
| --- | --- | --- |
| `start`, `end` | `Vec3d` | Inclusive corners, in any order; each horizontal side at most 512 blocks |
| `keys` | `list<string>`, optional | Only these entity types; `minecraft:` may be left out |
| `names` | `list<string>`, optional | Only entities shown in game under one of these names, matched exactly |
| `properties` | `map<string, string>`, optional | Only entities whose [properties](get-entity.md#properties) have all these values |
| `maxResults` | `i32`, optional | `1` to `32768`, default `1024` |
| `player`, `dimensionId` | `string`, optional | World to read, as in [getBlock](get-block.md#blockquery-fields) |

An entity is inside the box when the position of its feet is. The player whose world is read is returned too when inside.

## EntityScanResult fields

| Field | Type | Meaning |
| --- | --- | --- |
| `entities` | `list<EntityInfo>` | Matches as [EntityInfo](get-entity.md#entityinfo-fields), nearest to the center of the box first |
| `scanned` | `i32` | Entities inside the box, before filtering |
| `unloadedChunks` | `i32` | Chunks the box covers that are not loaded; their entities are missing and a scan never loads them |
| `truncated` | `bool` | More entities matched than `maxResults`; the nearest are kept |

A client world only holds the entities the server has sent to it. Read from a server with `player` or `dimensionId` to see the rest of the loaded entities.

## Errors

The call throws `HarnessFailure` with the keys of [getBlock](get-block.md#errors). `error.request.invalid` also covers a missing corner, a coordinate more than 30000000 from the origin, a horizontal side over 512 blocks and `maxResults` out of range.

## Example

```python
from testkit_harness.ttypes import EntityScanRequest, Vec3d

result = harness.scanEntities(EntityScanRequest(start=Vec3d(-8, 0, -8), end=Vec3d(8, 16, 8), keys=["pig"]))
for entity in result.entities:
    print(entity.uuid, entity.position)
```

To search around the local player, use [`HarnessEntities`](../python-helpers.md#entities).

## Source and tests

- Boxes are searched by [`EntityScanner`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EntityScanner.java).
- Tests: [`EntityScannerTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/EntityScannerTest.java) and [`HarnessEntityScanTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEntityScanTest.java).
- Live check: [`check_container_world.py`](../../../examples/python/check_container_world.py). A dedicated server has not been checked live.
