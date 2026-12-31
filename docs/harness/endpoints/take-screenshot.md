# takeScreenshot

Captures the active Minecraft client framebuffer and returns its PNG-encoded bytes. Back to the [harness overview](../README.md).

## Signature

```thrift
binary takeScreenshot() throws (1: HarnessFailure failure)
```

Takes no arguments and is available only in a physical `CLIENT` environment. A client hosting an integrated server is also a `CLIENT`. A dedicated server call is refused with `error.endpoint.unsupported_environment`; see [getEndpoints](get-endpoints.md). Without a window or framebuffer it fails with `error.window.unavailable`; see [Harness errors](../errors.md).

## Image data

The returned bytes are a complete PNG image at the Minecraft framebuffer's pixel resolution, before GUI scaling. It captures the current rendered game frame, including visible game UI and HUD; it does not capture the desktop, operating-system window borders, or other applications. The endpoint returns the image over Thrift and does not save a screenshot file in the game directory.

The framebuffer is read on the Minecraft client thread, and the copied pixel data is encoded as PNG before the response is returned. Calls wait for capture to complete. Java clients receive Thrift `binary` as a `ByteBuffer` and can copy its remaining bytes before using or saving the PNG.

## Example

```java
ByteBuffer screenshot = client.takeScreenshot();
byte[] png = new byte[screenshot.remaining()];
screenshot.get(png);
Files.write(Paths.get("test-screenshot.png"), png);
```

The connection must be authenticated with the launch token like every other harness call. The harness uses plain TCP without encryption; do not expose it on an untrusted network. See [Starting the harness](../README.md#starting-the-harness).

## Save a screenshot for local inspection

With the game and harness running, run this from a PowerShell session that has the same `TESTKIT_HARNESS_TOKEN` value as the game:

```powershell
python examples\python\capture_harness_screenshot.py
```

On macOS or Linux, use `python3 examples/python/capture_harness_screenshot.py` from the repository root.

The screenshot script and its tests live in `examples/python`, so they are maintained with the project but are not included in the Java library artifact. The script uses the reusable client and generated Thrift bindings from `python/client`; install its Apache Thrift runtime with `python -m pip install -r python/requirements.txt` from the repository root. It does not require Gradle. It authenticates using `TESTKIT_HARNESS_TOKEN`, checks the PNG structure and chunk checksums, and saves the image to `.tests/YYYY_MM_DD/HHMM_test_screenshot/latest.png` by default. The `.tests/` directory is ignored by Git and can be opened by a local image viewer or an image-capable agent. Select a descriptive directory name such as `test_main_menu` with `--test-name`; if the same name is used more than once in a minute, a numeric suffix keeps each default run in a separate folder. To group several captures from one test, pass the same `--output-dir` on every call and choose distinct `--image-name` values. The directory is created when needed, and `.png` is added to names that omit it. Reusing the same directory and image name overwrites that image. `--output` remains available for an exact file path and cannot be combined with `--image-name` or `--output-dir`:

```powershell
python examples\python\capture_harness_screenshot.py --host 127.0.0.1 --port 9090 --output-dir .tests\2026_12_28\0743_test_inventory --image-name inventory-screen
```

To capture only part of the framebuffer, use [`takeScreenshotRegion`](take-screenshot-region.md) or pass a region to this script. Coordinates are framebuffer pixels with an exclusive end; for example, `python examples/python/capture_harness_screenshot.py --output-dir .tests\2026_12_28\0743_test_inventory --image-name inventory-slot --region 100 80 500 300`. `--output-dir` reuses the given directory, while `--image-name` chooses the PNG name within it; use a different name for every capture you want to keep. Use `--output <path>` only when you want to save to one exact path instead. The script reports an error instead of writing a file when the endpoint is unavailable or returns invalid PNG data. Gradle runs the loopback tests through `testPythonExamples`, which is part of `check`; install the runtime from `python/requirements.txt` first. It selects `python` on Windows and `python3` elsewhere by default; set `-PpythonExecutable=<command-or-path>` if Python 3 uses a different command. To run the tests directly, use `python scripts/run_python_tests.py` on Windows or `python3 scripts/run_python_tests.py` on macOS or Linux.

## Source and tests

- Client framebuffer capture: [`ClientScreenshotCheck`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientScreenshotCheck.java)
- PNG encoding: [`ScreenshotPngEncoder`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ScreenshotPngEncoder.java)
- Local downloader: [`capture_harness_screenshot.py`](../../../examples/python/capture_harness_screenshot.py)
- Handler and environment checks: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`EndpointRegistry`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EndpointRegistry.java)
- Tests: [`test_capture_harness_screenshot.py`](../../../examples/python/tests/test_capture_harness_screenshot.py), [`HarnessScreenshotTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessScreenshotTest.java), [`ScreenshotPngEncoderTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/ScreenshotPngEncoderTest.java), [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)