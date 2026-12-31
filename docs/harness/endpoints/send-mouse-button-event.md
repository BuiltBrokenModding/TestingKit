# sendMouseButtonEvent

Presses or releases a mouse button inside the game, without sending any operating system input, and reports where the cursor was and what was under it. Back to the [harness overview](../README.md).

## Signature

```thrift
OperationResult sendMouseButtonEvent(
    1: i32 button,
    2: MouseButtonAction action,
    3: MousePosition expectedPosition,
    4: i32 waitMillis
) throws (1: HarnessFailure failure)
```

- `button` is a GLFW button number: `0` is left, `1` is right, `2` is middle, and the range runs up to `7`.
- `action` is `PRESS` or `RELEASE`.
- `expectedPosition` is optional. Leave it unset to skip the position check.
- `waitMillis` is described in [operation results](wait-for-operation.md#operation-results).

The button acts at the game's current cursor position, so call [setMousePosition](set-mouse-position.md) first. To press and release in one call, use [clickMouseButton](click-mouse-button.md).

The request runs on the Minecraft client thread and succeeds after Minecraft's own mouse handler has processed the event. The event goes to the same handler GLFW calls for real clicks, so screens receive the usual click, drag and release handling. No `mouse_event` or other Windows input is sent, so the real mouse and keyboard stay free for other work, and the call also works while [OS input blocking](../README.md#blocking-operating-system-input) is on.

## Result

The payload is `mouseButton`. Its `MouseButtonResult` describes the moment before the transition:

| Field | Meaning |
| --- | --- |
| `position` | Cursor position sampled immediately before the transition, in GUI-scaled coordinates (the same space as `ScreenBounds` and [getMousePosition](get-mouse-position.md)). |
| `target` | Optional. What the client could identify under the cursor for a `PRESS`; unset when it cannot tell, and always unset for a `RELEASE`. |
| `cursorGrabbed` | `true` when gameplay has captured the cursor (no screen open). The position is then informational only. |

A `MouseButtonTarget` has a `type` and an `identifier`:

| `type` | `identifier` | Other fields |
| --- | --- | --- |
| `SCREEN_ELEMENT` | Class name of the visible widget under the cursor. When widgets overlap, the one drawn last is reported. A widget's right and bottom edges are outside it. | None |
| `BLOCK` | Block registry name, for example `minecraft:stone` | `blockX`, `blockY`, `blockZ` |
| `ENTITY` | Entity type registry name, for example `minecraft:cow` | None |

With a screen open, only screen widgets are matched. With no screen open, the target is the block or entity Minecraft's own hit test (`Minecraft.objectMouseOver`) reports. The target is an observation made at dispatch time. It does not mean the game accepted the click or did anything with it; check the result in the game, for example with [getScreen](get-screen.md).

## Guarding a press with an expected position

When `expectedPosition` is set on a `PRESS`, the check, the target snapshot and the press all happen in the same client-thread task, so the cursor cannot move between the check and the press.

- The cursor must be within one GUI-scaled pixel of `expectedPosition` on each axis (a difference of exactly `1.0` passes).
- If it is not, nothing is pressed and the operation fails with `error.input.position_mismatch`. `details` has `expectedX`, `expectedY`, `actualX`, `actualY` and `cursorGrabbed`.
- If the cursor is grabbed by gameplay, there is no meaningful GUI position, so any expected position is rejected with the same key and `details.cursorGrabbed` `true`. Leave `expectedPosition` unset for gameplay presses.
- A `RELEASE` is never blocked by `expectedPosition`, so a held button can always be cleared even if the cursor has drifted.

## Errors

Besides the [common keys](wait-for-operation.md#errors), the call throws `HarnessFailure` with `error.input.invalid_button` when `button` is outside `0` to `7` (`details.button`).

A `FAILED` result has one of:

- `error.input.position_mismatch`: a guarded press was refused
- `error.request.invalid`: `action` is missing, or `expectedPosition` has a non-finite coordinate
- `error.window.unavailable`

## Environments

This endpoint is available only in a physical `CLIENT` environment, including a client hosting an integrated server. A dedicated server call is refused with `error.endpoint.unsupported_environment`; see [getEndpoints](get-endpoints.md).

## Example

`requireSuccess` in the Java example is the helper in [Recommended usage](../usage.md#java).

```java
requireSuccess("setMousePosition", client.setMousePosition(120.5, 64.0, 2000));
MousePosition expected = new MousePosition().setX(120.5).setY(64.0);
try
{
	OperationResult pressed = client.sendMouseButtonEvent(0, MouseButtonAction.PRESS, expected, 2000);
	requireSuccess("sendMouseButtonEvent", pressed);
} catch (HarnessFailure failure)
{
	if (!harnessConstants.ERROR_INPUT_POSITION_MISMATCH.equals(failure.getError().getKey()))
	{
		throw failure;
	}
	System.out.println("cursor was at " + failure.getError().getDetails());
} finally
{
	// Not checked, so that it cannot hide a failure of the press
	client.sendMouseButtonEvent(0, MouseButtonAction.RELEASE, null, 2000);
}
```

```python
from harness_client import ACTION_WAIT_MILLIS, HarnessFailure, error_keys, require_success
from testkit_harness.ttypes import MouseButtonAction, MousePosition

require_success(harness.setMousePosition(120.5, 64.0, ACTION_WAIT_MILLIS), "setMousePosition")
try:
    result = harness.sendMouseButtonEvent(0, MouseButtonAction.PRESS, MousePosition(x=120.5, y=64.0),
                                          ACTION_WAIT_MILLIS)
    pressed = require_success(result, "sendMouseButtonEvent").mouseButton
    print(pressed.position, pressed.target)
except HarnessFailure as failure:
    if failure.error.key != error_keys.ERROR_INPUT_POSITION_MISMATCH:
        raise
    print("cursor was at", failure.error.details["actualX"], failure.error.details["actualY"])
finally:
    # Not checked, so that it cannot hide a failure of the press
    harness.sendMouseButtonEvent(0, MouseButtonAction.RELEASE, None, ACTION_WAIT_MILLIS)
```

## Limits

- This endpoint covers mouse buttons; use [scrollMouseWheel](scroll-mouse-wheel.md) for wheel movement. For the keyboard see [sendKeyEvent](send-key-event.md), [clickKey](click-key.md) and [typeText](type-text.md).
- Unless [OS input blocking](../README.md#blocking-operating-system-input) is on, a person moving the real mouse over a focused game window still moves the game cursor between your calls. The expected position is how a test notices that.
- With OS input blocking on, the game window is disabled and never has focus. The game then pauses on entering a world (`pauseOnLostFocus` in `options.txt`), and even with that option off it does not capture the cursor, so gameplay reports `cursorGrabbed` as `false`. A grabbed cursor, and the expected-position rejection that goes with it, happen with blocking off and the window focused, or with blocking on after [setWindowFocus](set-window-focus.md) fakes focus (checked live: the cursor was captured and a guarded click was refused with `cursorGrabbed` `true`).
- Checked live in a running client (observations, not a promise that the game acts on every click):
  - Main menu, with blocking on: a real OS click on the first button was ignored, and the real cursor stayed parked while harness clicks ran. Buttons `1` to `7` reported the `Button` target and changed nothing, a click on empty space reported no target, button `9` was rejected, and button `0` opened the world selection screen.
  - Pause menu: buttons `1` and `2` reported the `Button` target and left the screen unchanged. A wrong expected position was refused with `cursorGrabbed` `false`.
  - Gameplay, with blocking off and the window focused: a guarded click was refused with `cursorGrabbed` `true`. After the view was turned down by moving the cursor, buttons `0`, `1` and `2` reported `minecraft:grass_block` with its position, and the left click broke it ("Block broken" subtitle).
  - Not run live: entity targets and screens other than the menus above.

## Source and tests

- Position check, click handling and target lookup: [`ClientMouseCheck`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientMouseCheck.java)
- Handler and environment checks: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`EndpointRegistry`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EndpointRegistry.java)
- Tests: [`HarnessMouseTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessMouseTest.java), [`ClientMouseButtonTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/ClientMouseButtonTest.java), [`ClientMouseCheckTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/ClientMouseCheckTest.java), [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)
