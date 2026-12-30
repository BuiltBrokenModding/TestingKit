# getEntity

Reads the basic state of one entity, including its position. Back to the [harness overview](../README.md).

## Signature

```thrift
EntityInfo getEntity(1: string entity)
    throws (1: EndpointUnavailable unavailable, 2: InvalidWorldRequest invalidRequest)
```

## Choosing the entity

| `entity` | Read from | Needs |
| --- | --- | --- |
| Empty or unset | The local player, as the client sees it | `CLIENT` |
| Online player's name | The server | `LAN_SERVER` or `DEDICATED_SERVER` |
| UUID, with or without dashes | The server: an online player, or an entity loaded in any dimension | `LAN_SERVER` or `DEDICATED_SERVER` |

A missing environment is refused with `EndpointUnavailable`. `InvalidWorldRequest` means no loaded entity or online player matches, or there is no local player because no world is loaded.

## EntityInfo fields

| Field | Type | Meaning |
| --- | --- | --- |
| `uuid` | `string` | UUID with dashes |
| `entityId` | `i32` | Network id, stable only while the entity is loaded |
| `type` | `string` | Registry name, such as `minecraft:pig` |
| `displayName` | `string` | Name shown in game |
| `position` | `Vec3d` | Position of the feet |
| `yaw`, `pitch` | `double` | Look angles in Minecraft degrees; yaw is not normalised |
| `dimensionId` | `string` | Registry name of the dimension |
| `alive`, `onGround` | `bool` | Current state |
| `health`, `maxHealth` | `double` | Set for living entities only |

For players, [getPlayer](get-player.md) returns this plus player-only fields.

## Example

```python
pig = harness.getEntity("00000000-0000-0001-0000-000000000002")
print(pig.type, pig.position.x, pig.position.y, pig.position.z)
```

## Source and tests

- Server lookup: [`ServerEntityAccess`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ServerEntityAccess.java)
- Local player: [`ClientEntityAccess`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientEntityAccess.java)
- Endpoint and Thrift tests, using a stand-in probe: [`HarnessPlayerTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessPlayerTest.java)
- Live integrated-server check: [`check_container_world.py`](../../../examples/python/check_container_world.py). A dedicated server has not been checked live.
