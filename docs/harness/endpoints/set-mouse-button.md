# setMouseButton

Presses or releases a mouse button inside the game, without sending any operating system input. Back to the [harness overview](../README.md).

## Signature

```thrift
void setMouseButton(1: i32 button, 2: bool pressed) throws (1: EndpointUnavailable unavailable)
```

`button` is a GLFW button number: `0` is left, `1` is right, `2` is middle, and the range runs up to `7`. `pressed` is `true` to press and `false` to release. A click is a press followed by a release. The button acts at the game's current cursor position, so call [setMousePosition](set-mouse-position.md) first.

A button outside `0` to `7` is rejected as a Thrift application error.

The request runs on the Minecraft client thread and returns after Minecraft's own mouse handler has processed the event. The event goes to the same handler GLFW calls for real clicks, so screens receive the usual click, drag and release handling. No `mouse_event` or other Windows input is sent, so the real mouse and keyboard stay free for other work, and several clients can be driven on one machine.

## Environments

This endpoint is available only in a physical `CLIENT` environment, including a client hosting an integrated server. A dedicated server call is refused with `EndpointUnavailable`; see [getEndpoints](get-endpoints.md).

## Example

```java
client.setMousePosition(120.5, 64.0);
client.setMouseButton(0, true);
client.setMouseButton(0, false);
```

```python
harness.setMousePosition(120.5, 64.0)
harness.setMouseButton(0, True)
harness.setMouseButton(0, False)
```

## Limits

- Only the mouse is covered. There is no keyboard endpoint yet, so key presses still need another route.
- Unless [OS input blocking](../README.md#blocking-operating-system-input) is on, a person moving the real mouse over a focused game window still moves the game cursor. `start_client` turns blocking on.
- Checked live on the main menu: a harness click on the first menu button opened the world selection screen while the Windows cursor stayed put. In-world play with the mouse grabbed has not been checked.

## Source and tests

- Mouse handler access: [`ClientMouseCheck`](../../../src/main/java/com/builtbroken/mc/testing/harness/ClientMouseCheck.java)
- Handler and environment checks: [`HarnessServiceHandler`](../../../src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`EndpointRegistry`](../../../src/main/java/com/builtbroken/mc/testing/harness/EndpointRegistry.java)
- Tests: [`HarnessMouseTest`](../../../src/test/java/com/builtbroken/mc/testing/harness/HarnessMouseTest.java), [`ClientMouseCheckTest`](../../../src/test/java/com/builtbroken/mc/testing/harness/ClientMouseCheckTest.java), [`HarnessEndpointsTest`](../../../src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)
