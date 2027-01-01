# Python helpers for client checks

Python modules for writing checks that drive a real Minecraft 1.14.4 client through the [harness](README.md): start the client, wait for the main menu, open menus, check for and create worlds, run chat commands, update server game rules, use the creative inventory, and save a pass/fail report.

## Add to a mod project

First add the harness to your mod's client run, see [Harness Gradle setup](gradle-setup.md). Then pick one way to get the Python code. Both need Python 3.8 or newer.

| Way | Imports | Version comes from |
| --- | --- | --- |
| [Gradle](#pull-in-with-gradle) | Flat: `from client_suite import suite_main` | The same version variable as the harness jar |
| [`pip`](#install-with-pip) | Namespaced: `from builtbroken_testkit.helpers.client_suite import suite_main` | The wheel or Git ref you install |

As of 2026-12-30, the package is not on PyPI.

### Pull in with Gradle

The zip is published next to the harness jar with the `python` classifier. Add this to your mod's `build.gradle`, with the same repositories as the harness:

```groovy
configurations {
    testkitPython
}

dependencies {
    testkitPython 'com.builtbroken.modding.mc:testkit-harness-forge:<version>:python@zip'
}

task testkitPythonUnpack(type: Sync) {
    from { zipTree(configurations.testkitPython.singleFile) }
    into "$buildDir/testkit"
}
```

Then, from your mod's root folder:

```powershell
.\gradlew.bat testkitPythonUnpack
python -m pip install -r build\testkit\testkit-python\requirements.txt
$env:PYTHONPATH = "$PWD\build\testkit\testkit-python"
python path\to\check_my_mod.py --repository-root .
```

Keep your own check scripts outside `build/`: the task replaces the content of `build/testkit`.

### Install with pip

Use one of these:

* From GitHub, without a checkout (needs `git`): `python -m pip install "git+https://github.com/BuiltBrokenModding/TestingKit.git@<commit-or-tag>"`. The `1.14` branch also works as the ref, but moves.
* A wheel built from a checkout: `python -m pip wheel . --no-deps -w dist`, then `python -m pip install dist\builtbroken_mc_testkit-<version>-py3-none-any.whl`.
* A wheel from a GitHub Release: the [publish workflow](https://github.com/BuiltBrokenModding/TestingKit/blob/1.14/.github/workflows/publish.yml) attaches it to releases made from `release/*` tags. No such tag existed on 2026-12-30.

To record the dependency in your mod, put the install line's argument in a `requirements.txt`, for example `builtbroken-mc-testkit @ git+https://github.com/BuiltBrokenModding/TestingKit.git@<commit-or-tag>`.

The package has the `builtbroken_testkit` import namespace, with `client` and `helpers` subpackages, includes the generated Thrift bindings and installs the pinned Thrift runtime. It does not infer your workspace from where it is installed: pass `--repository-root` (or `repository_root=`) to point at the folder holding `gradlew` or `gradlew.bat`.

```powershell
python path\to\check_my_mod.py --repository-root .
```

The wheel version is read from `gradle.properties`; the runtime dependency is read from `python/requirements.txt`.

## Zip contents

`.\gradlew.bat pythonHelpersZip` writes `build/distributions/<artifact>-<version>-python.zip`, which is also published with the harness. It unpacks to a `testkit-python` folder:

| Path | Purpose |
| --- | --- |
| `harness_client.py`, `harness_action_log.py` | Authenticated Thrift client for the harness, with `require_success()` and `run_sequence()`, see [Results and errors](#results-and-errors) |
| `testkit_harness/` | Generated Thrift bindings |
| `harness_test_utils.py` | `start_client()` launches `runClient` with a fresh token; `StartedClient` waits for readiness and stops the client; `create_test_output_directory()` |
| `client_suite.py` | `run_client_check()` and `suite_main()`: start the client, run one check function, save the report, stop the client |
| `harness_driver.py` | `HarnessDriver` (wait for a screen, click, type, screenshot), screen-element helpers, GUI-scale arithmetic, PNG checks, `CheckReport` |
| `harness_steps.py` | `HarnessSteps`: the reusable player-level steps listed below |
| `harness_worlds.py` | File-level helpers: `world_exists`, `list_worlds`, `temporary_options` |
| `harness_blocks.py` | `HarnessBlocks`: find, place and break blocks, see [Blocks](#blocks) |
| `harness_entities.py` | `HarnessEntities`: find entities around the player, see [Entities](#entities) |
| `harness_sections.py` | `section()` and `highlight_slots()` for [sections](#sections) on any harness object |
| `examples/check_client_world.py` | A complete check to copy, built from the steps |
| `examples/check_operations.py` | A check showing how to handle [results and errors](usage.md) of harness calls |
| `requirements.txt` | The Thrift runtime to install |

In this repository the files are in `python/client` and `python/helpers`, and the examples are in `examples/python`.

The zip keeps the flat imports. The check example below uses the wheel's `builtbroken_testkit` namespace; change those imports to flat module names (for example, `client_suite`) when using the zip.

The zip can also be unpacked by hand: install `requirements.txt` with `pip` and put the `testkit-python` folder on `PYTHONPATH`. The Thrift bindings are inside that folder, so one entry is enough.

## Write a check

A check is a function `check(client, harness, driver, report)`. Build the steps inside it and call them in order; each step waits for the screen it expects and records a named result in the report:

```python
import sys

from builtbroken_testkit.helpers.client_suite import suite_main
from builtbroken_testkit.helpers.harness_steps import HarnessSteps, WorldSettings


def check_my_mod(client, harness, driver, report):
    steps = HarnessSteps(harness, driver, report, game_directory=client.game_directory, screenshots=True)
    steps.wait_for_main_menu()
    steps.enter_world(WorldSettings("my mod world"))
    steps.run_chat_commands(["/give @s minecraft:diamond 1"])
    player_world = harness.getCurrentPlayerWorld()
    if player_world.loaded:
        steps.turn_off_day_cycle(player_world.dimensionId)
        steps.turn_off_weather(player_world.dimensionId)
    driver.screenshot("after_give")
    steps.save_and_quit()


if __name__ == "__main__":
    sys.exit(suite_main("my_mod", check_my_mod))
```

`suite_main` adds `--port`, `--game-directory`, `--repository-root`, `--output-root`, `--pause`, `--ready-timeout`, `--gradle-arg` (repeatable) and `--keep-running`, and exits `0` when every check passed. Output goes to `.tests/YYYY_MM_DD/HHMM_<name>/`: `report.json` and the screenshots. For the run, the runner sets `tutorialStep:none` and `pauseOnLostFocus:false` in the game's `options.txt` and then restores the file; pass `options={...}` to `run_client_check()` to change more.

## Results and errors

Calls that change the game return an [`OperationResult`](endpoints/wait-for-operation.md#operation-results), and a failed one throws nothing by itself. `harness_client` has what a check needs to use it; see [Recommended usage](usage.md):

| Name | Purpose |
| --- | --- |
| `ACTION_WAIT_MILLIS` | `20000`, the `waitMillis` the helpers pass; it is below the default socket timeout |
| `require_success(result, endpoint)` | Returns the payload; raises `HarnessFailure` for a failed operation and `TimeoutError` for an unfinished one |
| `run_sequence(harness, steps)` | Runs [sequence steps](endpoints/run-sequence.md), waits until the sequence is finished and returns its payload; a `HarnessFailure` names the failed step in `endpoint` |
| `HarnessFailure`, `error_keys` | The exception for refused calls, also raised by `require_success` for failed operations, and the [error key](errors.md) constants |

`run_sequence` allows the timeouts of the wait steps plus `ACTION_WAIT_MILLIS` for each other step and for getting started, then raises `TimeoutError`.

## Steps

| Step | What it does | What it records |
| --- | --- | --- |
| `wait_for_main_menu(timeout)` | Waits for the title screen | The game is on the main menu |
| `open_main_menu_item(name)` | Clicks `singleplayer`, `multiplayer`, `mods`, `options` or `language` | The item opens its screen |
| `close_screen(how)`, `return_to_main_menu(how)` | Leave a screen with `escape` or its bottom-right `button`, and confirm the main menu | Closing returns to the main menu |
| `open_world_list()` | Opens Singleplayer | As `open_main_menu_item` |
| `saved_worlds()`, `world_saved(name)` | Read the game folder's `saves`; need `game_directory` | None; plain answers |
| `world_listed(name)` | Types `name` in the world list's search box and sees whether the first row can be selected; clears the box again | None; plain answer |
| `select_first_world()` | Clicks the first world row and returns whether a world became selected | None; plain answer |
| `create_world(WorldSettings)` | Fills in the Create World screen and clicks Create New World | The create screen opened |
| `play_world(name)` | Searches, selects and plays a listed world; raises `LookupError` when none matches | Play is left of Create |
| `wait_in_world(timeout)` | Waits for the world to load and its view to show, then fakes window focus | A world is showing |
| `enter_world(settings, create_if_missing)` | Opens the world, creating it first when it does not exist; returns `opened` or `created` | The outcome |
| `run_chat_commands(commands)` | Opens chat, types and sends each command in order; the default set makes a peaceful, still day | Chat closed again |
| `turn_off_weather(dimension_id)`, `turn_off_day_cycle(dimension_id)` | Set `doWeatherCycle=false` or `doDaylightCycle=false` on the explicitly named server dimension and return the `GameRuleResult` | None |
| `save_and_quit()` | Opens the pause menu and uses Save and Quit to Title | Back on the title screen |
| `open_creative_inventory()`, `select_creative_tab(name, timeout=30)`, `close_creative_inventory()` | Opens the creative screen and selects a tab by stable ID or unambiguous localized name, paging as needed | The creative screen opened; selection is confirmed by `getCreativeTabs()` |

`WorldSettings(name, game_mode="creative", world_type="superflat")` accepts `survival`, `hardcore` or `creative`, and `default` or `superflat`, with a name of at most 32 characters.

`select_creative_tab()` prefers an exact ID match, otherwise it matches localized names case-insensitively. If names are duplicated, it raises `ValueError` and asks for the stable ID. It uses reported bounds for the current page and the screen's live page buttons for off-page tabs; see [`getCreativeTabs`](endpoints/get-creative-tabs.md).

The game-rule helpers require `LAN_SERVER` to be active (for example, a single-player client hosting an integrated server), and need the dimension ID explicitly. They raise `HarnessFailure` if the dimension is not loaded or the rule update is rejected. Disabling a cycle does not clear active weather or change the current time; see [setGameRule](endpoints/set-game-rule.md).

Steps raise `TimeoutError` when a screen never arrives, which the runner turns into a failed report with an `after_error` screenshot, and `HarnessFailure` when the harness refuses or fails a call. Several steps wait inside the game with [runSequence](endpoints/run-sequence.md). Pass no `report` to use the steps without recording.

## Sections

These steps and block helpers open a section around what they do, which shows up in the console and in [recorded videos](recording.md#sections-and-highlights):

| Method | Section title |
| --- | --- |
| `enter_world` | `World Setup: <name>` |
| `create_world`, `play_world` | `Create world`, `Open world` |
| `open_main_menu_item` | `Open menu: <item>` |
| `run_chat_commands` | `Chat commands` |
| `open_creative_inventory`, `select_creative_tab`, `close_creative_inventory` | `Open inventory`, `Select tab: <name>`, `Close inventory` |
| `save_and_quit` | `Save and quit` |
| `place_block`, `break_block` | `Place block`, `Break block` |

Your own helpers can do the same with `harness.section(title)`. A helper that also accepts harness objects other than `HarnessClient`, such as a test fake, can use `section(harness, title)` and `highlight_slots(harness, indexes, label)` from `harness_sections`, which do nothing when the object has no such method.

## Blocks

`HarnessBlocks(harness)` finds, places and breaks blocks as the local player without screenshots. It reads the world with [getBlock](endpoints/get-block.md) and [scanBlocks](endpoints/scan-blocks.md), turns with [aimAt](endpoints/aim-at.md), confirms the target with [raytrace](endpoints/raytrace.md), then sends real mouse input, so the game's own rules apply.

```python
from builtbroken_testkit.client.testkit_harness.ttypes import BlockPosition
from builtbroken_testkit.helpers.harness_blocks import HarnessBlocks

blocks = HarnessBlocks(harness)
position = BlockPosition(2, 4, -2)
blocks.place_block(position)  # places whatever is held
print(blocks.find_block(["stone"]))
blocks.break_block(position)
```

| Method | What it does |
| --- | --- |
| `block(position)` | The `BlockInfo` at a position |
| `find_blocks(keys, radius=8, properties=None)` | Matching blocks in a cube around the eyes, nearest first; `radius` is at most 15 |
| `find_block(...)` | The nearest of those, or `None` |
| `look_at(position)` | Turns to the block and confirms the crosshair is on it |
| `place_block(position)` | Sneaks, clicks a neighbor's face and waits for the block to appear and stay |
| `break_block(position, timeout=30)` | Holds the attack button until the block is gone |

The player must be within reach, no screen may be open, and for placing they must hold the block. The helpers do not walk; move the player with [teleportPlayer](endpoints/teleport-player.md). A step that cannot be done raises `BlockError`; its `reason` is `no_block`, `not_replaceable`, `no_support`, `out_of_reach`, `obstructed`, `screen_open`, `not_loaded` or `timed_out`.

`place_block` and `break_block` fake window focus while they act and restore it afterwards. They were checked live in a container client with [`check_block_interaction.py`](../../examples/python/check_block_interaction.py), not against a dedicated server.

## Entities

`HarnessEntities(harness)` finds the entities around the local player with [getEntity](endpoints/get-entity.md) and [scanEntities](endpoints/scan-entities.md).

```python
from builtbroken_testkit.helpers.harness_entities import HarnessEntities

entities = HarnessEntities(harness)
for pig in entities.find_entities(keys=["pig"], radius=16):
    print(pig.uuid, pig.properties["health"])
```

| Method | What it does |
| --- | --- |
| `find_entities(keys=None, radius=8, names=None, properties=None)` | Matching entities in a cube around the player's feet, nearest first, without the player; `radius` is at most 256 |
| `find_entity(...)` | The nearest of those, or `None` |

Both read the client's world, which only holds the entities the server has sent to it.

## Checking for existing worlds

`enter_world` decides whether a world exists in one of two ways:

- With `game_directory` it reads `saves/<name>/level.dat` through `world_saved()`. This works before the client starts and does not depend on what the screen shows.
- Without it, it asks the game's world list through `world_listed()`. That works for a container whose game folder is not mounted, but a search is a substring match, so a world named `demo 2` also satisfies a search for `demo`.

## Containers

The same steps run inside the [container checks](../dev/container-checks.md), which use `container_suite` instead of `client_suite`. `container_suite` is in `python/tools`, those scripts are in `examples/python`, and neither is part of the zip.

## Limits

- The steps find main-menu, world-list and Create World buttons by reading order and vanilla 1.14.4 screen geometry, so mods that add buttons to those screens can change which button is "first". Creative tab IDs, page numbers and bounds come from the harness; tab selection does not assume strip order.
- The harness cannot read text, so checks compare screens, element counts and screenshots instead of reading a text box.
- The steps are tested against a fake game that reproduces the screen layout (`python/helpers/tests/fake_game.py`) and were moved out of scripts that ran against a real client. The scripts as refactored onto the steps, and `client_suite` against a real `runClient`, have not been re-run live.
- The wheel build and isolated installation smoke check pass locally; the GitHub release workflow has not yet been run.
