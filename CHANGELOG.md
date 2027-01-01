
# Change Log

Record of version changes for developers

## Unreleased

Breaking change for harness users: the harness moved to its own artifact, the Python wheel has new import paths, and the Thrift API changed how calls report results and failures.

* Changed: Renamed the harness registry endpoints to `getRegisteredItem`, `getRegisteredItems`, `getRegisteredBlock` and `getRegisteredBlocks`; the previous Thrift method names are no longer available
* Added: Harness `getRegisteredEntity(key)` and `getRegisteredEntities()` calls for reading and listing entity types by registry name, localized name and translation key
* Changed: Breaking harness API change. Every problem is reported as a `HarnessError` (stable `key`, `message`, `details`), replacing typed exceptions: a refused call or failed read throws `HarnessFailure` with the endpoint name, and an accepted action that fails returns it in its result without throwing; see `docs/harness/errors.md`
* Changed: Breaking harness API change. Every call that changes the game takes a last argument `waitMillis` and returns an `OperationResult` (`operationId`, `state`, `payload`, `error`); `setGameRule` reports the previous value, the current value and whether it changed
* Changed: `teleportPlayer` of the local player succeeds only once the client has moved too, and `typeText` with no screen open fails with `error.input.no_target`
* Changed: Calls that change the game are refused while the game is not ready or after mod loading failed, and calls are refused while the game is stopping; `isReady`, `getStatus`, `getEndpoints` and `waitForOperation` still answer
* Added: Harness `waitForOperation` call; finished operations are kept for 5 minutes, at most 256 operations in all, and one wait is capped at 60 seconds
* Added: Harness `runSequence` call that runs up to 100 actions and waits (`awaitScreen`, `awaitWorldLoaded`, `awaitWorldUnloaded`) in order, skipping the rest after a failed step
* Added: Python `require_success`, `run_sequence`, `ACTION_WAIT_MILLIS`, `HarnessFailure` and `error_keys` in `harness_client`
* Added: `check_operations.py` example in the Python helpers zip, showing how to handle results, error keys, unfinished operations and sequences; see `docs/harness/usage.md`
* Changed: The Python `HarnessSteps` game-rule helpers return a `GameRuleResult`, several steps wait with sequences instead of fixed sleeps, and `wait_in_world` no longer takes `settle`
* Fixed: Fake server and world factory names cannot resolve outside the configured fake-world root; names that stay under the root continue to work.

* Changed: The project is split into `junit` and `harness` Gradle modules. `testkit-forge` now only holds the JUnit helpers, without the `testkit_harness` mod or `libthrift`; add `com.builtbroken.modding.mc:testkit-harness-forge` to use the harness. The Python helpers zip is published with the harness artifact, and the Thrift definition moved to `protocol/harness.thrift`

