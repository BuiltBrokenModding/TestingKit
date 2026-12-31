# Recording a client run

Record the Minecraft window while a Python test drives it, then render one video you can replay to see what happened. Back to the [harness overview](README.md).

The rendered video has three areas:

| Area | Shows |
| --- | --- |
| Top left | The recorded game window with a cursor arrow, click rings and any [highlight boxes](#sections-and-highlights) a script asks for drawn on it |
| Strip below the game | Keys held, mouse buttons held, and the cursor position |
| Panel to the right | Every harness (Thrift) call: time, method, arguments, duration, and result or error, grouped by the script's [sections](#sections-and-highlights) |

Only highlight labels put text over the game. The cursor arrow turns red while a mouse button is held, and a ring expands from each click. The cursor and clicks come from two sources on one timeline: the real mouse (`inputs.jsonl`) and the harness's own `setMousePosition`, `sendMouseButtonEvent` and `clickMouseButton` calls (`actions.jsonl`). Tests should use the harness calls, which send no operating system input; see [sendMouseButtonEvent](endpoints/send-mouse-button-event.md) and [clickMouseButton](endpoints/click-mouse-button.md).

The tools are in `python/tools`; they are not part of the Java library artifact. They need [ffmpeg](https://ffmpeg.org/) on the `PATH` (or `--ffmpeg <path>`).

This page covers recording a desktop client. For videos of the containerized client, see [harness cursor in videos](../dev/container-checks.md#harness-cursor-in-videos).

## What gets recorded

A recording directory (by default `.tests/YYYY_MM_DD/HHMM_{test_name}`) holds:

| File | Content |
| --- | --- |
| `recording.mkv` | Video of the game window. Matroska is used so a crash still leaves a playable file. |
| `recording.json` | Capture region, frame rate, test name, recording timestamps, and metadata about the generated video |
| `inputs.jsonl` | Keys, mouse buttons, and cursor positions, one JSON event per line |
| `actions.jsonl` | Harness calls, one JSON record per line (written by the Python client) |
| `overlay.ass`, `composed.mp4` | Written by the render step; the MP4 includes title, creation-time, run details in its comment, and FFmpeg/libx264 encoder metadata |
| `thumbnail.ass`, `composed_thumbnail.jpg` | Written by the render step; the JPEG uses the earliest logged harness action, or the first frame if there are no actions, and shows the test name and recording date |

The raw video is never modified, so you can re-render it after changing the layout. The thumbnail is extracted from the composed video, so it includes the same cursor and harness-call overlay as the selected moment in the video.

## Record from the command line

```powershell
python python/tools/record_session.py --test-name test_main_menu --compose
```

The script waits for a window whose title is `Minecraft` or starts with `Minecraft ` or `Minecraft*` (for example `Minecraft* 1.14.4`), records that window's client area, and stops on Ctrl+C or after `--duration <seconds>`. Start it before or after `runClient`; it waits up to `--wait-timeout` seconds (default 300) for the window. `--compose` renders the video when recording stops; without it, render later with:

```powershell
python python/tools/compose_recording.py .tests\2026_12_28\1004_test_main_menu
```

Other options: `--output-dir`, `--window-title`, `--framerate`, `--no-input`, `--region X Y WIDTH HEIGHT` and `--display` (Linux). Run either script with `--help` for the full list.

## Record from a Python test

```python
from harness_client import HarnessClient
from harness_test_utils import start_client
from recording_session import RecordingSession, Win32Api, wait_for_window
from compose_recording import compose

api = Win32Api()
client = start_client("test_main_menu")
try:
    window, region = wait_for_window(api, "Minecraft", timeout=300)
    with RecordingSession(client.output_directory, region, window, api, test_name="test_main_menu"):
        with HarnessClient("127.0.0.1", client.port, client.token) as harness:
            harness.setMousePosition(120.5, 64.0, 2000)  # logged to actions.jsonl
finally:
    client.stop()
compose(client.output_directory)
```

While a `RecordingSession` is running it sets `TESTKIT_HARNESS_ACTION_LOG` in the current process, so every `HarnessClient` created there logs its calls. If the calls come from another process, set that variable to the `actions.jsonl` path in that process's environment.

## Log harness calls without recording video

`HarnessClient` logs its calls to a JSON Lines file when given `action_log=ActionLog(path)` (from `harness_action_log`) or when `TESTKIT_HARNESS_ACTION_LOG` names the file. Each record has `method`, `args`, `t` (start, epoch seconds), `duration_ms`, and `result` or `error`. An [`OperationResult`](endpoints/wait-for-operation.md#operation-results) is logged by its state and payload, and as an `error` when the operation failed. Binary results such as screenshots are logged by length, and the launch token is never logged.

## Sections and highlights

A script can say what it is doing and point at parts of the screen. This only affects the console, `actions.jsonl` and the replay video; nothing changes in the game or the harness mod.

```python
with harness.section("Watching slots"):
    with harness.highlight_slots((2,), "Output"):
        wait_for_output()
```

| `HarnessClient` method | Effect |
| --- | --- |
| `section(title)` | Prints `Start: <title>` and `End: <title>`, adding `(failed)` when an error leaves the block. The video panel shows the same lines, indents what is inside them, and pins the open section path (`World Setup > Open inventory`) above the calls. |
| `highlight_slots(indexes, label=None)` | Draws a box around each container slot, with the label above the first. |
| `highlight_area(bounds, label=None)` | Draws a box around a `ScreenBounds` or `(x1, y1, x2, y2)` in GUI-scaled coordinates. |

- Sections nest, so helpers called inside your section appear inside it. `HarnessSteps` and `HarnessBlocks` [name their own sections](python-helpers.md#sections).
- A box is measured once, when its block starts, and stays until the block ends. End the block before the screen closes or changes.
- A slot that cannot be measured prints a warning and the script continues.
- Without an action log, sections only print and highlights make no harness calls.

[`check_furnace_smelt_ui.py`](../../examples/python/check_furnace_smelt_ui.py) uses both. A container recording of that flow, made on 2026-12-31 at 1280x720, showed the panel sections and the boxes aligned with the furnace slots.

## How it works

- **Window capture.** The recorder finds the game window with the Windows API and captures only its client area from the desktop with ffmpeg's `gdigrab`. Capturing the desktop region avoids the black frames that window capture can give for OpenGL windows. The system cursor is not drawn in the video; the overlay draws it from the input log.
- **Input log.** A poller reads key and mouse state every 10 ms, and it logs only while the game window has focus, so keystrokes typed into other applications are never recorded. Positions are relative to the captured area, so they line up with the video. Leaving the window or losing focus logs a `mouse_hidden` event, which hides the cursor arrow until the pointer returns.
- **Time sync.** The first frame's time is estimated from ffmpeg's progress output, typically within about 0.1 seconds; the launch time is the fallback. All logs use epoch seconds, so they share one clock.
- **Harness mouse.** The game does not draw a cursor, and harness moves and clicks never reach the OS, so the input log has nothing for them. The render step converts logged `setMousePosition`, `sendMouseButtonEvent` and `clickMouseButton` calls into cursor and click events. Failed calls are skipped, so a press refused by the expected-position guard draws no click. A `clickMouseButton` call becomes a press at the call time and a release when the call returned, and every button event uses the last logged cursor position, not the position the result reports. It scales GUI coordinates to video pixels with `ceil(window / scale)` as the GUI size, taking the scale from `gui_scale` in `recording.json` if present, and otherwise from Minecraft's Auto rule. Add `gui_scale` to `recording.json` when the GUI scale option is fixed. A call is drawn at the time it was made, so it can lead the game's redraw by a frame or two.
- **Render.** `compose_recording.py` pads the video to a larger canvas and burns in an ASS subtitle script built by `recording_overlay.py`. The script holds the strip text, the call panel, the cursor, the click rings and the highlight boxes.

## Limits

- **Input logging is Windows only.** On Linux, `record_session.py` records video with ffmpeg's `x11grab` (pass `--region`) but not input. Harness calls are still logged.
- **The window must stay put.** The capture region is fixed when recording starts. Moving or resizing the window mid-recording misaligns the video and cursor.
- **Short taps can be missed.** The poller samples every 10 ms, so a press shorter than that may not be logged.
- **Checked on the main menu only.** A live `runClient` run (a Python script driving the harness plus real key presses and a click) was recorded and rendered correctly: the window was found, the cursor, click ring, keys, and harness calls lined up with the video. How the cursor looks while Minecraft has grabbed the mouse during gameplay has not been observed.
- **Harness mouse coordinates are scaled.** `setMousePosition` takes GUI-scaled coordinates, while the video and `inputs.jsonl` use physical pixels. With a GUI scale of 2, a harness move to `(100, 60)` appears at `(200, 120)` in the video. The scale depends on the window size, so read it from the run rather than assuming it.
- **Window size.** `start_client` opens the game at half the width and half the height of the active display (see the [harness overview](README.md#from-python)). A live run on a 3840x2160 display recorded a 1920x1080 window and rendered a 2400x1240 video. Pass `-PmcWidth` or `-PmcHeight` in `gradle_arguments` to override. The overlay text size is fixed, so it looks small beside a large window.
- **Checked at several scales.** Live runs at 854x480, 1280x720, 1920x1080, 2560x1440, an odd 1001x701 and a tall 1000x900 window, with GUI scales from 1 to 6, found no scaling faults. `setMousePosition` then `getMousePosition` agreed, the screen cursor landed on the expected pixel, and a real click on a menu button opened the next screen. Screenshots, region crops, the input log, and the cursor overlay matched the window size. The cursor can end up to 1 physical pixel from the requested spot, because the OS stores whole pixels. That is up to 0.5 GUI units at scale 2, 0.33 at scale 3, and 0.17 at scale 6, so allow that tolerance when comparing positions. The GUI size is `ceil(window / scale)`. With the GUI scale set to auto, Minecraft picks the largest scale that leaves at least 320x240 GUI units.
- **Harness input checked live on the main menu.** A run that drove the menu only through `setMousePosition` and the harness's earlier `setMouseButton` call (since replaced by `sendMouseButtonEvent` and `clickMouseButton`) left the Windows cursor on its parked spot for the whole run. The click opened the world selection screen, and the video showed the cursor and click ring on the Singleplayer button. The overlay position for harness calls was only compared with the video at the default Auto GUI scale. The overlay's handling of the new calls is covered by unit tests; no video was rendered from a run that used them.
- **Blocked clients log little OS input.** With [OS input blocking](README.md#blocking-operating-system-input) on (the `start_client` default), the game ignores the real mouse and keyboard. A disabled Windows window cannot take focus, so the poller, which logs only while the game window has focus, normally records nothing and the overlay shows harness calls only.
- **Other windows can cover the game.** The capture is of a screen region, so any window in front of the game appears in the video. A blocked client cannot take focus, so it can stay behind your editor; a first recording of `capture_creative_tabs.py` filmed the editor instead of the game. `Win32Api.set_topmost` keeps the game window on top, and `capture_creative_tabs.py --record` uses it. A live run with it rendered the game, the harness cursor and the call panel together.
- **No console output yet.** The right panel shows harness calls only. Console or other live information is a planned extension.
- **Sequence steps are not drawn.** A [runSequence](endpoints/run-sequence.md) call is one line in the panel, and mouse moves and clicks made by its steps draw no cursor or click ring.

## Source and tests

- Recorder, input poller, window lookup: [`recording_session.py`](../../python/tools/recording_session.py), tests in [`test_recording_session.py`](../../python/tools/tests/test_recording_session.py)
- Overlay builder: [`recording_overlay.py`](../../python/tools/recording_overlay.py), tests in [`test_recording_overlay.py`](../../python/tools/tests/test_recording_overlay.py)
- Render step, including a real ffmpeg run: [`compose_recording.py`](../../python/tools/compose_recording.py), tests in [`test_compose_recording.py`](../../python/tools/tests/test_compose_recording.py)
- Harness call log: [`harness_action_log.py`](../../python/client/harness_action_log.py), tests in [`test_harness_action_log.py`](../../python/client/tests/test_harness_action_log.py)
