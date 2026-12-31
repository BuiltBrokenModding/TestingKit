# takeScreenshotRegion

Captures a rectangular region of the active Minecraft client framebuffer and returns its PNG-encoded bytes. Back to the [harness overview](../README.md).

## Signature

```thrift
binary takeScreenshotRegion(1: i32 startX, 2: i32 startY, 3: i32 endX, 4: i32 endY)
    throws (1: HarnessFailure failure)
```

The endpoint is available only in a physical `CLIENT` environment; a client hosting an integrated server is also a `CLIENT`. A dedicated server call is refused with `error.endpoint.unsupported_environment`; see [getEndpoints](get-endpoints.md). Without a window or framebuffer the call fails with `error.window.unavailable`; see [Harness errors](../errors.md).

## Coordinates and result

All coordinates are framebuffer pixels, before Minecraft GUI scaling. The origin is the top-left of the captured image. Start coordinates are inclusive and end coordinates are exclusive; for example, `(10, 20, 110, 70)` returns a `100 × 50` PNG. End coordinates may equal the framebuffer width or height. Negative, empty, reversed, or out-of-frame rectangles are rejected with `error.request.invalid`; for an out-of-frame rectangle `details` has `framebufferWidth` and `framebufferHeight`.

The crop is taken from the current rendered game frame, including visible game UI and HUD. It does not capture the desktop, operating-system window borders, or other applications, and it does not save a file in the game directory. Framebuffer access runs on the Minecraft client thread; copied pixels are cropped and encoded as PNG before the response is returned.

## Example

```java
ByteBuffer screenshot = client.takeScreenshotRegion(10, 20, 110, 70);
byte[] png = new byte[screenshot.remaining()];
screenshot.get(png);
Files.write(Paths.get("test-screenshot-region.png"), png);
```

The connection must be authenticated with the launch token like every other harness call. The harness uses plain TCP without encryption; do not expose it on an untrusted network. See [Starting the harness](../README.md#starting-the-harness).

## Save a region with the Python example

With the game and harness running, use this from a PowerShell session with `TESTKIT_HARNESS_TOKEN` set to the same value as the game:

```powershell
python examples\python\capture_harness_screenshot.py --output-dir .tests\2026_12_28\0743_test_inventory --image-name inventory-region --region 10 20 110 70
```

The standard-library Python client validates the returned PNG and writes it only after a successful response. Reuse the same `--output-dir` for related captures and provide a different `--image-name` for each one. See [takeScreenshot](take-screenshot.md#save-a-screenshot-for-local-inspection) for connection options and direct test commands.

## Source and tests

- Client framebuffer capture and cropping: [`ClientScreenshotCheck`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientScreenshotCheck.java), [`ScreenshotPngEncoder`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ScreenshotPngEncoder.java)
- Thrift definition and handler: [`harness.thrift`](../../../protocol/harness.thrift), [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java)
- Tests: [`HarnessScreenshotTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessScreenshotTest.java), [`ScreenshotPngEncoderTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/ScreenshotPngEncoderTest.java), [`test_capture_harness_screenshot.py`](../../../examples/python/tests/test_capture_harness_screenshot.py)