* Added: Experimental IntelliJ plugin in `ide-plugin/` that starts a development client from an IDE run configuration and shows it inside a tool window or editor tab, filling the view or at a chosen screen size with scrollbars (Windows only, independent of the harness)
* Added: Version-matched Python wheel for the harness client and helpers, attached to GitHub Releases alongside the compatibility zip
* Added: Live-game harness mod (`testkit_harness`) with an opt-in Apache Thrift server (system property `testkit.harness.thrift.port`) exposing an `isReady` call that reports whether the game has fully loaded
* Added: Optional `testkit.harness.thrift.bind` system property to select the harness server bind address; it defaults to loopback
* Added: `protocol/harness.thrift` service definition; the generated Java is kept in `harness/src/generated/java`, separate from hand-written sources
* Added: The harness jar bundles `libthrift` under `com.builtbroken.mc.testing.harness.shaded.thrift`, so mods do not declare it and Java clients import Thrift from that package
* Added: `generateThrift` and `generateThriftPython` Gradle tasks for regenerating the checked-in bindings; `setupThriftCompiler` downloads and verifies the pinned Thrift 0.19.0 Windows executable, while other platforms can use `thrift` on the PATH, `THRIFT_COMPILER`, or `-PthriftCompiler`
* Added: Harness `getStatus` call reporting the lifecycle phase the game has reached (`MOD_CONSTRUCT` to `MAIN_MENU`, plus `SERVER_STARTING` and `SERVER_STARTED`), a timeline of phase changes with time since JVM start, Forge's own startup messages (which cover the phases before any mod runs), and loading failure and warning state
* Changed: `getWorldInfo(dimensionId)` reads the explicitly selected server dimension instead of defaulting to the overworld; added client-only `getCurrentPlayerWorld` and server `getWorlds` calls to identify the player's dimension and list registered dimensions with loaded status
* Added: Server-only `setGameRule(dimensionId, ruleName, value)` for validated updates to a registered rule in a selected loaded dimension, plus Python `HarnessSteps.turn_off_weather()` and `turn_off_day_cycle()` helpers
* Added: Harness `getEntity` and `getPlayer` calls that read position and state for the local player, or by UUID or player name from the server, and `teleportPlayer` to move a player within their dimension, with error keys for unknown targets and invalid positions
* Added: Harness `getPlayerAim` call returning a player's look angles, eye position and block reach
* Added: Harness `setPlayerAim` call that snaps or smoothly turns a player's view and returns once the game has applied it
* Added: Harness `aimAt` call that turns a player to look at a point in the world
* Added: Harness `getBlock` call that reads a block's registry key, state, tags and a point to aim at from the client or a server world
* Added: `getBlock` reports the tile entity (BlockEntity) at the position
* Added: Harness `getTileEntity` call that returns a block's tile entity with the NBT it saves as nested `NbtTag` values with compounds as maps; it fails with `error.tile_entity.not_found`, `error.chunk.not_loaded` or `error.tile_entity.save_failed`
* Added: Harness `getItemStack` call that returns the item stack in one slot of a player's open menu, as the client or the server has it, with the NBT it saves as `NbtTag` values; it fails with `error.item.not_found` or `error.item.save_failed`
* Added: Harness `getItem(key)` call for registry lookup of an item's localized name, translation key, maximum stack size and optional durability; unknown names fail with `error.item.unknown`
* Added: Harness `getItems()` call that lists all registered items with their registry keys, localized names, translation keys, maximum stack sizes and optional durability
* Added: Harness `getBlockInfo(key)` call for registry lookup of a block's localized name and translation key; unknown names fail with `error.block.unknown`
* Added: Harness `getBlockInfos()` call that lists all registered blocks with their registry keys, localized names and translation keys
* Added: Harness `scanBlocks` call that searches an area for blocks by registry name and state, without loading chunks
* Added: Harness `scanEntities` call that searches a box for entities by type, name and properties, nearest to its center first and without loading chunks, plus Python `harness_entities` helpers to find the entities around the local player
* Added: `EntityInfo` reports the physical, clickable and solid collision boxes of an entity, a point to aim at, velocity, eye position, collision, gravity, visibility and riding state; see `docs/harness/endpoints/get-entity.md`
* Added: Harness `raytrace` call that reports the block or entity a player's line of sight meets, without moving the view
* Added: Client-only harness `getScreen` call returning the current screen and its unified, typed UI items with component class/state/bounds and extensible properties
* Added: `getScreen` elements report optional `content`: unmasked text field input, button labels and the world selection list's entries; see `docs/harness/endpoints/get-screen.md`
* Added: `getScreen` reports slider messages and normalized positions for `AbstractSlider` widgets and subclasses
* Changed: `getScreen` reports text from `TextFieldWidget` subclasses when their formatter does not mask it
* Added: Client-only `getCreativeTabs()` returns stable tab IDs, localized names, selected state, Forge pages and visible clickable bounds; Python `HarnessSteps.select_creative_tab()` finds tabs by ID or name across pages
* Added: Client-only `getContainerSlots()` snapshot returning every global menu slot for the active container screen, with GUI-scaled slot bounds, registry/localized item details, counts, and optional damage fields; empty slots include bounds but omit their stack, and NBT is not included
* Added: Client-only `getMousePosition` and `setMousePosition` Thrift calls for reading and moving the cursor in GUI-scaled coordinates
* Added: Client-only `sendMouseButtonEvent` (`PRESS`/`RELEASE`) and `clickMouseButton` Thrift calls that press, release or click a mouse button in the game without sending operating system input
* Added: Client-only `scrollMouseWheel(horizontal, vertical)` Thrift call that sends GLFW wheel offsets to the game's mouse handler without operating system input, refusing non-finite offsets
* Added: Mouse button calls return a `MouseButtonResult` with the GUI-scaled cursor position sampled before the action, a best-effort `MouseButtonTarget` (screen widget, block or entity) and a `cursorGrabbed` flag
* Added: Optional expected position for a press or click; a cursor more than one GUI-scaled pixel away, or a grabbed cursor, refuses the press with `error.input.position_mismatch`, and a release is never refused
* Added: Mouse buttons outside GLFW's `0` to `7` are refused with `error.input.invalid_button`
* Added: Client-only `sendKeyEvent` (`PRESS`/`RELEASE`), `clickKey` and `typeText` Thrift calls that press, release or click a keyboard key and type text in the game through its own keyboard handler, without sending operating system input. Control and Shift shortcuts such as Ctrl+A do not work through the `modifiers` argument because Minecraft reads those keys by polling
* Added: `KeyAction` Thrift enum; a key outside GLFW's `0` to `348`, modifier bits outside the GLFW mask, a missing action, or empty or invalid text is rejected with an error key
* Added: Client-only `getWindowFocus`, `setWindowFocus` and `clearWindowFocus` Thrift calls and a `WindowFocusState` type that fake the game's window focus, so a background or OS-input-blocked window does not pause a world and still captures the cursor
* Changed: `setMousePosition` and `getMousePosition` now go through Minecraft's own mouse handler instead of GLFW's cursor, so a harness move no longer moves the operating system cursor
* Added: Client-only `takeScreenshot` Thrift call returning a PNG capture of the active Minecraft window
* Added: Client-only `takeScreenshotRegion` call for capturing a framebuffer-pixel rectangle with exclusive end coordinates
* Added: Empty, negative, reversed, or out-of-frame screenshot crops are rejected with `error.request.invalid`
* Added: Harness documentation in `docs/harness`: how to start it, how to make calls, and one page per endpoint (`isReady`, `getStatus`, `getCurrentPlayerWorld`, `getWorldInfo`, `getWorlds`, `setGameRule`, `getScreen`, `getCreativeTabs`, `getContainerSlots`, `getMousePosition`, `setMousePosition`, `sendMouseButtonEvent`, `clickMouseButton`, `scrollMouseWheel`, `sendKeyEvent`, `clickKey`, `typeText`, `getWindowFocus`, `setWindowFocus`, `clearWindowFocus`, `takeScreenshot`, `takeScreenshotRegion`)
* Added: Harness environment detection (`CLIENT`, `LAN_SERVER` for a client hosting an integrated server, `DEDICATED_SERVER`) and a `getEndpoints` call that lists each endpoint with its supported environments and whether it can be called now; calls the active environment cannot support are refused with `error.endpoint.unsupported_environment`
* Changed: Harness Thrift connections now require a launcher-supplied token in `TESTKIT_HARNESS_TOKEN`; the game server no longer generates or stores the token, and each connection must send it before any RPC, including `getEndpoints`
* Changed: Container-slot inspection fails with `error.screen.no_container` when no container screen is active; player-world, screen, container-slot, mouse, keyboard, window focus, and screenshot calls are client-only, world inspection and game-rule changes require an integrated or dedicated server, and the other calls work in every environment
* Added: Python `HarnessClient` can log every call (method, arguments, timing, result or error) to a JSON Lines file through its `action_log` argument or the `TESTKIT_HARNESS_ACTION_LOG` environment variable
* Added: Python example scripts that record the Minecraft window with ffmpeg, log keys, mouse input, and harness calls, and render an annotated replay video; see `docs/harness/recording.md`
* Changed: The recording overlay also draws the cursor and click rings for harness `setMousePosition`, `sendMouseButtonEvent` and `clickMouseButton` calls, which the input log cannot see
* Changed: Container example videos now also get an annotated `<name>_composed.mp4` showing the harness cursor, clicks and calls, and leave out the X11 pointer when operating system input is blocked
* Changed: Files and folders the container writes into mounted folders are now open to all users, so a Linux host can change and delete them without `sudo`
* Changed: The container's host folders are now labelled for SELinux (`z`) by `start_container()` and `compose.yaml`, so they work on hosts such as Fedora
* Changed: The Python `start_client` helper now opens the game window at half the width and height of the active display; explicit `-PmcWidth` or `-PmcHeight` arguments still win
* Added: Opt-in blocking of operating system mouse and keyboard input for the game client (system property `testkit.harness.block.os.input`, Gradle `-PtestkitBlockOsInput=true`); harness calls still work. The Python `start_client` helper turns it on by default
* Fixed: A client that blocks operating system input no longer moves or locks the real cursor when the game grabs the mouse; the game's own grabbed state is unchanged
* Added: Python `harness_steps` module of reusable, verifiable client steps (wait for and navigate the main menu, open the world list, check for existing worlds, create worlds, enter or create a world, run chat commands, save and quit, use the creative inventory) that record named results in a `CheckReport`; see `docs/harness/python-helpers.md`
* Added: Python `harness_worlds` helpers to list saved worlds, check that one exists and set `options.txt` values for a run
* Added: Python `HarnessClient.section()`, `highlight_slots()` and `highlight_area()` to name parts of a script in the console, action log and replay video, and to box slots or screen areas in the video; `HarnessSteps` and `HarnessBlocks` open their own sections; see `docs/harness/recording.md`
* Added: Python `harness_blocks` helpers to find, aim at, place and break blocks as the local player, with a reason when a step cannot be done
* Added: Python `client_suite` runner (`run_client_check`, `suite_main`) that starts a local client, runs one check function, saves `report.json` and stops the client, and `StartedClient.wait_until_ready()` that fails fast when the client exits
* Added: `pythonHelpersZip` Gradle task and a `python` zip published with the library, bundling the Python helpers, generated Thrift bindings and an example check
* Changed: Python `harness_driver` and `harness_test_utils` ship with the helpers; module names are unchanged
* Changed: The Python wheel is split into `builtbroken_testkit.client` (`harness_client`, `harness_action_log`, `testkit_harness`) and `builtbroken_testkit.helpers` (`harness_driver`, `harness_steps`, `harness_worlds`, `harness_test_utils`, `client_suite`); update imports such as `builtbroken_testkit.harness_client` to `builtbroken_testkit.client.harness_client`. The compatibility zip keeps its flat imports
* Changed: In the repository, Python sources moved from `src/` to `python/` and the example scripts to `examples/python/`
* Changed: Screen inspection fields have been removed from `getStatus`; use `getScreen` instead
* Changed: Renamed the screen inspection Thrift type from `UIItem` to `ScreenElement`
* Changed: `ScreenElement.type` is now the `ScreenElementType` enum instead of a string; this changes the Thrift wire type
* Changed: Renamed `ScreenInfo.uiItems` to `elements`; the Thrift field ID is unchanged
* Changed: The harness Thrift server now starts when the mod is constructed instead of during common setup, so the status can be read from the registry phases onward

