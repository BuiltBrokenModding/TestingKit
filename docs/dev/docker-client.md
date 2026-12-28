# Containerized virtual-display client and harness

This optional Docker setup launches the regular Forge development client under `Xvfb` with Mesa software rendering. Minecraft still renders frames, but no physical display is required. The container uses this project's own `testkit_harness` mod and Apache Thrift server; it does not install or rely on Minecraft Mod MCP. This is separate from the fast JUnit fake-world tests and does not replace them.

## Requirements

- Docker Engine or Docker Desktop with the Compose plugin
- Outbound network access for the initial image build and first Gradle/game launch
- A free host port `9090`

## Build and launch

In PowerShell, start the client:

```powershell
docker compose up --build
```

The first run downloads ForgeGradle dependencies and Minecraft assets and may take several minutes. Compose keeps the Gradle cache and client run directory in named volumes. The client runs in the foreground; press `Ctrl+C` to stop it.

The harness Thrift server is available from the host at `127.0.0.1:9090`. In the container it binds to all interfaces so Docker's port forwarding can reach it; Compose publishes it only on host loopback. The server uses an unframed Thrift binary protocol over plain TCP and has no authentication or TLS, so keep it on a trusted Docker network and do not publish it on a public interface.

Connect with a Thrift client generated from [`harness.thrift`](../../src/main/thrift/harness.thrift). The [harness guide](../harness/README.md#making-calls) includes a Java client example and describes the supported endpoints. The API can report readiness, startup status, active endpoints, the client screen tree, and mouse position; `setMousePosition()` can move the cursor. It does not send clicks or keyboard input and cannot capture screenshots, so use it for observing game state and cursor movement rather than full interactive UI automation.

Treat this as a manual real-client cross-check, not as an automated replacement for the JUnit suite. Use a disposable test instance rather than a valuable world save.

## Implementation notes

- `Dockerfile` installs `Xvfb`, `xauth`, Mesa, and the Linux libraries used by the Minecraft client. `llvmpipe` forces CPU-based software rendering.
- `.dockerignore` leaves local run data, Gradle caches, IDE configuration, and scratch files out of the build context.
- `compose.yaml` persists Gradle and game state in named volumes and binds the Thrift port to host loopback only.
- The client run configuration sets `testkit.harness.thrift.bind` to `0.0.0.0` only for this container; ordinary project launches bind to loopback by default.

The image has not been built or smoke-tested in this environment because Docker is unavailable. Confirm client startup and a Thrift `getStatus()`/`isReady()` call on the exact Forge/LWJGL stack before relying on this setup in CI.