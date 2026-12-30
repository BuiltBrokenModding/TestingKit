# setGameRule

Sets one registered game rule on a specific loaded server dimension. It never defaults to the Overworld. Back to the [harness overview](../README.md).

## Signature

```thrift
bool setGameRule(1: string dimensionId, 2: string ruleName, 3: string value)
    throws (1: EndpointUnavailable unavailable)
```

`dimensionId` is the dimension's registry name, such as `minecraft:the_nether`. `ruleName` is a registered game-rule name, such as `doDaylightCycle` or `doWeatherCycle`. Supply `value` in the string form accepted by that rule (for example, `true` or `false` for Boolean rules). The endpoint is available when `LAN_SERVER` or `DEDICATED_SERVER` is active; a client-only process cannot call it.

The result is `true` when the selected rule accepts and stores the value. It is `false` when the dimension is not loaded, the rule is unknown, or the value is invalid. The update runs on the Minecraft server thread. Use [getWorldInfo](get-world-info.md) to read the server's value afterwards.

## Example

```java
boolean disabled = client.setGameRule("minecraft:the_nether", "doDaylightCycle", "false");
if (!disabled)
{
	System.out.println("The Nether was not loaded or the rule update was rejected");
}
```

For Python checks, `HarnessSteps` provides `turn_off_weather(dimension_id)` and `turn_off_day_cycle(dimension_id)`. These helpers disable future weather and daylight changes in the explicitly selected dimension; they do not clear current weather or reset time. In a single-player client, `getCurrentPlayerWorld()` gives the player's dimension ID to pass to either helper. See [Python helpers](../python-helpers.md#steps).

## Source and tests

- Server-thread dispatch and dimension lookup: [`ForgeEnvironmentProbe`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ForgeEnvironmentProbe.java)
- Rule validation and mutation: [`GameRuleUpdater`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/GameRuleUpdater.java)
- Rule validation tests: [`GameRuleUpdaterTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/GameRuleUpdaterTest.java)
- Endpoint and Thrift round-trip tests: [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)
- Live integrated-server check using Podman: [`check_container_world.py`](../../../examples/python/check_container_world.py)