## 1.6.0 - Dec 25th, 2026

Breaking change for previous versions: the library now targets Minecraft 1.14.4 with Forge, and the artifact was renamed.

* Changed: Migrated the library and its tests to Minecraft 1.14.4 (ForgeGradle 3, Java 8)
* Changed: Project and artifact renamed to `testkit-forge` (`com.builtbroken.modding.mc`), with the Minecraft version included in the artifact name
* Added: Maven publishing of signed artifacts (see `docs/developer-signing.md`)
* Added: `CraftingHelper` for asserting crafting-table and player-inventory recipes
* Added: `RecipeLoadingHelper` for loading vanilla and datapack recipes and registering test recipes
* Added: Recipe helpers for furnaces, blast furnaces, smokers, campfires, stonecutters, anvils and brewing stands
* Added: `DispenserHelper` for testing dispenser behavior
* Added: `LootTableLoadingHelper` for loading vanilla and datapack loot tables
* Added: `EntityTestHelper` and `EntityBrainTestHelper` for ticking entities and inspecting brain logic
* Added: `WorldTestHelper` for asserting block state after world ticks
* Added: `ContainerTestHelper` for server-side container interaction tests
* Added: `TestPlayer.useItem(Hand)`
* Added: Entity lookup by id in the fake world, and a recipe manager that persists inside the fake world
* Added: Test-only `InventoryScreenTestHelper` example for inventory layout and pixel checks (it does not render Minecraft screens and is not part of the published jar)
* Added: Spotless formatting, PMD static analysis and Lombok for development of the library
* Added: Usage guides in the `docs` folder

