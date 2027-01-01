# getEntity

Reads the basic state of one entity, including its position. Back to the [harness overview](../README.md).

## Signature

```thrift
EntityInfo getEntity(1: string entity)
    throws (1: HarnessFailure failure)
```

## Choosing the entity

| `entity` | Read from | Needs |
| --- | --- | --- |
| Empty or unset | The local player, as the client sees it | `CLIENT` |
| Online player's name | The server | `LAN_SERVER` or `DEDICATED_SERVER` |
| UUID, with or without dashes | The server: an online player, or an entity loaded in any dimension | `LAN_SERVER` or `DEDICATED_SERVER` |

A missing environment is refused with `error.endpoint.unsupported_environment`. `error.entity.not_found` means no loaded entity or online player matches, and `error.world.not_loaded` means there is no local player because no world is loaded. See [Harness errors](../errors.md).

## EntityInfo fields

| Field | Type | Meaning |
| --- | --- | --- |
| `uuid` | `string` | UUID with dashes |
| `entityId` | `i32` | Network id, stable only while the entity is loaded |
| `key` | `string` | Registry name of the entity type, such as `minecraft:pig` |
| `name` | `string` | Name shown in game |
| `position` | `Vec3d` | Position of the feet |
| `yaw`, `pitch` | `double` | Look angles in Minecraft degrees; yaw is not normalised |
| `dimensionId` | `string` | Registry name of the dimension |
| `isAlive`, `isGrounded` | `bool` | Whether the entity is alive and on the ground |
| `isFlying` | `bool` | Creative flight, elytra gliding, or a flying mob off the ground |
| `properties` | `map<string, string>` | Values that depend on the kind of entity, always present |
| `boundingBox` | `BoundingBox` | Physical box, which collides with blocks |
| `clickBox` | `BoundingBox`, optional | Box the crosshair can hit; see [Clicking and colliding](#clicking-and-colliding) |
| `aimPoint` | `Vec3d`, optional | Middle of `clickBox` |
| `collisionBox` | `BoundingBox`, optional | Box other entities cannot move into |
| `isPushable` | `bool` | Whether other entities can push this one |
| `velocity` | `Vec3d` | Motion in blocks per tick |
| `eyePosition` | `Vec3d` | Position the entity looks from |
| `isCollidingHorizontally` | `bool` | Whether the last movement was stopped sideways by something solid |
| `isCollidingVertically` | `bool` | Whether the last movement was stopped up or down, including by the ground |
| `isNoClip` | `bool` | Whether the entity moves through blocks |
| `hasGravity`, `isInvisible` | `bool` | Whether gravity applies and whether the entity is invisible |
| `ticksExisted` | `i32` | Game ticks the entity has existed on the side that was read |
| `vehicleUuid` | `string`, optional | UUID of the entity being ridden |
| `passengerUuids` | `list<string>` | UUIDs of the riders |

A `BoundingBox` has a `min` and a `max` corner, both `Vec3d` in world coordinates.

## Clicking and colliding

- `clickBox` is `boundingBox` grown on every side by the entity's collision border. [raytrace](raytrace.md) uses the same box.
- `clickBox` and `aimPoint` are unset for an entity the crosshair passes through, such as a dropped item or a spectator.
- A block or another entity in front of `aimPoint`, or a distance beyond the player's reach, still prevents a click. Confirm with [raytrace](raytrace.md).
- The ender dragon is clicked through its parts, which are not listed, so the dragon itself has no `clickBox`.
- `collisionBox` is set for solid entities, such as boats. Mobs and players can be overlapped, so they have none; `isPushable` tells whether they shove each other.
- The values are those of the side that was read. A client does not keep `velocity` accurate for entities the server moves.

## Properties

Keys are lowercase snake case. A value that does not apply to an entity has no key.

| Key | Set for | Value |
| --- | --- | --- |
| `health`, `max_health` | Living entities | Decimal number, such as `10.0` |

For players, [getPlayer](get-player.md) returns this plus player-only fields.

## Flying mobs

Minecraft has no flying flag shared by all entities. Off the ground, `isFlying` is true for ghasts, phantoms, parrots, bats that are not hanging, vexes, the wither and the ender dragon. Flying mobs added by mods count only if they extend one of those classes.

## Example

```python
pig = harness.getEntity("00000000-0000-0001-0000-000000000002")
print(pig.key, pig.position.x, pig.position.y, pig.position.z)
print(float(pig.properties["health"]))
if pig.aimPoint is not None:
	require_success(harness.aimAt(AimAtRequest(target=pig.aimPoint), ACTION_WAIT_MILLIS))
```

## Source and tests

- Server lookup: [`ServerEntityAccess`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ServerEntityAccess.java)
- Local player: [`ClientEntityAccess`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientEntityAccess.java)
- Endpoint and Thrift tests, using a stand-in probe: [`HarnessPlayerTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessPlayerTest.java)
- Live integrated-server check: [`check_container_world.py`](../../../examples/python/check_container_world.py). A dedicated server has not been checked live.
