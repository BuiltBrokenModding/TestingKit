# Container checks

Python scripts in `examples/python` that start the [container](docker-client.md), drive the game through the harness and report pass or fail. They need only Python, the Thrift runtime from `python/requirements.txt`, and Podman or Docker; no window system or physical display on the host. Each script starts its own fresh container and removes it afterwards.

## Run them

Build the image once from the repository root, then run one script or the whole set:

```powershell
podman build -t testkit-harness .
python examples/python/run_container_checks.py
python examples/python/run_container_checks.py --only main_menu navigation
python examples/python/check_container_main_menu.py --screen 1920x1080
```

The engine is Podman when found, otherwise Docker. Set `TESTKIT_CONTAINER_ENGINE` to `podman` or `docker`, or pass `--engine`, to choose. On a Podman machine give the VM at least 6 GiB of memory first (see [Requirements](docker-client.md#requirements)). The first container fills a named volume, `testkit-gradle-cache`, with the Gradle and Minecraft downloads; later containers reuse it and the client reaches the main menu in about 40 seconds on the machine used for the results below.

Output goes to `.tests/YYYY_MM_DD/HHMM_<name>/`: `report.json`, the screenshots and videos, `container.log`, and `game/` (the game's own folder with `logs/`, `crash-reports/` and `saves/`). The exit code is non-zero when any check fails.

After every check the runner saves `container.log`, then adds one check per file left in the output folder (every PNG has a valid header, every MP4 has a valid header, JSON parses, logs are not empty) and requires `container.log` and `game/logs/latest.log`, so a copy that silently failed turns the report red. The report is written after those checks.

## Harness cursor in videos

The harness moves the game's own cursor and clicks inside the game, so the X11 display never sees either, and a plain recording of the display shows no harness cursor. `stop_video()` therefore writes two videos and a poster:

| File | Content |
| --- | --- |
| `<name>.mp4` | The display as recorded. The X11 pointer is drawn only when OS input is not blocked |
| `<name>_composed.mp4` | The same video with the harness cursor, click rings, and a panel of harness calls; includes title, creation-time, run details in its comment, and FFmpeg/libx264 encoder metadata |
| `<name>_thumbnail.jpg` | A poster from the earliest harness action (or the first frame if there are no actions), labeled with the test name and recording date |
| `recording.json` | Test identity, capture/creation timestamps, video encoder, and thumbnail selection details |

The annotated copy and thumbnail are rendered by the `ffmpeg` inside the container, so the host does not need it. They are built from `actions.jsonl`, which records the calls made through `container.harness()` (the connection the check scripts use). Calls made through a `HarnessClient` you create yourself are only drawn if you give it that log; see [logging harness calls](../harness/recording.md#log-harness-calls-without-recording-video).

To hide the X11 pointer, block OS input: `--block-os-input`, or `block_os_input=True` in code (including `attach_container()`, which cannot detect how the container was started). The video check blocks it by default; `--no-block-os-input` turns that off.

Live runs of the video check at 1280x720, with a full-size window and with an 800x600 window, showed the harness cursor on the clicked button and the click ring as the next screen opened.

## Volumes and overrides

The output folder is mounted into the container at `/artifacts`, and its `game` subfolder is mounted as the game's folder. Both are written while the test runs, so the video, the game's logs and any crash report are on the host even when the container is killed, runs out of memory or is removed. A test that force-removed the container eight seconds into a recording still left a readable video (135 frames), `container.log` and `game/logs`.

To start a test with prepared settings, put the files in a folder laid out like the game folder and pass it in:

```powershell
python examples/python/check_container_video.py --overrides .scratch/overrides_demo
python examples/python/run_container_checks.py --only world --overrides my-overrides
```

The folder is mounted read-only at `/overrides` and copied over the game folder before the game starts. It can hold `options.txt`, `config/`, `mods/`, `saves/` and `servers.dat`. A supplied `options.txt` replaces the seeded one, so include `tutorialStep:none` and `pauseOnLostFocus:false` in it. In code, pass `overrides=` to `start_container()` or `run_check()`; `game_volume=False` keeps the game folder inside the container. See [Volumes](docker-client.md#volumes) for the paths and the Linux permissions note.

## Checks against a Compose container

To test the Compose setup itself, start it with the folders the checks will write to, then attach the scripts to the running container. Attached scripts use the container's token from `TESTKIT_HARNESS_TOKEN`, leave the container running, and write into `--output-directory`, which must be the folder Compose mounts at `/artifacts` (the game folder is its `game` subfolder):

```powershell
$out = "$PWD\.tests\compose_run"
New-Item -ItemType Directory -Force "$out\game", "$out\overrides" | Out-Null
$env:TESTKIT_HARNESS_TOKEN = [Convert]::ToBase64String((1..32 | ForEach-Object { Get-Random -Maximum 256 }) -as [byte[]])
$env:TESTKIT_ARTIFACTS_DIR = $out; $env:TESTKIT_GAME_DIR = "$out\game"; $env:TESTKIT_OVERRIDES_DIR = "$out\overrides"
podman compose up --build --detach
python examples/python/check_container_main_menu.py --attach minecraftjunit_minecraft-client_1 --output-directory $out
podman compose down
```

The container name is `<project>_minecraft-client_1`, where the project is the lower-cased repository folder name; `podman ps` shows it. Every script rewrites `report.json` in the shared folder, so copy it aside between scripts. `--port` selects another host port. The main menu, navigation, input, video and world checks passed this way, and the output was still on the host after `compose down`. The screen size is set by the Compose environment (`TESTKIT_SCREEN_WIDTH` and `TESTKIT_SCREEN_HEIGHT`), not by `--screen`, so pass `--screen` only when it matches.

## Steps, from simple to involved

| Step | Script | What it confirms |
| --- | --- | --- |
| `main_menu` | `check_container_main_menu.py` | Harness ready, phase `MAIN_MENU`, every client endpoint available, screenshot and region crop sizes, outside capture of the display, mouse round trip |
| `navigation` | `check_container_navigation.py` | Singleplayer, Multiplayer, Mods, Options and Language open the expected screen and return with both Escape and the back button |
| `input` | `check_container_input.py` | Mouse moves to the corners, hover highlight, left and right click targets, the expected-position guard, press then release, Escape, rejected invalid keys and text, typing into the world search box |
| `os_input` | `check_container_os_input.py` | With blocking off, real X11 pointer, click and key events reach the game; with blocking on they are ignored and harness input still works |
| `screen_sizes` | `check_container_screen_sizes.py` | 854x480, 1280x720, 1920x1080 and an 800x600 window on a 1280x720 display: screenshot size, GUI scale, mouse round trips, click placement |
| `video` | `check_container_video.py` | Recording the display with `ffmpeg` while navigating, with OS input blocked: video size, length, frame count, sampled frames and the [annotated copy](#harness-cursor-in-videos) |
| `world` | `check_container_world.py` | Create a creative Superflat world, inspect server dimensions, reject invalid game-rule updates, change and read back Nether rules before and after saving/reopening, search and select it, switch creative tabs and move an item between hotbar slots |

## Building blocks

- `container_harness.py` (in `python/tools`, as is `container_suite.py`): `start_container()` returns a `StartedContainer` with the port, token, output directory and helpers for `xdotool` input, display screenshots and video capture. The token is passed to the engine by variable name, never on the command line. `attach_container()` returns the same object for a container someone else started (Compose) and leaves it running when stopped.
- `harness_driver.py` (in `python/helpers`, shipped with the library): `HarnessDriver` (wait for a screen, click an element, type, screenshot), screen-element helpers, GUI-scale arithmetic, PNG checks, `validate_artifacts()` and `CheckReport`.
- `harness_steps.py` and `harness_worlds.py` (also in `python/helpers`): the reusable steps the checks are built from, such as opening a main menu item, creating or entering a world, running chat commands, saving and quitting, and using the creative inventory. They are shared with checks against a local client; see [Python helpers for client checks](../harness/python-helpers.md).
- `container_suite.py`: `run_check()` and `suite_main()` wrap one check function, so a new check is a function `check(container, harness, driver, report)` plus a two-line `main`.

`test_container_harness.py`, `test_harness_driver.py`, `test_harness_steps.py` and `test_harness_worlds.py` cover these modules and run with the other Python tests; the steps are tested against `fake_game.py`, a stand-in client with the same screen layout.

## Limits

- The harness API has no call that reads text, so checks compare screenshots or screen names instead. A text box is checked by seeing its pixels change, not by reading its contents.
- Button positions are found by reading order on the screen, for example Options is the fifth text button on the 1.14.4 main menu.
- Creative inventory slot positions assume the vanilla 1.14.4 layout, as in [`capture_creative_tabs.py`](../harness/README.md#from-python).
- Screenshots in the container show a software-rendered frame. The X11 cursor appears in captures taken from outside the game, not in harness screenshots.