## 1.5.0 - May 21st, 2023

* Added: Multi-world and multi-player support in `TestManager`; use `getWorld(int)` and `getPlayer(int, GameProfile)`
* Deprecated: `TestManager.getWorld()` and `TestManager.getPlayer()`

## 1.4.0 - May 21st, 2022

* Added: Additional jar types (for example sources) alongside the main jar
* Changed: Updated Gradle and mappings
* Removed: Outdated Maven publishing information

## 1.3.2 - Jan 12th, 2020

* Fixed: Player not clearing between tests

## 1.3.1 - Jan 6th, 2020

* Added: pollLastMessage() to DummyCommandSender to get text version of chat
* Added: message queue to TestPlayer
* Added: stat queue to TestPlayer
* Removed: Exception throwing mechanic for chat messages in TestPlayer
* Removed: Exception throwing mechanic for UI open in TestPlayer (will replace later)

## 1.3.0 - Jan 3rd, 2020

Breaking change for previous versions

* Removed: Any calls to junit lib not inside a unit test
* Removed: test prefabs due to lack of usage and dep on junit
* Removed: Temp file creation in dedicated server due to crashes while creating the server (inconsistent)
* Added: Error handler to dedicated server to allow redirecting errors to unit test fail calls
* Changed: TestManager to require error handler 'Assertions::fail' for junit 5

## 1.2.0 - Jan 3rd, 2020

* Added: Reflection helper for removing final
* Added: Reflection helper for setting private fields
* Added: Reflection helper for setting static final fields
* Added: DummyCommandSender for testing commands
* Changed: Dedicated fake server to use temp files for property files

## 1.1.1 - Jan 2nd, 2020

* Fixed: World not cleaning up entities and other data between tests
* Changed: cleanupBetweenTests() to nuke the world when called instead of clearing a single chunk

## 1.1.0 - Dec 31, 2019

* Added: Test Manager to control world, server, and player init
* Added: Helpers to clear center chunk
* Added: Helpers to lock test to center chunk

## 1.0.0 - Dec 30, 2019

* Changed: From Junit4 to Junit5
* Changed: To support Minecraft 1.12
* Removed: Launcher init
* Removed: RunWith system

## Before

* Not making change logs for old versions, PR if you care
