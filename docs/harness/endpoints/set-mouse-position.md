# setMousePosition

Moves the client cursor to a position in Minecraft GUI-scaled screen coordinates. Back to the [harness overview](../README.md).

## Signature

```thrift
void setMousePosition(1: double x, 2: double y) throws (1: EndpointUnavailable unavailable)
```

The `x` and `y` arguments are the horizontal and vertical cursor positions, measured from the top-left corner of the scaled game window. Coordinates use the same space as `ScreenBounds`; they are not physical framebuffer pixels. Fractional coordinates are supported.

The position must be finite and within the current scaled window bounds (`0` through the scaled width/height). Invalid coordinates are rejected as a Thrift application error. The request runs on the Minecraft client thread and returns after GLFW has received the cursor move. The game window must be focused for the cursor to be usable; while Minecraft has grabbed the mouse, moving it can affect player look instead of screen interaction.

## Environments

This endpoint is available only in a physical `CLIENT` environment, including a client hosting an integrated server. A dedicated server call is refused with `EndpointUnavailable`; see [getEndpoints](get-endpoints.md).

## Example

```java
client.setMousePosition(120.5, 64.0);
```

## Source and tests

- Client cursor access and scaling: [`ClientMouseCheck`](../../../src/main/java/com/builtbroken/mc/testing/harness/ClientMouseCheck.java)
- Handler and environment checks: [`HarnessServiceHandler`](../../../src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`EndpointRegistry`](../../../src/main/java/com/builtbroken/mc/testing/harness/EndpointRegistry.java)
- Tests: [`HarnessMouseTest`](../../../src/test/java/com/builtbroken/mc/testing/harness/HarnessMouseTest.java), [`ClientMouseCheckTest`](../../../src/test/java/com/builtbroken/mc/testing/harness/ClientMouseCheckTest.java), [`HarnessEndpointsTest`](../../../src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)