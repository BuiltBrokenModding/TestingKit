# getWorldInfo

Returns settings and current game-rule values for one server dimension selected by registry name. It never substitutes the overworld for a missing or unloaded dimension. Back to the [harness overview](../README.md).

## Signature

```thrift
WorldSnapshot getWorldInfo(1: string dimensionId) throws (1: EndpointUnavailable unavailable)
```

`dimensionId` is the dimension's registry name, such as `minecraft:the_nether` or `mod:moon`. The endpoint is available when `LAN_SERVER` or `DEDICATED_SERVER` is active; a client-only process cannot call it. If the requested dimension is not loaded or is unknown, the response has `loaded=false`, includes the requested `dimensionId`, and has no world settings and an empty `gameRules` map. Use [getWorlds](get-worlds.md) to list registered dimensions, including unloaded ones. In single-player, use [getCurrentPlayerWorld](get-current-player-world.md) to get the player's dimension ID. See [getEndpoints](get-endpoints.md).

## WorldSnapshot fields

Source: [`harness.thrift`](../../../protocol/harness.thrift).

| Field | Type | Meaning |
| --- | --- | --- |
| `loaded` | `bool` | `true` when the requested server dimension is loaded |
| `worldName` | `optional string` | Name saved for the world |
| `gameMode` | `optional string` | Default world game mode; per-player overrides are not included |
| `difficulty` | `optional string` | Saved difficulty enum name |
| `hardcore` | `optional bool` | Whether the world is hardcore |
| `commandsAllowed` | `optional bool` | Whether commands are allowed by the world settings |
| `generateStructures` | `optional bool` | Whether the world settings enable generated structures |
| `difficultyLocked` | `optional bool` | Whether the world difficulty is locked |
| `worldType` | `optional string` | Generator/world type name |
| `generatorOptions` | `optional string` | Generator options in Minecraft NBT string form |
| `seed` | `optional i64` | World seed |
| `gameRules` | `map<string,string>` | Current values for all registered game rules, keyed by rule name |
| `dimensionId` | `optional string` | Registry name identifying the selected dimension |

The settings come from the selected server world. Game-rule values are serialized as strings, including boolean rules such as `doDaylightCycle` and integer rules such as `randomTickSpeed`.

To update one of these values on a loaded server dimension, use [setGameRule](set-game-rule.md).

## Example

```java
WorldSnapshot world = client.getWorldInfo("minecraft:the_nether");
if (world.isLoaded())
{
	System.out.println("World: " + world.getWorldName());
	System.out.println("Default mode: " + world.getGameMode());
	System.out.println("Daylight cycle: " + world.getGameRules().get("doDaylightCycle"));
}
```

## Source and tests

- Handler and thread dispatch: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`ForgeEnvironmentProbe`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ForgeEnvironmentProbe.java)
- Availability and Thrift round-trip tests: [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)
- Live integrated-server check using Podman: [`check_container_world.py`](../../../examples/python/check_container_world.py)