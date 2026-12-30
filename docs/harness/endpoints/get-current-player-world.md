# getCurrentPlayerWorld

Returns a snapshot of the physical client's current player world, including its dimension ID, saved world settings and current game-rule values. Back to the [harness overview](../README.md).

## Signature

```thrift
WorldSnapshot getCurrentPlayerWorld() throws (1: EndpointUnavailable unavailable)
```

Takes no arguments. It is available in `CLIENT`, including a client that is also hosting an integrated server. If no player world is active (for example, at the main menu), `loaded` is false and the world settings are unset. It is unavailable on a dedicated server. See [getEndpoints](get-endpoints.md).

The snapshot uses the same fields as [getWorldInfo](get-world-info.md), and includes `dimensionId` so an integrated-server caller can request the authoritative server snapshot for that dimension.

## Example

```java
WorldSnapshot playerWorld = client.getCurrentPlayerWorld();
if (playerWorld.isLoaded())
{
	WorldSnapshot serverWorld = client.getWorldInfo(playerWorld.getDimensionId());
	System.out.println("Player dimension: " + serverWorld.getDimensionId());
}
```

The example's `getWorldInfo` call requires `LAN_SERVER` or `DEDICATED_SERVER`; a client connected to a remote server can use its player snapshot but cannot query the remote server through this local harness.

## Source and tests

- Client-thread read: [`ClientLoadCheck`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientLoadCheck.java)
- Availability and handler tests: [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)
- The tests use a stand-in probe; this endpoint has not been verified in a live client.