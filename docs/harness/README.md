# Live-game harness

The harness is a Forge mod inside this library. When enabled, it runs an Apache Thrift server in the game process so an external test runner can ask the game what state it is in. The service definition is [`harness.thrift`](../../protocol/harness.thrift).

The harness is separate from the fast fake-world helpers in [Test environment](../features/test-environment.md). It talks to a real Forge client or dedicated server, so it is slower to start and is not part of the `test` task.

## Endpoints

| Endpoint | Returns | Use it to | Guide |
| --- | --- | --- | --- |
| `isReady()` | `bool` | Wait until the game has finished loading | [isReady](endpoints/is-ready.md) |
| `getStatus()` | `GameStatus` | See how far startup has got, and why it failed or is slow | [getStatus](endpoints/get-status.md) |
| `getCurrentPlayerWorld()` | `WorldSnapshot` | Read the local player's current world settings and game rules | [getCurrentPlayerWorld](endpoints/get-current-player-world.md) |
| `getWorldInfo(dimensionId)` | `WorldSnapshot` | Read a selected server dimension's settings and game rules | [getWorldInfo](endpoints/get-world-info.md) |
| `getWorlds()` | `list<WorldReference>` | List registered server dimensions and whether each is loaded | [getWorlds](endpoints/get-worlds.md) |
| `setGameRule(dimensionId, ruleName, value, waitMillis)` | `OperationResult` | Set a registered game rule on a selected server dimension | [setGameRule](endpoints/set-game-rule.md) |
| `getEntity(entity)` | `EntityInfo` | Read an entity's position and basic state by UUID or player name | [getEntity](endpoints/get-entity.md) |
| `getPlayer(player)` | `PlayerInfo` | Read a player's entity state plus game mode, food and more | [getPlayer](endpoints/get-player.md) |
| `teleportPlayer(position, player, waitMillis)` | `OperationResult` | Move a player within their dimension | [teleportPlayer](endpoints/teleport-player.md) |
| `getPlayerAim(player)` | `PlayerAim` | Read a player's look angles, eye position and reach | [getPlayerAim](endpoints/get-player-aim.md) |
| `setPlayerAim(request, waitMillis)` | `OperationResult` | Turn a player's view, at once or over some ticks | [setPlayerAim](endpoints/set-player-aim.md) |
| `aimAt(request, waitMillis)` | `OperationResult` | Turn a player to look at a point | [aimAt](endpoints/aim-at.md) |
| `getBlock(query)` | `BlockInfo` | Read one block from the client or a server world | [getBlock](endpoints/get-block.md) |
| `getRegisteredBlock(key)` | `BlockTypeInfo` | Read a registered block type's registry name and localization | [getRegisteredBlock](endpoints/get-registered-block.md) |
| `getRegisteredBlocks()` | `list<BlockTypeInfo>` | List every registered block type's registry name and localization | [getRegisteredBlocks](endpoints/get-registered-blocks.md) |
| `getTileEntity(query)` | `TileEntityInfo` | Read a block's tile entity and its NBT | [getTileEntity](endpoints/get-tile-entity.md) |
| `getItemStack(query)` | `ItemStack` | Read one slot's item stack and its NBT, on the client or the server | [getItemStack](endpoints/get-item-stack.md) |
| `getRegisteredItem(key)` | `Item` | Read a registered item's registry name, localization and stack properties | [getRegisteredItem](endpoints/get-registered-item.md) |
| `getRegisteredItems()` | `list<Item>` | List every registered item's registry name, localization and stack properties | [getRegisteredItems](endpoints/get-registered-items.md) |
| `getRegisteredEntity(key)` | `EntityTypeInfo` | Read a registered entity type's registry name and localization | [getRegisteredEntity](endpoints/get-registered-entity.md) |
| `getRegisteredEntities()` | `list<EntityTypeInfo>` | List every registered entity type's registry name and localization | [getRegisteredEntities](endpoints/get-registered-entities.md) |
| `scanBlocks(request)` | `BlockScanResult` | Find blocks in an area, with filters | [scanBlocks](endpoints/scan-blocks.md) |
| `scanEntities(request)` | `EntityScanResult` | Find entities in a box, with filters | [scanEntities](endpoints/scan-entities.md) |
| `raytrace(request)` | `RaytraceResult` | See what a player's line of sight meets without moving the view | [raytrace](endpoints/raytrace.md) |
| `getScreen()` | `ScreenInfo` | Inspect the active client screen and its child UI items | [getScreen](endpoints/get-screen.md) |
| `getCreativeTabs()` | `CreativeTabsInfo` | Read creative tab IDs, localized names, selected state and visible bounds | [getCreativeTabs](endpoints/get-creative-tabs.md) |
| `getContainerSlots()` | `ContainerSlots` | Read every globally indexed slot in the active screen's container | [getContainerSlots](endpoints/get-container-slots.md) |
| `getMousePosition()` | `MousePosition` | Read the mouse cursor in GUI-scaled coordinates | [getMousePosition](endpoints/get-mouse-position.md) |
| `setMousePosition(x, y, waitMillis)` | `OperationResult` | Move the game's cursor in GUI-scaled coordinates; the OS cursor does not move | [setMousePosition](endpoints/set-mouse-position.md) |
| `sendMouseButtonEvent(button, action, expectedPosition, waitMillis)` | `OperationResult` | Press or release a mouse button in the game and get the cursor position and target; no OS input is sent | [sendMouseButtonEvent](endpoints/send-mouse-button-event.md) |
| `clickMouseButton(button, expectedPosition, waitMillis)` | `OperationResult` | Press and release a mouse button in one call and get the press position and target | [clickMouseButton](endpoints/click-mouse-button.md) |
| `scrollMouseWheel(horizontal, vertical, waitMillis)` | `OperationResult` | Scroll the game's mouse wheel without sending OS input | [scrollMouseWheel](endpoints/scroll-mouse-wheel.md) |
| `sendKeyEvent(key, action, modifiers, waitMillis)` | `OperationResult` | Press or release a keyboard key in the game; no OS input is sent | [sendKeyEvent](endpoints/send-key-event.md) |
| `clickKey(key, modifiers, waitMillis)` | `OperationResult` | Press and release a keyboard key in one call | [clickKey](endpoints/click-key.md) |
| `typeText(text, waitMillis)` | `OperationResult` | Type text into the field or chat box that accepts characters | [typeText](endpoints/type-text.md) |
| `getWindowFocus()` | `WindowFocusState` | See whether the game treats its window as focused and whether that is faked | [getWindowFocus](endpoints/get-window-focus.md) |
| `setWindowFocus(focused, waitMillis)` | `OperationResult` | Fake the window focus so a background or input-blocked window keeps behaving as focused | [setWindowFocus](endpoints/set-window-focus.md) |
| `clearWindowFocus(waitMillis)` | `OperationResult` | Stop faking the focus and return to the real one | [clearWindowFocus](endpoints/clear-window-focus.md) |
| `runSequence(steps, waitMillis)` | `OperationResult` | Run actions and waits in order inside the game | [runSequence](endpoints/run-sequence.md) |
| `waitForOperation(operationId, timeoutMillis)` | `OperationResult` | Wait for an unfinished operation or read its state | [waitForOperation](endpoints/wait-for-operation.md) |
| `takeScreenshot()` | `binary` | Capture the active Minecraft window as PNG bytes | [takeScreenshot](endpoints/take-screenshot.md) |
| `takeScreenshotRegion(startX, startY, endX, endY)` | `binary` | Capture a framebuffer-pixel rectangle as PNG bytes | [takeScreenshotRegion](endpoints/take-screenshot-region.md) |
| `getEndpoints()` | `EndpointCatalog` | Find out which calls work in the current environment (client, LAN server, dedicated server) | [getEndpoints](endpoints/get-endpoints.md) |

