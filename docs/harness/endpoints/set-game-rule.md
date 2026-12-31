# setGameRule

Sets one registered game rule on a specific loaded server dimension. It never defaults to the Overworld. Back to the [harness overview](../README.md).

## Signature

```thrift
OperationResult setGameRule(1: string dimensionId, 2: string ruleName, 3: string value, 4: i32 waitMillis)
    throws (1: HarnessFailure failure)
```

`dimensionId` is the dimension's registry name, such as `minecraft:the_nether`. `ruleName` is a registered game-rule name, such as `doDaylightCycle` or `doWeatherCycle`. Supply `value` in the string form accepted by that rule (for example, `true` or `false` for Boolean rules). The endpoint is available when `LAN_SERVER` or `DEDICATED_SERVER` is active; a client-only process cannot call it.

`waitMillis` and the returned `OperationResult` are described in [operation results](wait-for-operation.md#operation-results). The update runs on the Minecraft server thread.

## Result

The payload is `gameRule`, a `GameRuleResult`:

| Field | Meaning |
| --- | --- |
| `ruleName` | The rule that was set |
| `previousValue` | Value before the call |
| `currentValue` | Value after the call |
| `changed` | `false` when the rule already had the value |

## Errors

Besides the [common keys](wait-for-operation.md#errors), the call throws `HarnessFailure` with `error.server.not_running` or `error.server.stopping`. A `FAILED` result changes nothing and has one of:

- `error.dimension.unknown` or `error.dimension.not_loaded` (`details.dimensionId`)
- `error.gamerule.unknown` (`details.ruleName`)
- `error.gamerule.invalid_value` (`details.ruleName`, `details.value`)
- `error.request.invalid`: an argument is missing

## Example

`requireSuccess` in the Java example is the helper in [Recommended usage](../usage.md#java).

```java
OperationResult result = client.setGameRule("minecraft:the_nether", "doDaylightCycle", "false", 2000);
GameRuleResult rule = requireSuccess("setGameRule", result).getGameRule();
System.out.println(rule.getPreviousValue() + " -> " + rule.getCurrentValue());
```

```python
from harness_client import ACTION_WAIT_MILLIS, require_success

result = harness.setGameRule("minecraft:the_nether", "doDaylightCycle", "false", ACTION_WAIT_MILLIS)
rule = require_success(result, "setGameRule").gameRule
print(rule.previousValue, "->", rule.currentValue, rule.changed)
```

For Python checks, `HarnessSteps` provides `turn_off_weather(dimension_id)` and `turn_off_day_cycle(dimension_id)`, which return the `GameRuleResult`. These helpers disable future weather and daylight changes in the explicitly selected dimension; they do not clear current weather or reset time. In a single-player client, `getCurrentPlayerWorld()` gives the player's dimension ID to pass to either helper. See [Python helpers](../python-helpers.md#steps).

## Source and tests

- Server-thread dispatch and dimension lookup: [`ForgeEnvironmentProbe`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ForgeEnvironmentProbe.java)
- Rule validation and mutation: [`GameRuleUpdater`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/GameRuleUpdater.java)
- Rule validation tests: [`GameRuleUpdaterTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/GameRuleUpdaterTest.java)
- Endpoint and Thrift round-trip tests: [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)
- Live integrated-server check using Podman: [`check_container_world.py`](../../../examples/python/check_container_world.py)