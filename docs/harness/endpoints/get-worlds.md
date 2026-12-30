# getWorlds

Lists registered server dimensions and whether each one is currently loaded. Back to the [harness overview](../README.md).

## Signature

```thrift
list<WorldReference> getWorlds() throws (1: EndpointUnavailable unavailable)
```

Takes no arguments. It is available when `LAN_SERVER` or `DEDICATED_SERVER` is active. The list includes registered dimension types even when their server world is not currently loaded, and is sorted by dimension ID. See [getEndpoints](get-endpoints.md).

## WorldReference fields

Source: [`harness.thrift`](../../../protocol/harness.thrift).

| Field | Type | Meaning |
| --- | --- | --- |
| `dimensionId` | `string` | Dimension registry name, for example `minecraft:the_nether` |
| `loaded` | `bool` | Whether the server currently has this dimension loaded |

Use a listed `dimensionId` with [getWorldInfo](get-world-info.md). An unloaded entry can be queried, but its snapshot will have `loaded=false` and no settings or game rules until the server loads it.

## Example

```java
for (WorldReference world : client.getWorlds())
{
	System.out.println(world.getDimensionId() + " loaded=" + world.isLoaded());
}
```

## Source and tests

- Registry enumeration and server-thread dispatch: [`ForgeEnvironmentProbe`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ForgeEnvironmentProbe.java)
- Availability and Thrift round-trip tests: [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)
- Live integrated-server check using Podman: [`check_container_world.py`](../../../examples/python/check_container_world.py)