# sendKeyEvent

Presses or releases a keyboard key inside the game, without sending any operating system input. Back to the [harness overview](../README.md).

## Signature

```thrift
OperationResult sendKeyEvent(
    1: i32 key,
    2: KeyAction action,
    3: i32 modifiers,
    4: i32 waitMillis
) throws (1: HarnessFailure failure)
```

- `key` is a GLFW key code from `0` to `348`, for example `69` for E, `256` for Escape, `259` for Backspace and `340` for left Shift. The codes are the `GLFW_KEY_*` constants of the [GLFW key tokens](https://www.glfw.org/docs/3.3/group__keys.html).
- `action` is `PRESS` or `RELEASE`.
- `modifiers` is a bit mask of `1` Shift, `2` Control, `4` Alt, `8` Super, `16` Caps Lock and `32` Num Lock. Use `0` for none.

`waitMillis` is described in [operation results](wait-for-operation.md#operation-results), and the payload is [`input`](wait-for-operation.md#operation-results). The request runs on the Minecraft client thread and succeeds after Minecraft's own keyboard handler has processed the event. The event goes to the same handler GLFW calls for real keys, so key bindings and the open screen react as they would to a real key. No `keybd_event` or other Windows input is sent, so the real keyboard stays free for other work, and the call also works while [OS input blocking](../README.md#blocking-operating-system-input) is on.

To press and release in one call, use [clickKey](click-key.md). To enter text, use [typeText](type-text.md); a key press does not type a character by itself.

## Nothing is held for you

Every call is independent. The harness does not remember which keys are down, so a `PRESS` that is never followed by a `RELEASE` leaves the game believing the key is held, as it would for a real stuck key. Send the matching `RELEASE`, for example in a `finally` block.

The `modifiers` value is handed to the game's handler as given. It is not tracked between calls.

## Errors

Besides the [common keys](wait-for-operation.md#errors), the call throws `HarnessFailure` with `error.input.invalid_key` when `key` is outside `0` to `348` (`details.key`) or `modifiers` has a bit outside `0` to `63` (`details.modifiers`). A `FAILED` result has `error.input.invalid_key` for a missing `action`, or `error.window.unavailable`. In both invalid cases nothing was sent.

## Environments

This endpoint is available only in a physical `CLIENT` environment, including a client hosting an integrated server. A dedicated server call is refused with `error.endpoint.unsupported_environment`; see [getEndpoints](get-endpoints.md).

## Example

Hold left Shift (`340`) while doing something else, and release it even when that fails. `requireSuccess` in the Java example is the helper in [Recommended usage](../usage.md#java).

```java
try
{
	requireSuccess("sendKeyEvent", client.sendKeyEvent(340, KeyAction.PRESS, 0, 2000));
	// ... act while the key is held ...
} finally
{
	requireSuccess("sendKeyEvent", client.sendKeyEvent(340, KeyAction.RELEASE, 0, 2000));
}
```

```python
from harness_client import ACTION_WAIT_MILLIS, require_success
from testkit_harness.ttypes import KeyAction

try:
    require_success(harness.sendKeyEvent(340, KeyAction.PRESS, 0, ACTION_WAIT_MILLIS), "sendKeyEvent")
    # ... act while the key is held ...
finally:
    require_success(harness.sendKeyEvent(340, KeyAction.RELEASE, 0, ACTION_WAIT_MILLIS), "sendKeyEvent")
```

## Limits

- Only the keyboard is covered. There is no controller endpoint: Minecraft 1.14.4 has no gamepad support to inject input into. Extra mouse buttons (up to GLFW button `7`) are covered by [sendMouseButtonEvent](send-mouse-button-event.md).
- Minecraft 1.14.4 reads Control, Shift and similar keys for shortcuts, such as Ctrl+A in a text field, by polling the real keyboard state rather than from the event. A `modifiers` value, or a harness press of the Control key, therefore does not make those shortcuts work. Checked live: Ctrl+A with `modifiers` `2` did not select the text in a text field.
- Whether the game acts on a key depends on what has focus. Keys that need the game to see them as held between ticks are not covered.
- Checked live in a running client (observations, not a promise that the game acts on every key):
  - Main menu: after a click opened the world selection screen, Escape sent as one `clickKey` and as a separate `PRESS` and `RELEASE` each returned the game to the title screen.
  - World selection screen: with the search field focused by a click, Backspace removed the last typed character.
  - Not run live: key bindings during gameplay, and the inventory key.

## Source and tests

- Key handling and validation: [`ClientKeyboardCheck`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientKeyboardCheck.java)
- Handler and environment checks: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`EndpointRegistry`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EndpointRegistry.java)
- Tests: [`HarnessKeyboardTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessKeyboardTest.java), [`ClientKeyboardCheckTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/ClientKeyboardCheckTest.java), [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)
