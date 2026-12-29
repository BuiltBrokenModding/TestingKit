# Python helpers for client checks

Python modules for writing checks that drive a real Minecraft 1.14.4 client through the [harness](README.md): start the client, wait for the main menu, open menus, check for and create worlds, run chat commands, use the creative inventory, and save a pass/fail report. The same modules ship in a zip next to the library jar, so a mod workspace can run its own checks with the client it already builds.

## What ships

`.\gradlew.bat pythonHelpersZip` writes `build/distributions/<artifact>-<version>-python.zip`, which is also published with the library. It unpacks to a `testkit-python` folder:

| Path | Purpose |
| --- | --- |
| `harness_client.py`, `harness_action_log.py` | Authenticated Thrift client for the harness |
| `testkit_harness/` | Generated Thrift bindings |
| `harness_test_utils.py` | `start_client()` launches `runClient` with a fresh token; `StartedClient` waits for readiness and stops the client; `create_test_output_directory()` |
| `client_suite.py` | `run_client_check()` and `suite_main()`: start the client, run one check function, save the report, stop the client |
| `harness_driver.py` | `HarnessDriver` (wait for a screen, click, type, screenshot), screen-element helpers, GUI-scale arithmetic, PNG checks, `CheckReport` |
| `harness_steps.py` | `HarnessSteps`: the reusable player-level steps listed below |
| `harness_worlds.py` | File-level helpers: `world_exists`, `list_worlds`, `temporary_options` |
| `examples/check_client_world.py` | A complete check to copy |
| `requirements.txt` | The Thrift runtime to install |

The same files are in `src/main/python` of this repository, except `examples/`, which is `src/test/python/check_client_world.py`.

## Set up

1. Install the Thrift runtime: `python -m pip install -r requirements.txt`.
2. Put the `testkit-python` folder on `PYTHONPATH`, for example `$env:PYTHONPATH = 'C:\path\to\testkit-python'`. The Thrift bindings are inside that folder, so one entry is enough.
3. Make the harness start with your client: add the TestKit jar to the game's classpath and the `testkit.harness.thrift.port` property to the run configuration. See [Starting the harness](README.md#starting-the-harness).
4. `start_client()` runs `gradlew runClient` in a repository root. Pass `repository_root=` (and `game_directory=` when the run folder is not `.tests/client`) to point it at your workspace; the `runClient` task there must accept `-PtestkitHarnessPort` and `-PtestkitBlockOsInput`, as this repository's does.

## Write a check

A check is a function `check(client, harness, driver, report)`. Build the steps inside it and call them in order; each step waits for the screen it expects and records a named result in the report:

```python
import sys

from client_suite import suite_main
from harness_steps import HarnessSteps, WorldSettings


def check_my_mod(client, harness, driver, report):
    steps = HarnessSteps(harness, driver, report, game_directory=client.game_directory, screenshots=True)
    steps.wait_for_main_menu()
    steps.enter_world(WorldSettings("my mod world"))
    steps.run_chat_commands(["/give @s minecraft:diamond 1"])
    driver.screenshot("after_give")
    steps.save_and_quit()


if __name__ == "__main__":
    sys.exit(suite_main("my_mod", check_my_mod))
```

`suite_main` adds `--port`, `--game-directory`, `--repository-root`, `--output-root`, `--pause`, `--ready-timeout`, `--gradle-arg` (repeatable) and `--keep-running`, and exits `0` when every check passed. Output goes to `.tests/YYYY_MM_DD/HHMM_<name>/`: `report.json` and the screenshots. For the run, the runner sets `tutorialStep:none` and `pauseOnLostFocus:false` in the game's `options.txt` and then restores the file; pass `options={...}` to `run_client_check()` to change more.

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
| `wait_in_world(timeout)` | Waits for the world view, lets it settle, fakes window focus | A world is showing |
| `enter_world(settings, create_if_missing)` | Opens the world, creating it first when it does not exist; returns `opened` or `created` | The outcome |
| `run_chat_commands(commands)` | Opens chat, types and sends each command in order; the default set makes a peaceful, still day | Chat closed again |
| `save_and_quit()` | Opens the pause menu and uses Save and Quit to Title | Back on the title screen |
| `open_creative_inventory()`, `select_creative_tab(origin, slot)`, `close_creative_inventory()` | Opens the creative screen, returns its corner, clicks one of the 12 tabs (`CREATIVE_TABS`) | The creative screen opened |

`WorldSettings(name, game_mode="creative", world_type="superflat")` accepts `survival`, `hardcore` or `creative`, and `default` or `superflat`, with a name of at most 32 characters.

Steps raise `TimeoutError` when a screen never arrives, which the runner turns into a failed report with an `after_error` screenshot. Pass no `report` to use the steps without recording.

## Checking for existing worlds

`enter_world` decides whether a world exists in one of two ways:

- With `game_directory` it reads `saves/<name>/level.dat` through `world_saved()`. This works before the client starts and does not depend on what the screen shows.
- Without it, it asks the game's world list through `world_listed()`. That works for a container whose game folder is not mounted, but a search is a substring match, so a world named `demo 2` also satisfies a search for `demo`.

## Containers

The same steps run inside the [container checks](../dev/container-checks.md), which use `container_suite` instead of `client_suite`. Those scripts live in `src/test/python` and are not part of the zip.

## Limits

- The steps find buttons by reading order and vanilla 1.14.4 screen geometry. A mod that adds buttons to the main menu, world list or Create World screen can change which button is "first" and needs its own lookup.
- The harness cannot read text, so checks compare screens, element counts and screenshots instead of reading a text box.
- The steps are tested against a fake game that reproduces the screen layout (`src/test/python/fake_game.py`) and were moved out of scripts that ran against a real client. The scripts as refactored onto the steps, and `client_suite` against a real `runClient`, have not been re-run live.
- `pythonHelpersZip` has been built, but publishing it has not been run.
