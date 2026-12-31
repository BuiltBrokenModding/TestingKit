# getMousePosition

Reports the current client cursor position in Minecraft GUI-scaled screen coordinates. Back to the [harness overview](../README.md).

## Signature

```thrift
MousePosition getMousePosition() throws (1: HarnessFailure failure)
```

Takes no arguments and is available only in a physical `CLIENT` environment. A client hosting an integrated server is also a `CLIENT`. It is refused on a dedicated server with `error.endpoint.unsupported_environment`; see [getEndpoints](get-endpoints.md). Without a window it fails with `error.window.unavailable`; see [Harness errors](../errors.md).

## MousePosition fields

Source: [`harness.thrift`](../../../protocol/harness.thrift).

| Field | Type | Meaning |
| --- | --- | --- |
| `x` | `double` | Horizontal cursor position from the left edge |
| `y` | `double` | Vertical cursor position from the top edge |

Coordinates use the same GUI-scaled space as `ScreenBounds`, not physical framebuffer pixels. The values may be fractional. When the OS cursor is outside the game window, the returned window-relative coordinates may also fall outside its bounds.

The client reads the cursor position Minecraft's own mouse handler holds (the last one GLFW reported or [setMousePosition](set-mouse-position.md) injected) on the client thread and scales it to the current GUI dimensions. Calls wait for that client-thread read to finish. Because it is the game's position, it matches `setMousePosition` even though the operating system cursor never moved.

## Example

```java
MousePosition position = client.getMousePosition();
System.out.println("Mouse: " + position.getX() + ", " + position.getY());
```

## Source and tests

- Client cursor access and scaling: [`ClientMouseCheck`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientMouseCheck.java)
- Handler and environment checks: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`EndpointRegistry`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EndpointRegistry.java)
- Tests: [`HarnessMouseTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessMouseTest.java), [`ClientMouseCheckTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/ClientMouseCheckTest.java), [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)