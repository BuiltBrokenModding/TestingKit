# Live-game harness

The harness is a Forge mod inside this library. When enabled, it runs an Apache Thrift server in the game process so an external test runner can ask the game what state it is in. The service definition is [`harness.thrift`](../../src/main/thrift/harness.thrift).

The harness is separate from the fast fake-world helpers in [Test environment](../features/test-environment.md). It talks to a real Forge client or dedicated server, so it is slower to start and is not part of the `test` task.

## Endpoints

| Endpoint | Returns | Use it to | Guide |
| --- | --- | --- | --- |
| `isReady()` | `bool` | Wait until the game has finished loading | [isReady](endpoints/is-ready.md) |
| `getStatus()` | `GameStatus` | See how far startup has got, and why it failed or is slow | [getStatus](endpoints/get-status.md) |
| `getScreen()` | `ScreenInfo` | Inspect the active client screen and its child UI items | [getScreen](endpoints/get-screen.md) |
| `getMousePosition()` | `MousePosition` | Read the mouse cursor in GUI-scaled coordinates | [getMousePosition](endpoints/get-mouse-position.md) |
| `setMousePosition(x, y)` | `void` | Move the mouse cursor in GUI-scaled coordinates | [setMousePosition](endpoints/set-mouse-position.md) |
| `getEndpoints()` | `EndpointCatalog` | Find out which calls work in the current environment (client, LAN server, dedicated server) | [getEndpoints](endpoints/get-endpoints.md) |

### Where calls work

Each endpoint declares the environments it supports: `CLIENT`, `LAN_SERVER` (a client hosting an integrated server) and `DEDICATED_SERVER`. Call `getEndpoints()` first to get the active environments and, per endpoint, whether it is usable now. A call that cannot work in the active environments is refused with the `EndpointUnavailable` exception. `getScreen()`, `getMousePosition()` and `setMousePosition()` are client-only; the other calls work in every environment. See [getEndpoints](endpoints/get-endpoints.md).

## Starting the harness

The mod id is `testkit_harness` and the entry point is [`TestHarnessMod`](../../src/main/java/com/builtbroken/mc/testing/harness/TestHarnessMod.java). The Thrift server only starts when the system property `testkit.harness.thrift.port` is set to a port number. Without it the mod loads and does nothing. It binds to the loopback interface by default; set `testkit.harness.thrift.bind` to an IP address or hostname to select a different interface.

This project's own Forge run configurations in [`build.gradle`](../../build.gradle) set the port and default bind address:

| Run task | Port |
| --- | --- |
| `.\gradlew.bat runClient` | 9090 |
| `.\gradlew.bat runServer` | 9091 |

`runServer` needs the Minecraft EULA accepted before a dedicated server will start. It has not been run with the harness.

Both run tasks bind to loopback by default. Pass `-PtestkitHarnessBind=<address>` to override the bind address, for example `-PtestkitHarnessBind=0.0.0.0` in a container whose port is published only on a trusted host interface. The Thrift protocol has no authentication or TLS.

To use the harness from another mod workspace, put the TestKit jar on the game's classpath and add the port property to that workspace's run configuration, for example `property 'testkit.harness.thrift.port', '9090'`. Optionally set `property 'testkit.harness.thrift.bind', '127.0.0.1'` to control which interface it listens on.

### When the server is available

- The server starts in the mod constructor, the earliest point mod code runs. See [`TestHarnessMod`](../../src/main/java/com/builtbroken/mc/testing/harness/TestHarnessMod.java).
- Until then nothing is listening and a connection is refused. A test runner that launches the game must retry the connection.
- By default the server listens on the loopback interface only, so it cannot be reached from another machine. Override `testkit.harness.thrift.bind` only when remote access is needed; for containers, bind internally and publish the port only to a trusted host interface. The protocol has no authentication or TLS. See [`HarnessThriftServer`](../../src/main/java/com/builtbroken/mc/testing/harness/HarnessThriftServer.java).
- It runs on a daemon thread and stops when the game exits.

## Making calls

The server uses the Thrift binary protocol over a plain TCP socket, with no framing and no TLS. This is the default of Thrift's `TThreadPoolServer`, which `HarnessThriftServer` uses. A client must use the same protocol and transport.

### From Java

Add `org.apache.thrift:libthrift` at the version in `thriftVersion` in [`gradle.properties`](../../gradle.properties), plus the TestKit jar, which contains the generated `HarnessService` client. A client does not need Forge on its classpath.

```java
try (TTransport transport = new TSocket("127.0.0.1", 9090, 3000))
{
	transport.open();
	HarnessService.Client client = new HarnessService.Client(new TBinaryProtocol(transport));
	boolean ready = client.isReady();
	GameStatus status = client.getStatus();
	ScreenInfo screen = client.getScreen();
	MousePosition mouse = client.getMousePosition();
	client.setMousePosition(mouse.getX(), mouse.getY());
}
```

The classes are in `com.builtbroken.mc.testing.harness.thrift`; the `TSocket` argument `3000` is the connect and read timeout in milliseconds. Open a new connection per poll, or reuse one, as suits the runner.

### From another language

Generate a client from [`harness.thrift`](../../src/main/thrift/harness.thrift) with the Thrift compiler for your language, then connect to `127.0.0.1` with the binary protocol and an unframed socket transport. The compiler version should match `thriftVersion` in `gradle.properties`.

### Waiting for the game

1. Start the game process.
2. Retry connecting until the connection succeeds.
3. Poll `isReady()` until it returns `true`, or give up after a timeout and read `getStatus()` to report where loading stopped.
4. Call `getEndpoints()` to skip any call that is not available in this environment; use `getScreen()`, `getMousePosition()`, and `setMousePosition()` only when `CLIENT` is active.

## Regenerating the Java client

The generated Java is checked in under `src/generated/java`. The `generateThrift` Gradle task regenerates it when `harness.thrift` changes and a compiler is available. See the header of [`harness.thrift`](../../src/main/thrift/harness.thrift) and [`gradle/thrift.gradle`](../../gradle/thrift.gradle) for how the compiler is found.

## Tests

- [`HarnessThriftServerTest`](../../src/test/java/com/builtbroken/mc/testing/harness/HarnessThriftServerTest.java) calls `isReady` over a real loopback socket.
- [`HarnessStatusTest`](../../src/test/java/com/builtbroken/mc/testing/harness/HarnessStatusTest.java) calls `getStatus` over a real loopback socket.
- [`HarnessScreenTest`](../../src/test/java/com/builtbroken/mc/testing/harness/HarnessScreenTest.java) calls `getScreen` over a real loopback socket.
- [`HarnessMouseTest`](../../src/test/java/com/builtbroken/mc/testing/harness/HarnessMouseTest.java) verifies mouse endpoints and their Thrift wire round-trip.
- [`HarnessEndpointsTest`](../../src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java) covers the endpoint catalog and the refusal of calls, including over a real socket.
- These tests use stand-ins for Forge, so they do not prove behavior in a running game. `isReady` and `getStatus` were also checked against a real `runClient` launch, polling until the main menu.
