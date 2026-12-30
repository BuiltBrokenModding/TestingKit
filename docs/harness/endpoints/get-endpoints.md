# getEndpoints

Lists every harness endpoint, the environments it works in, and whether it can be called right now. Back to the [harness overview](../README.md).

## Signature

```thrift
EndpointCatalog getEndpoints()
```

Takes no arguments. It is available in every environment and is never refused, so a test runner can always use it to ask which other calls work. Source: [`harness.thrift`](../../../protocol/harness.thrift).

## Environments

Source: [`HarnessEnvironment`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessEnvironment.java) and [`ForgeEnvironmentProbe`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ForgeEnvironmentProbe.java). The names are part of the wire API.

| Environment | Active when |
| --- | --- |
| `CLIENT` | The process is a physical Minecraft client |
| `LAN_SERVER` | The client is hosting an integrated server, that is, a single-player world is loaded. The same server is the one that can be opened to LAN |
| `DEDICATED_SERVER` | The process is a dedicated server |

A client is always `CLIENT`, and is also `LAN_SERVER` while a world is loaded. A dedicated server is only `DEDICATED_SERVER`. Activity is checked on every call, so the list changes as the client opens and closes worlds.

`LAN_SERVER` means any hosted integrated server, not only a world that has already been opened to LAN, because server-side calls already work in a single-player world. A call that needs the world to be shared on the LAN would need its own check.

## EndpointCatalog fields

| Field | Type | Meaning |
| --- | --- | --- |
| `activeEnvironments` | `list<string>` | Environments active right now, in the order of the table above |
| `endpoints` | `list<EndpointInfo>` | One entry per endpoint, see below |

### EndpointInfo

| Field | Type | Meaning |
| --- | --- | --- |
| `name` | `string` | Method name, for example `isReady` |
| `description` | `string` | One-line description |
| `supportedEnvironments` | `list<string>` | Environments the endpoint works in |
| `available` | `bool` | `true` when at least one supported environment is active now |
| `unavailableReason` | `string` | Why it cannot be used now; empty when `available` is `true` |

## Calling an unavailable endpoint

[`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java) checks the [`EndpointRegistry`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EndpointRegistry.java) before running a call. A call the active environments do not support is refused with the Thrift exception `EndpointUnavailable`, which carries the endpoint name and the reason. `isReady`, `getStatus`, `getCurrentPlayerWorld`, `getWorldInfo`, `getWorlds`, `getScreen`, `getMousePosition`, `setMousePosition`, `sendMouseButtonEvent`, `clickMouseButton`, `sendKeyEvent`, `clickKey`, `typeText`, `getWindowFocus`, `setWindowFocus`, `clearWindowFocus`, `takeScreenshot`, and `takeScreenshotRegion` declare it. A call is only gated if its handler method asks the registry, so a new endpoint needs both a registry entry and that check.

## What is covered today

`isReady`, `getStatus`, and `getEndpoints` are supported in all three environments. `getCurrentPlayerWorld` is supported in `CLIENT` (including a client that also has `LAN_SERVER` active). `getWorldInfo` and `getWorlds` are supported in `LAN_SERVER` and `DEDICATED_SERVER`. `getScreen`, `getMousePosition`, `setMousePosition`, `sendMouseButtonEvent`, `clickMouseButton`, `sendKeyEvent`, `clickKey`, `typeText`, `getWindowFocus`, `setWindowFocus`, `clearWindowFocus`, `takeScreenshot`, and `takeScreenshotRegion` are supported only in `CLIENT` and are unavailable on a dedicated server.

`teleportPlayer` is supported in `LAN_SERVER` and `DEDICATED_SERVER`. `getEntity`, `getPlayer`, `getPlayerAim`, `setPlayerAim`, `aimAt`, `getBlock`, `scanBlocks` and `raytrace` are listed for all three, and also refuse a call whose [argument needs another environment](get-entity.md#choosing-the-entity).

## Example

```java
EndpointCatalog catalog = client.getEndpoints();
System.out.println("Active: " + catalog.getActiveEnvironments());
for (EndpointInfo info : catalog.getEndpoints())
{
	if (!info.isAvailable())
	{
		System.out.println("Skip " + info.getName() + ": " + info.getUnavailableReason());
	}
}
```

## Source and tests

- Registry and catalog: [`EndpointRegistry`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EndpointRegistry.java), [`EndpointDefinition`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EndpointDefinition.java)
- Tests: [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java), which uses a stand-in probe and a restricted registry, so it does not prove detection in a running game.
- A live `runClient` launch answered this call during loading with `CLIENT` active and every endpoint listed for all three environments. The `LAN_SERVER` case (a loaded world) and a dedicated server have not been checked live.
