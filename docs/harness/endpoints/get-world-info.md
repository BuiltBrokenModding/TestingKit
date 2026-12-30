# getWorldInfo

Returns the current server's overworld settings and game-rule values. Back to the [harness overview](../README.md).

## Signature

```thrift
WorldSnapshot getWorldInfo() throws (1: EndpointUnavailable unavailable)
```

Takes no arguments. It is available when `LAN_SERVER` or `DEDICATED_SERVER` is active; a client at the main menu cannot call it. If the server has not loaded its overworld yet, the response has `loaded=false`, unset world settings, and an empty `gameRules` map. See [getEndpoints](get-endpoints.md).

## WorldSnapshot fields

Source: [`harness.thrift`](../../../protocol/harness.thrift).

| Field | Type | Meaning |
| --- | --- | --- |
| `loaded` | `bool` | `true` when the overworld is loaded |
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

The settings come from the server's overworld `WorldInfo`. Game-rule values are serialized as strings, including boolean rules such as `doDaylightCycle` and integer rules such as `randomTickSpeed`.

## Example

```java
WorldSnapshot world = client.getWorldInfo();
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
- The tests use a stand-in probe; this endpoint has not been verified against a live integrated or dedicated server.