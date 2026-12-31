# isReady

Reports whether the game has fully loaded. Back to the [harness overview](../README.md).

## Signature

```thrift
bool isReady() throws (1: HarnessFailure failure)
```

Takes no arguments and returns a boolean. It can be called as soon as the server is listening, and still answers while the game is stopping. It works in every environment; if an environment ever stops supporting it, the call is refused with `error.endpoint.unsupported_environment`. See [getEndpoints](get-endpoints.md).

## Result

| Value | Meaning |
| --- | --- |
| `false` | The game is still loading |
| `true` | The game has finished loading |

## What "ready" means

Source: [`GameLoadState`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/GameLoadState.java) and [`ClientLoadCheck`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientLoadCheck.java).

- Forge's `FMLLoadCompleteEvent` must have fired. The harness records this as the `LOAD_COMPLETE` phase.
- On the client, the game's loading overlay must also be gone.
- On a dedicated server there is no overlay, so only the load-complete event counts.

Once the game is ready it stays ready. `true` does not mean the client is at the main menu, and it does not mean loading succeeded: a failed load can also leave the game showing an error screen. Use [getScreen](get-screen.md) to inspect the active screen and [getStatus](get-status.md) for the `loadingFailed` flag.

## Example

```java
boolean ready = client.isReady();
```

In one `runClient` launch the call answered `false` while loading and `true` about 7 seconds later. Timing depends on the machine and the mods loaded.

## Source and tests

- Handler: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java)
- Test: [`HarnessThriftServerTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessThriftServerTest.java)
