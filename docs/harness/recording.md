# Recording a client run

Record the Minecraft window while a Python test drives it, then render one video you can replay to see what happened. Back to the [harness overview](README.md).

The rendered video has three areas:

| Area | Shows |
| --- | --- |
| Top left | The recorded game window, untouched except for a cursor arrow and click rings drawn on it |
| Strip below the game | Keys held, mouse buttons held, and the cursor position |
| Panel to the right | Every harness (Thrift) call: time, method, arguments, duration, and result or error |

Text never covers the game. The cursor arrow turns red while a mouse button is held, and a ring expands from each click.

The tools are examples in `src/test/python`; they are not part of the Java library artifact. They need [ffmpeg](https://ffmpeg.org/) on the `PATH` (or `--ffmpeg <path>`).

## What gets recorded

A recording directory (by default `.tests/{test_name}_{YYYY_MM_DD_HHMM}`) holds:

| File | Content |
| --- | --- |
| `recording.mkv` | Video of the game window. Matroska is used so a crash still leaves a playable file. |
| `recording.json` | Capture region, frame rate, and the epoch time of the first frame |
| `inputs.jsonl` | Keys, mouse buttons, and cursor positions, one JSON event per line |
| `actions.jsonl` | Harness calls, one JSON record per line (written by the Python client) |
| `overlay.ass`, `composed.mp4` | Written by the render step |

The raw video is never modified, so you can re-render it after changing the layout.

## Record from the command line

```powershell
python src/test/python/record_session.py --test-name test_main_menu --compose
```

The script waits for a window whose title is `Minecraft` or starts with `Minecraft ` or `Minecraft*` (for example `Minecraft* 1.14.4`), records that window's client area, and stops on Ctrl+C or after `--duration <seconds>`. Start it before or after `runClient`; it waits up to `--wait-timeout` seconds (default 300) for the window. `--compose` renders the video when recording stops; without it, render later with:

```powershell
python src/test/python/compose_recording.py .tests\test_main_menu_2026_12_28_1004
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
    with RecordingSession(client.output_directory, region, window, api):
        with HarnessClient("127.0.0.1", client.port, client.token) as harness:
            harness.setMousePosition(120.5, 64.0)  # logged to actions.jsonl
finally:
    client.stop()
compose(client.output_directory)
```

While a `RecordingSession` is running it sets `TESTKIT_HARNESS_ACTION_LOG` in the current process, so every `HarnessClient` created there logs its calls. If the calls come from another process, set that variable to the `actions.jsonl` path in that process's environment.

## Log harness calls without recording video

`HarnessClient` logs its calls to a JSON Lines file when given `action_log=ActionLog(path)` (from `harness_action_log`) or when `TESTKIT_HARNESS_ACTION_LOG` names the file. Each record has `method`, `args`, `t` (start, epoch seconds), `duration_ms`, and `result` or `error`. Binary results such as screenshots are logged by length, and the launch token is never logged.

## How it works

- **Window capture.** The recorder finds the game window with the Windows API and captures only its client area from the desktop with ffmpeg's `gdigrab`. Capturing the desktop region avoids the black frames that window capture can give for OpenGL windows. The system cursor is not drawn in the video; the overlay draws it from the input log.
- **Input log.** A poller reads key and mouse state every 10 ms, and it logs only while the game window has focus, so keystrokes typed into other applications are never recorded. Positions are relative to the captured area, so they line up with the video. Leaving the window or losing focus logs a `mouse_hidden` event, which hides the cursor arrow until the pointer returns.
- **Time sync.** The first frame's time is estimated from ffmpeg's progress output, typically within about 0.1 seconds; the launch time is the fallback. All logs use epoch seconds, so they share one clock.
- **Render.** `compose_recording.py` pads the video to a larger canvas and burns in an ASS subtitle script built by `recording_overlay.py`. The script holds the strip text, the call panel, the cursor, and the click rings.

## Limits

- **Input logging is Windows only.** On Linux, `record_session.py` records video with ffmpeg's `x11grab` (pass `--region`) but not input. Harness calls are still logged.
- **The window must stay put.** The capture region is fixed when recording starts. Moving or resizing the window mid-recording misaligns the video and cursor.
- **Short taps can be missed.** The poller samples every 10 ms, so a press shorter than that may not be logged.
- **Checked on the main menu only.** A live `runClient` run (a Python script driving the harness plus real key presses and a click) was recorded and rendered correctly: the window was found, the cursor, click ring, keys, and harness calls lined up with the video. How the cursor looks while Minecraft has grabbed the mouse during gameplay has not been observed.
- **Harness mouse coordinates are scaled.** `setMousePosition` takes GUI-scaled coordinates, while the video and `inputs.jsonl` use physical pixels. With a GUI scale of 2, a harness move to `(100, 60)` appears at `(200, 120)` in the video.
- **No console output yet.** The right panel shows harness calls only. Console or other live information is a planned extension.

## Source and tests

- Recorder, input poller, window lookup: [`recording_session.py`](../../src/test/python/recording_session.py), tests in [`test_recording_session.py`](../../src/test/python/test_recording_session.py)
- Overlay builder: [`recording_overlay.py`](../../src/test/python/recording_overlay.py), tests in [`test_recording_overlay.py`](../../src/test/python/test_recording_overlay.py)
- Render step, including a real ffmpeg run: [`compose_recording.py`](../../src/test/python/compose_recording.py), tests in [`test_compose_recording.py`](../../src/test/python/test_compose_recording.py)
- Harness call log: [`harness_action_log.py`](../../src/main/python/harness_action_log.py), tests in [`test_harness_action_log.py`](../../src/test/python/test_harness_action_log.py)
