# clickMouseButton

Presses and then releases a mouse button inside the game in one call, without sending any operating system input, and reports where the cursor was and what was under it. Back to the [harness overview](../README.md).

## Signature

```thrift
MouseButtonResult clickMouseButton(
    1: i32 button,
    2: MousePosition expectedPosition
) throws (1: EndpointUnavailable unavailable, 2: MousePositionMismatch positionMismatch, 3: InvalidMouseButton invalidButton)
```

`button` is a GLFW button number from `0` to `7` (`0` left, `1` right, `2` middle). `expectedPosition` is optional: leave it unset to skip the position check. The click acts at the game's current cursor position, so call [setMousePosition](set-mouse-position.md) first.

The whole click runs as one task on the Minecraft client thread: the position check, the target snapshot, the press and the release. The release is attempted even if the press fails. If both fail, the press failure is the one reported and the release failure is attached to it as a suppressed exception. Use [sendMouseButtonEvent](send-mouse-button-event.md) when you need to hold a button, for example to drag.

## Result

The result describes the press: `position` is the GUI-scaled cursor position sampled immediately before it, `target` is the widget, block or entity the client could identify (unset when unknown), and `cursorGrabbed` is `true` when gameplay has captured the cursor. See [the result fields](send-mouse-button-event.md#result) for the target types and for why a target does not prove the game acted on the click.

## Guarding with an expected position

When `expectedPosition` is set, the cursor must be within one GUI-scaled pixel of it on each axis, or nothing is pressed or released and the call throws `MousePositionMismatch` with `expected`, `actual` and `cursorGrabbed`. While gameplay has grabbed the cursor, no expected position can be honoured, so it is rejected with `cursorGrabbed` set to `true`; leave it unset for gameplay clicks. See [Guarding a press](send-mouse-button-event.md#guarding-a-press-with-an-expected-position).

## Errors

- `EndpointUnavailable`: not a physical client; see Environments.
- `MousePositionMismatch`: the guarded click was refused before any input was sent.
- `InvalidMouseButton`: `button` is outside `0` to `7`, or `expectedPosition` has a non-finite coordinate.

## Environments

This endpoint is available only in a physical `CLIENT` environment, including a client hosting an integrated server. A dedicated server call is refused with `EndpointUnavailable`; see [getEndpoints](get-endpoints.md).

## Example

```java
client.setMousePosition(120.5, 64.0);
MouseButtonResult result = client.clickMouseButton(0, new MousePosition().setX(120.5).setY(64.0));
if (result.isSetTarget())
{
	System.out.println("clicked " + result.getTarget().getIdentifier());
}
```

```python
from testkit_harness.ttypes import MousePosition

harness.setMousePosition(120.5, 64.0)
result = harness.clickMouseButton(0, MousePosition(x=120.5, y=64.0))
if result.target is not None:
    print("clicked", result.target.identifier)
```

## Limits

- This endpoint covers mouse buttons; use [scrollMouseWheel](scroll-mouse-wheel.md) for wheel movement. For the keyboard see [sendKeyEvent](send-key-event.md), [clickKey](click-key.md) and [typeText](type-text.md).
- The target is a dispatch-time observation, not proof that the game consumed the click.
- Checked live on the main menu only; see the [limits of sendMouseButtonEvent](send-mouse-button-event.md#limits).

## Source and tests

- Click handling: [`ClientMouseCheck`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientMouseCheck.java)
- Handler and environment checks: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`EndpointRegistry`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EndpointRegistry.java)
- Tests: [`HarnessMouseTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessMouseTest.java), [`ClientMouseButtonTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/ClientMouseButtonTest.java), [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)