### Operations and failures

Every call that changes the game takes a last argument `waitMillis` and returns an [`OperationResult`](endpoints/wait-for-operation.md#operation-results) with the state, a typed payload or an error.

Failures arrive in two ways, so check both:

- A call that is **refused** throws `HarnessFailure`. So does a read that fails.
- An accepted action that **fails** returns `state` `FAILED` with an `error`, and throws nothing.

Both carry a stable [error key](errors.md). Follow [Recommended usage](usage.md) when writing a script; it has Python and Java examples.

Calls that change the game are refused while the game is not ready or after mod loading failed. While the game is stopping, calls are refused, except that `isReady()`, `getStatus()`, `getEndpoints()` and `waitForOperation()` still answer. A read that the game thread does not answer within 10 seconds fails with `error.operation.timeout`.

### Where calls work

Each endpoint declares the environments it supports: `CLIENT`, `LAN_SERVER` (a client hosting an integrated server) and `DEDICATED_SERVER`. Call `getEndpoints()` first to get the active environments and, per endpoint, whether it is usable now. A call that cannot work in the active environments is refused with `error.endpoint.unsupported_environment`. `getCurrentPlayerWorld()`, `getScreen()`, `getCreativeTabs()`, `getContainerSlots()`, `getMousePosition()`, `setMousePosition()`, `sendMouseButtonEvent()`, `clickMouseButton()`, `scrollMouseWheel()`, `sendKeyEvent()`, `clickKey()`, `typeText()`, `getWindowFocus()`, `setWindowFocus()`, `clearWindowFocus()`, `takeScreenshot()`, and `takeScreenshotRegion()` are client-only. `getWorldInfo()`, `getWorlds()`, and `setGameRule()` require `LAN_SERVER` or `DEDICATED_SERVER`; an unloaded dimension, unknown rule, or invalid value makes the `setGameRule` operation fail. The world list includes registered dimensions whether loaded or not. In single-player both client and integrated-server calls are available, so use `getCurrentPlayerWorld()` to discover the player's dimension and pass its `dimensionId` to server endpoints. Other calls work in every environment. See [getEndpoints](endpoints/get-endpoints.md).

`teleportPlayer` also requires `LAN_SERVER` or `DEDICATED_SERVER`. `getEntity`, `getPlayer`, `getPlayerAim`, `setPlayerAim`, `aimAt`, `getBlock`, `getRegisteredBlock`, `getRegisteredBlocks`, `getTileEntity`, `getItemStack`, `getRegisteredItem`, `getRegisteredItems`, `getRegisteredEntity`, `getRegisteredEntities`, `scanBlocks`, `scanEntities` and `raytrace` are listed for every environment, but what they need depends on the arguments: no player means the local player or world and needs `CLIENT`, while a name, UUID or `dimensionId` needs a server. `getRegisteredBlock`, `getRegisteredBlocks`, `getRegisteredItem`, `getRegisteredItems`, `getRegisteredEntity` and `getRegisteredEntities` read global registries and need no loaded world.

Mouse and keyboard input is injected into the game's own mouse and keyboard handlers, so tests never move the operating system cursor or send OS clicks and key presses. That keeps the machine usable during a run and allows several clients at once. `clickMouseButton(2, ...)` handles middle-click; use [scrollMouseWheel](endpoints/scroll-mouse-wheel.md) for wheel movement. Extra mouse buttons (GLFW buttons `3` to `7`) work through the mouse button calls. There is no controller input: Minecraft 1.14.4 has no gamepad support to inject into.

Button operations have a `mouseButton` payload, a `MouseButtonResult`: the cursor position sampled just before the press or release (GUI-scaled coordinates), a best-effort `target` (screen widget, block or entity) and `cursorGrabbed`. A press or click can carry an expected position; the operation fails with `error.input.position_mismatch`, without pressing, when the cursor is more than one GUI-scaled pixel away. A release is never refused for position. See [sendMouseButtonEvent](endpoints/send-mouse-button-event.md) for the result fields, the grabbed-cursor rule and the errors.

### Blocking operating system input

A client can also refuse the real mouse and keyboard, so a person using the machine cannot disturb a test. Set the system property `testkit.harness.block.os.input` to `true`. The `runClient` task takes `-PtestkitBlockOsInput=true` and defaults to `false`, so manual `runClient` play keeps working. The Python `start_client` helper turns it on by default; put `-PtestkitBlockOsInput=false` in `gradle_arguments` to opt out.

On the first client tick the harness removes the game's GLFW key, character, cursor, button and scroll callbacks. On Windows it also disables the game window, which stops the system sending it input and so also stops the keys Minecraft reads by polling (such as Shift and Control). Harness calls are unaffected because they go straight to the game's handlers. See [`ClientInputBlock`](../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientInputBlock.java).

Blocking also stops the game capturing the cursor. Minecraft moves and locks the real cursor when it grabs or releases the mouse, for example in a world. The harness [coremod](../../harness/src/main/resources/coremods/cursor_capture.js) skips that call while the property is `true`. The game still treats the mouse as grabbed, so `cursorGrabbed` and in-world input are unchanged.

Limits:

- With blocking on, `sendKeyEvent()`, `clickKey()` and `typeText()` still work, but keys Minecraft reads by polling the real keyboard (such as Shift and Control) are never seen as down.
- On Linux and macOS only the callback layer applies, so a held key can still be seen where Minecraft polls it. This has not been run on those systems.
- Input that arrives before the first client tick is not blocked.
- A disabled Windows window also ignores its own title bar and close button, so close it by stopping the client.
- A blocked window never has keyboard focus, so Minecraft's own pause-on-lost-focus opens the pause menu on entering a world, and the cursor is not captured. Call `setWindowFocus(true)` to fake focus; see [Faking window focus](#faking-window-focus).
- A grabbed mouse (in-world play) was checked live only with focus faked, see [setWindowFocus](endpoints/set-window-focus.md#effects-seen-live).

### Faking window focus

A window that is in the background, or that [blocks OS input](#blocking-operating-system-input), is not focused, and Minecraft reacts: it pauses a world (the `pauseOnLostFocus` option) and does not capture the cursor. `setWindowFocus(true)` makes the game treat the window as focused anyway, `setWindowFocus(false)` does the opposite, and `clearWindowFocus()` returns to the real state. The fake survives real focus events because the window's own focus callback is detached while it is active. Nothing is sent to the operating system. Call it before opening a world, as in [setWindowFocus](endpoints/set-window-focus.md).

## Starting the harness

The mod id is `testkit_harness` and the entry point is [`TestHarnessMod`](../../harness/src/main/java/com/builtbroken/mc/testing/harness/TestHarnessMod.java). The Thrift server starts when the system property `testkit.harness.thrift.port` is set to a port number and the `TESTKIT_HARNESS_TOKEN` environment variable is non-empty. If the port is absent the mod loads without starting the server; if the token is absent, server startup fails closed. It binds to the loopback interface by default; set `testkit.harness.thrift.bind` to an IP address or hostname to select a different interface.

The launcher or test runner—not the server—must generate a fresh 256-bit token for each game process and put it in `TESTKIT_HARNESS_TOKEN` before starting the game. Use a cryptographically secure random source and URL-safe Base64 without padding (43 characters).

1. Generate the token in PowerShell with this sequence. It does not print the value or write it to a file:

   ```powershell
   $bytes = New-Object byte[] 32
   $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
   try {
       $rng.GetBytes($bytes)
       $env:TESTKIT_HARNESS_TOKEN = [Convert]::ToBase64String($bytes).TrimEnd('=').Replace('+', '-').Replace('/', '_')
   } finally {
       $rng.Dispose()
       [Array]::Clear($bytes, 0, $bytes.Length)
   }
   ```

2. Run the game from that PowerShell session so it inherits the token, for example by running the `runClient` Gradle task. To use an IDE, start it from the session where you generated the token or configure its game run to obtain the value securely; an IDE that was already running will not inherit a later environment change.
3. Start the client runner with the same environment variable so it can authenticate each connection.
4. Generate a new value before each game process. Do not put it in command-line arguments, commit it, or print it to logs; CI should inject a per-run secret through its protected environment-variable mechanism.

This project's own Forge run configurations in [`build.gradle`](../../build.gradle) set the port and default bind address:

| Run task | Port |
| --- | --- |
| `.\gradlew.bat runClient` | 9090 |
| `.\gradlew.bat runServer` | 9091 |

`runServer` needs the Minecraft EULA accepted before a dedicated server will start. It has not been run with the harness.

`runClient` uses port `9090` by default. Pass `-PtestkitHarnessPort=<port>` to use another port, for example `-PtestkitHarnessPort=9092` when another client is already listening on `9090`.

When a client check is finished, quit Minecraft and stop its `runClient` Gradle task (press Ctrl+C in the terminal if needed), or stop the IDE run configuration. Do not leave clients running between checks: a leftover client can keep a harness port occupied and make later requests reach the wrong instance.

Both run tasks bind to loopback by default. Pass `-PtestkitHarnessBind=<address>` to override the bind address, for example `-PtestkitHarnessBind=0.0.0.0` in a local container whose port is published only on host loopback. The token is sent in cleartext over plain TCP; it authenticates local clients but does not encrypt traffic. Do not expose the server on an untrusted network.

To use the harness from another mod workspace, follow [Harness Gradle setup](gradle-setup.md) and pass `TESTKIT_HARNESS_TOKEN` in the environment of the game process. Optionally set `property 'testkit.harness.thrift.bind', '127.0.0.1'` to control which interface it listens on.

### When the server is available

- The server starts in the mod constructor, the earliest point mod code runs. See [`TestHarnessMod`](../../harness/src/main/java/com/builtbroken/mc/testing/harness/TestHarnessMod.java).
- Until then nothing is listening and a connection is refused. A test runner that launches the game must retry the connection.
- By default the server listens on the loopback interface only, so it cannot be reached from another machine. Each connection must present the launch token, including calls to `getEndpoints()`. The server does not create, store, or log the token; the launcher and client runner receive it through their process environments. The token is not encryption: do not expose this plain-TCP service on an untrusted network. See [`HarnessThriftServer`](../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessThriftServer.java).
- It runs on a daemon thread and stops when the game exits.

## Making calls

The server uses the Thrift binary protocol over a plain TCP socket, with no framing and no TLS. Before the first RPC on each connection, write the launch token as a Thrift binary-protocol string and flush it. The generated service calls then use the normal binary protocol. An authenticated connection can be reused for later calls; a new connection must authenticate again.

### From Java

Add the TestKit harness jar, which contains the generated `HarnessService` client and its own copy of Thrift. Import `TSocket`, `TTransport` and `TBinaryProtocol` from `com.builtbroken.mc.testing.harness.shaded.thrift`, not `org.apache.thrift`. A client does not need Forge on its classpath, but without it you must add `org.slf4j:slf4j-api:1.7.36`, which Thrift logs through.

```java
try (TTransport transport = new TSocket("127.0.0.1", 9090, 3000))
{
	transport.open();
	String token = System.getenv(HarnessThriftServer.TOKEN_ENVIRONMENT_VARIABLE);
	if (token == null || token.trim().isEmpty())
	{
		throw new IllegalStateException("Harness launch token is missing from the environment");
	}
	TBinaryProtocol protocol = new TBinaryProtocol(transport);
	protocol.writeString(token);
	transport.flush();
	HarnessService.Client client = new HarnessService.Client(protocol);
	boolean ready = client.isReady();
	GameStatus status = client.getStatus();
	WorldSnapshot playerWorld = client.getCurrentPlayerWorld();
	if (playerWorld.isLoaded())
	{
		System.out.println("Player dimension: " + playerWorld.getDimensionId());
	}
	ScreenInfo screen = client.getScreen();
	MousePosition mouse = client.getMousePosition();
	// requireSuccess is the helper in usage.md; without it a failed action goes unnoticed
	requireSuccess("setMousePosition", client.setMousePosition(mouse.getX(), mouse.getY(), 2000));
	OperationResult click = client.clickMouseButton(0, mouse, 2000);
	System.out.println(requireSuccess("clickMouseButton", click).getMouseButton().getPosition());
	requireSuccess("scrollMouseWheel", client.scrollMouseWheel(0.0, 1.0, 2000));
	requireSuccess("clickKey", client.clickKey(256, 0, 2000));
	requireSuccess("setWindowFocus", client.setWindowFocus(true, 2000));
	ByteBuffer screenshot = client.takeScreenshot();
	ByteBuffer regionScreenshot = client.takeScreenshotRegion(100, 80, 500, 300);
}
```

The classes are in `com.builtbroken.mc.testing.harness.thrift`; the `TSocket` argument `3000` is the connect and read timeout in milliseconds. `requireSuccess` is not part of the jar; copy it from [Recommended usage](usage.md#java). Open a new connection per poll, or reuse one, as suits the runner.

### From Python

To use the client from a mod project, pull in the `python` zip with Gradle or install the `builtbroken-mc-testkit` package with `pip`; see [Add to a mod project](python-helpers.md#add-to-a-mod-project).

The reusable Python client is in `python/client`, and its generated `HarnessService` bindings are in `python/client/generated`. Install the pinned Apache Thrift runtime from the repository root with `python -m pip install -r python/requirements.txt`. The 0.19.0 Thrift compiler generates the bindings; PyPI does not publish a 0.19.0 Python runtime, so the client currently pins the published 0.20.0 runtime, which is covered by the Python client tests. `.\gradlew.bat pythonHelpersZip` bundles the client, the generated bindings and the check helpers into one zip; see [Python helpers for client checks](python-helpers.md). When using the source checkout, put the source directories on `PYTHONPATH` (for example, `$env:PYTHONPATH = 'python/client;python/client/generated;python/helpers'` in PowerShell); the scripts in this repository and `scripts/run_python_tests.py` set this up themselves.

`HarnessClient` owns the socket and binary protocol, authenticates the connection using the explicit token or `TESTKIT_HARNESS_TOKEN`, and delegates endpoint calls to the generated client:

```python
from builtbroken_testkit.client.harness_client import ACTION_WAIT_MILLIS, HarnessClient, require_success

with HarnessClient("127.0.0.1", 9090) as client:
    if client.isReady():
        status = client.getStatus()
        player_world = client.getCurrentPlayerWorld()
        require_success(client.scrollMouseWheel(0.0, 1.0, ACTION_WAIT_MILLIS), "scrollMouseWheel")
        screenshot = client.takeScreenshotRegion(100, 80, 500, 300)
```

For a CLI that saves `takeScreenshot()` output under `.tests/`, validates the PNG, and supports partial captures, run `python examples/python/capture_harness_screenshot.py`. Each default run creates `.tests/YYYY_MM_DD/HHMM_{test_name}` (the default name is `test_screenshot`); pass `--test-name test_main_menu` to select a descriptive name. For multiple captures in one test, pass the same `--output-dir .tests\2026_12_28\0743_test_main_menu` on every call and choose an image name for each with `--image-name title` or `--image-name singleplayer.png`. The directory is created if needed, and `.png` is added when omitted. Add `--region 100 80 500 300` to capture a rectangle instead; see [takeScreenshotRegion](endpoints/take-screenshot-region.md).

Python-driven checks can reuse `create_test_output_directory` and `start_client` from [`harness_test_utils.py`](../../python/helpers/harness_test_utils.py). `start_client(test_name)` creates a unique `.tests/YYYY_MM_DD/HHMM_{test_name}` directory, starts `runClient` asynchronously, and returns a handle containing the process, harness port, fresh token, output directory and game directory. Pass the handle's token to `download_screenshot` (or another harness client) and save captures into its output directory; call the handle's `wait_until_ready()` before making calls, which fails fast if the client exits. Use the handle as a context manager or call `stop()` in a `finally` block so the client is interrupted and stopped after the check. To start the client, run a whole check and save a report in one call, see [`client_suite.py`](../../python/helpers/client_suite.py) and [Python helpers for client checks](python-helpers.md):

`start_client` also sizes the game window to half the width and half the height of the display that holds the focused window (for example 1920x1080 on a 3840x2160 display), by passing `-PmcWidth` and `-PmcHeight` to `runClient`. Put either property in `gradle_arguments` to choose that dimension yourself. If the display size cannot be read, the window size is left to Minecraft's default.

`start_client` also passes `-PtestkitBlockOsInput=true`, so the client ignores the real mouse and keyboard; see [Blocking operating system input](#blocking-operating-system-input).

```python
from capture_harness_screenshot import download_screenshot, screenshot_output_path
from harness_test_utils import start_client

client = start_client("test_main_menu")
try:
    client.wait_until_ready()
    output = screenshot_output_path(output_directory=client.output_directory, image_name="main-menu")
    download_screenshot("127.0.0.1", client.port, client.token, output)
finally:
    client.stop()
```

[`capture_creative_tabs.py`](../../examples/python/capture_creative_tabs.py) is a complete end-to-end example. `python examples/python/capture_creative_tabs.py` starts the client, creates a creative Superflat world named `creative tab test` when `.tests/client/saves` does not have one (otherwise it opens that world), then runs chat commands to set peaceful difficulty, force day, clear the weather and turn off the daylight and weather cycles. It then opens the creative inventory and saves one PNG per creative tab, plus `00_world.png` and `00_command_feedback.png`, into a `.tests/YYYY_MM_DD/HHMM_creative_tab_test` directory. All input goes through the harness. The script sets `tutorialStep:none` in `.tests/client/options.txt` for the run so the tutorial hint stays out of the shots, and restores the file afterwards. Pass `--attach` to use an already running client (with `TESTKIT_HARNESS_TOKEN` set), or `--keep-running` to leave a client that the script started running. Tab positions are derived from the creative screen's search field, so the script assumes the vanilla 1.14.4 creative layout.

Add `--record` to `capture_creative_tabs.py` (Windows, ffmpeg on the `PATH`) to also film the game window and render `composed.mp4` into the same directory. The recorder captures a screen region, so the script keeps the game window above all other windows while recording.

To replay a run, record the client window together with its inputs and every harness call, and render them into one annotated video; see [Recording a client run](recording.md).

The screenshot CLI is an example in `examples/python`, and the recording tools are in `python/tools`. The client and helpers in `python/client` and `python/helpers` are not in the Java jar; they ship in the GitHub Release wheel and the separate compatibility `python` zip described in [Python helpers for client checks](python-helpers.md). Run the tests with `python scripts/run_python_tests.py` or through Gradle's `testPythonExamples` task; the source folders are configured for the tests.

### From another language

Generate a client from [`harness.thrift`](../../protocol/harness.thrift) with the Thrift compiler for your language, then connect to `127.0.0.1` with the binary protocol and an unframed socket transport. The compiler version should match `thriftVersion` in `gradle.properties`. Read `TESTKIT_HARNESS_TOKEN` from the client process environment and write its value as one binary-protocol string on the connection before making the first generated service call; flush it before waiting for a response. Reauthenticate every new connection.

### Waiting for the game

1. Generate a fresh token and set `TESTKIT_HARNESS_TOKEN` in the game launcher's and client runner's environments.
2. Start the game process, then retry connecting until the connection succeeds and send the authentication preamble.
3. Poll `isReady()` until it returns `true`, or give up after a timeout and read `getStatus()` to report where loading stopped. Actions are refused until then.
4. Call `getEndpoints()` to skip any call that is not available in this environment; use `getCurrentPlayerWorld()` only when `CLIENT` is active, use `getWorldInfo(dimensionId)` and `getWorlds()` only when `LAN_SERVER` or `DEDICATED_SERVER` is active, and use `getScreen()`, `getMousePosition()`, `setMousePosition()`, `sendMouseButtonEvent()`, `clickMouseButton()`, `scrollMouseWheel()`, `sendKeyEvent()`, `clickKey()`, `typeText()`, `getWindowFocus()`, `setWindowFocus()`, `clearWindowFocus()`, `takeScreenshot()`, and `takeScreenshotRegion()` only when `CLIENT` is active. A single-player client has both `CLIENT` and `LAN_SERVER` active.

## Regenerating Thrift bindings

Generated Java is checked in under `harness/src/generated/java`; generated Python is under `python/client/generated`. To set up the pinned compiler on Windows, run `.\gradlew.bat setupThriftCompiler` from the repository root. If no matching compiler is on `PATH` and no `THRIFT_COMPILER` / `-PthriftCompiler` override is set, Gradle downloads the Apache Thrift executable into the ignored `build/thrift` directory and checks its SHA-256 and version; this setup task does not install anything system-wide. Then run `.\gradlew.bat generateThrift generateThriftPython` to regenerate the bindings.

On other platforms, install Thrift `0.19.0` separately and put `thrift` on `PATH`, or provide its path with `THRIFT_COMPILER` / `-PthriftCompiler`. Regeneration is optional: ordinary builds continue using the checked-in outputs without downloading a compiler. See [`gradle/thrift.gradle`](../../gradle/thrift.gradle) for the setup and version checks.

## Tests

- [`HarnessThriftServerTest`](../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessThriftServerTest.java) checks required externally supplied tokens, rejection, connection isolation, and authenticated calls over a real loopback socket.
- [`HarnessStatusTest`](../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessStatusTest.java) calls `getStatus` over a real loopback socket.
- [`HarnessScreenTest`](../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessScreenTest.java) calls `getScreen` over a real loopback socket.
- [`HarnessMouseTest`](../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessMouseTest.java) verifies mouse endpoints and their Thrift wire round-trip.
- [`ClientMouseButtonTest`](../../harness/src/test/java/com/builtbroken/mc/testing/harness/ClientMouseButtonTest.java) checks the expected-position guard, release and click cleanup, and widget matching against a stand-in for Minecraft.
- [`HarnessKeyboardTest`](../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessKeyboardTest.java) and [`ClientKeyboardCheckTest`](../../harness/src/test/java/com/builtbroken/mc/testing/harness/ClientKeyboardCheckTest.java) check the keyboard endpoints, their Thrift wire round-trip, key and text validation, and release-after-failure against a stand-in for Minecraft.
- [`WindowFocusControlTest`](../../harness/src/test/java/com/builtbroken/mc/testing/harness/WindowFocusControlTest.java) and [`HarnessWindowFocusTest`](../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessWindowFocusTest.java) check the focus fake against a stand-in window and its Thrift wire round-trip.
- [`HarnessScreenshotTest`](../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessScreenshotTest.java) verifies PNG endpoint data and its Thrift wire round-trip.
- [`ScreenshotPngEncoderTest`](../../harness/src/test/java/com/builtbroken/mc/testing/harness/ScreenshotPngEncoderTest.java) checks full-frame PNG encoding, crop dimensions, pixel preservation, and region bounds.
- [`HarnessEndpointsTest`](../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java) covers the endpoint catalog and the refusal of calls, including over a real socket.
- These tests use stand-ins for Forge, so they do not prove behavior in a running game. `isReady` and `getStatus` were also checked against a real `runClient` launch, polling until the main menu.
