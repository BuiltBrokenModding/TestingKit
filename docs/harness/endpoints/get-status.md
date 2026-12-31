# getStatus

Reports how far the game has got in starting up. Back to the [harness overview](../README.md).

## Signature

```thrift
GameStatus getStatus() throws (1: HarnessFailure failure)
```

Takes no arguments. It can be called as soon as the harness mod has been constructed, so it also works during loading, before the game reaches the main menu. It still answers after mod loading failed and while the game is stopping. It works in every environment; if an environment ever stops supporting it, the call is refused with `error.endpoint.unsupported_environment`. See [getEndpoints](get-endpoints.md).

## GameStatus fields

Source: [`harness.thrift`](../../../protocol/harness.thrift).

| Field | Type | Meaning |
| --- | --- | --- |
| `ready` | `bool` | Same value as [isReady](is-ready.md) |
| `phase` | `string` | Latest phase seen by the harness, or `UNKNOWN` if none is recorded yet |
| `side` | `string` | `CLIENT` or `DEDICATED_SERVER` |
| `jvmUptimeMillis` | `i64` | Milliseconds since the JVM started |
| `phases` | `list<PhaseTransition>` | Every phase change seen so far, oldest first |
| `startupMessages` | `list<StartupMessage>` | Forge's own startup progress messages, oldest first |
| `loadingFailed` | `bool` | `true` when Forge reported that mod loading failed |
| `loadingWarnings` | `i32` | Number of mod loading warnings Forge has recorded |

### PhaseTransition

| Field | Type | Meaning |
| --- | --- | --- |
| `phase` | `string` | Phase name |
| `epochMillis` | `i64` | Wall-clock time of the change, in milliseconds since the Unix epoch |
| `millisSinceJvmStart` | `i64` | Milliseconds between JVM start and the change |

### StartupMessage

| Field | Type | Meaning |
| --- | --- | --- |
| `text` | `string` | The text of the message, as shown on Forge's loading screen |
| `ageMillis` | `i64` | Milliseconds between the message being recorded and the status being taken |

## Phases

Source: [`GamePhase`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/GamePhase.java) and [`TestHarnessMod`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/TestHarnessMod.java). The names are part of the wire API.

| Phase | Recorded when |
| --- | --- |
| `MOD_CONSTRUCT` | The harness mod class is constructed |
| `REGISTRIES_CREATED` | Forge fires `RegistryEvent.NewRegistry` |
| `REGISTRY_POPULATION` | Forge starts filling registries (the block registry event) |
| `COMMON_SETUP` | `FMLCommonSetupEvent` |
| `SIDED_SETUP` | `FMLClientSetupEvent` on the client, `FMLDedicatedServerSetupEvent` on a dedicated server |
| `ENQUEUE_IMC` | `InterModEnqueueEvent` |
| `PROCESS_IMC` | `InterModProcessEvent` |
| `LOAD_COMPLETE` | `FMLLoadCompleteEvent`; mod loading is finished |
| `MAIN_MENU` | Client only: the main menu screen is opened |
| `SERVER_STARTING` | A server, dedicated or integrated, is starting |
| `SERVER_STARTED` | A server, dedicated or integrated, finished starting |

Repeated events for the current phase are ignored, so each change appears once in `phases`. `MAIN_MENU` was reached about 51 seconds after JVM start in one recorded `runClient` run; the time varies by machine.

## What is not covered

- The harness is a mod, so `MOD_CONSTRUCT` is the earliest phase it can record. Anything before that, such as mod discovery, appears only in `startupMessages` and in `jvmUptimeMillis`. Catching it as a phase would need a ModLauncher service or coremod, which is not built.
- `startupMessages` are what Forge's `StartupMessageManager` has recorded. A recorded `runClient` run returned 29 of them; the count is Forge's and varies.
- A client that connects late still sees earlier phases in `phases`, because the history is kept.
- Screen identity and children are available from the client-only [getScreen](get-screen.md) endpoint, not from `GameStatus`.

## Failure state

`loadingFailed` is `true` only when Forge's loading-error screen lists real errors. A warnings-only error screen reports `loadingFailed=false` and a non-zero `loadingWarnings`. The case where the screen holds real errors has not been triggered in a live run, and the reflection that reads Forge's error list is not unit tested. See [`ClientLoadCheck`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientLoadCheck.java). On a dedicated server the value comes from `ServerModLoader.hasErrors()`.

## Example

```java
GameStatus status = client.getStatus();
System.out.println(status.getPhase() + " ready=" + status.isReady());
for (PhaseTransition transition : status.getPhases())
{
	System.out.println(transition.getPhase() + " +" + transition.getMillisSinceJvmStart() + "ms");
}
```

## Source and tests

- Handler: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java)
- Phase recording: [`GamePhaseTracker`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/GamePhaseTracker.java)
- Forge startup values: [`ForgeEnvironmentProbe`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ForgeEnvironmentProbe.java)
- Tests: [`HarnessStatusTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessStatusTest.java), [`GamePhaseTrackerTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/GamePhaseTrackerTest.java), [`ForgeEnvironmentProbeTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/ForgeEnvironmentProbeTest.java)
