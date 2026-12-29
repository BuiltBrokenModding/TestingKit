# setMousePosition

Moves the game's cursor to a position in Minecraft GUI-scaled screen coordinates, without moving the operating system cursor. Back to the [harness overview](../README.md).

## Signature

```thrift
void setMousePosition(1: double x, 2: double y) throws (1: EndpointUnavailable unavailable)
```

The `x` and `y` arguments are the horizontal and vertical cursor positions, measured from the top-left corner of the scaled game window. Coordinates use the same space as `ScreenBounds`; they are not physical framebuffer pixels. Fractional coordinates are supported.

The position must be finite and within the current scaled window bounds (`0` through the scaled width/height). Invalid coordinates are rejected as a Thrift application error. The request runs on the Minecraft client thread and returns after Minecraft's own mouse handler has processed the move.

The move is delivered to the same handler GLFW calls for real input, so screens see hover, drag and click positions as usual, but the Windows cursor stays where the user left it. A test does not need the game window to be focused or the machine to be idle, and it does not disturb other work. Unless [OS input blocking](../README.md#blocking-operating-system-input) is on, a real mouse moved over a focused game window still reaches the game and overrides the injected position; `start_client` turns blocking on. While Minecraft has grabbed the mouse, a move can affect player look instead of screen interaction.

The game does not draw a cursor on its screens, so the injected cursor is not visible in a screenshot. The [recording overlay](../recording.md) draws it from the logged calls. Use [clickMouseButton](click-mouse-button.md) or [sendMouseButtonEvent](send-mouse-button-event.md) to click at the position; either can check that the cursor is still there before pressing.

## Environments

This endpoint is available only in a physical `CLIENT` environment, including a client hosting an integrated server. A dedicated server call is refused with `EndpointUnavailable`; see [getEndpoints](get-endpoints.md).

## Example

```java
client.setMousePosition(120.5, 64.0);
```

## Source and tests

- Client cursor access and scaling: [`ClientMouseCheck`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientMouseCheck.java)
- Handler and environment checks: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`EndpointRegistry`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EndpointRegistry.java)
- Tests: [`HarnessMouseTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessMouseTest.java), [`ClientMouseCheckTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/ClientMouseCheckTest.java), [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)