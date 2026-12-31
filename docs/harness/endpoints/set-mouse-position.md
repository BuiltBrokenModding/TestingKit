# setMousePosition

Moves the game's cursor to a position in Minecraft GUI-scaled screen coordinates, without moving the operating system cursor. Back to the [harness overview](../README.md).

## Signature

```thrift
OperationResult setMousePosition(1: double x, 2: double y, 3: i32 waitMillis) throws (1: HarnessFailure failure)
```

The `x` and `y` arguments are the horizontal and vertical cursor positions, measured from the top-left corner of the scaled game window. Coordinates use the same space as `ScreenBounds`; they are not physical framebuffer pixels. Fractional coordinates are supported.

The position must be finite and within the current scaled window bounds (`0` through the scaled width/height). The request runs on the Minecraft client thread and succeeds after Minecraft's own mouse handler has processed the move. `waitMillis` is described in [operation results](wait-for-operation.md#operation-results). The payload is `mousePosition`, the cursor position after the move.

## Errors

Besides the [common keys](wait-for-operation.md#errors), the call throws `HarnessFailure` with `error.request.invalid` for a coordinate that is not finite. A `FAILED` result has `error.request.invalid` for a position outside the scaled window, or `error.window.unavailable`.

The move is delivered to the same handler GLFW calls for real input, so screens see hover, drag and click positions as usual, but the Windows cursor stays where the user left it. A test does not need the game window to be focused or the machine to be idle, and it does not disturb other work. Unless [OS input blocking](../README.md#blocking-operating-system-input) is on, a real mouse moved over a focused game window still reaches the game and overrides the injected position; `start_client` turns blocking on. While Minecraft has grabbed the mouse, a move can affect player look instead of screen interaction.

The game does not draw a cursor on its screens, so the injected cursor is not visible in a screenshot. The [recording overlay](../recording.md) draws it from the logged calls. Use [clickMouseButton](click-mouse-button.md) or [sendMouseButtonEvent](send-mouse-button-event.md) to click at the position; either can check that the cursor is still there before pressing.

## Environments

This endpoint is available only in a physical `CLIENT` environment, including a client hosting an integrated server. A dedicated server call is refused with `error.endpoint.unsupported_environment`; see [getEndpoints](get-endpoints.md).

## Example

`requireSuccess` in the Java example is the helper in [Recommended usage](../usage.md#java).

```java
OperationResult moved = client.setMousePosition(120.5, 64.0, 2000);
MousePosition position = requireSuccess("setMousePosition", moved).getMousePosition();
```

```python
from harness_client import ACTION_WAIT_MILLIS, require_success

result = harness.setMousePosition(120.5, 64.0, ACTION_WAIT_MILLIS)
position = require_success(result, "setMousePosition").mousePosition
```

## Source and tests

- Client cursor access and scaling: [`ClientMouseCheck`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientMouseCheck.java)
- Handler and environment checks: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`EndpointRegistry`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EndpointRegistry.java)
- Tests: [`HarnessMouseTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessMouseTest.java), [`ClientMouseCheckTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/ClientMouseCheckTest.java), [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)