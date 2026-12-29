# sendKeyEvent

Presses or releases a keyboard key inside the game, without sending any operating system input. Back to the [harness overview](../README.md).

## Signature

```thrift
void sendKeyEvent(
    1: i32 key,
    2: KeyAction action,
    3: i32 modifiers
) throws (1: EndpointUnavailable unavailable, 2: InvalidKeyboardInput invalidInput)
```

- `key` is a GLFW key code from `0` to `348`, for example `69` for E, `256` for Escape, `259` for Backspace and `340` for left Shift. The codes are the `GLFW_KEY_*` constants of the [GLFW key tokens](https://www.glfw.org/docs/3.3/group__keys.html).
- `action` is `PRESS` or `RELEASE`.
- `modifiers` is a bit mask of `1` Shift, `2` Control, `4` Alt, `8` Super, `16` Caps Lock and `32` Num Lock. Use `0` for none.

The request runs on the Minecraft client thread and returns after Minecraft's own keyboard handler has processed the event. The event goes to the same handler GLFW calls for real keys, so key bindings and the open screen react as they would to a real key. No `keybd_event` or other Windows input is sent, so the real keyboard stays free for other work, and the call also works while [OS input blocking](../README.md#blocking-operating-system-input) is on.

To press and release in one call, use [clickKey](click-key.md). To enter text, use [typeText](type-text.md); a key press does not type a character by itself.

## Nothing is held for you

Every call is independent. The harness does not remember which keys are down, so a `PRESS` that is never followed by a `RELEASE` leaves the game believing the key is held, as it would for a real stuck key. Send the matching `RELEASE`, for example in a `finally` block.

The `modifiers` value is handed to the game's handler as given. It is not tracked between calls.

## Errors

- `EndpointUnavailable`: not a physical client; see Environments.
- `InvalidKeyboardInput`: `key` is outside `0` to `348`, `modifiers` has a bit outside `0` to `63`, or `action` is missing. `reason` says what was wrong. Nothing was sent.

## Environments

This endpoint is available only in a physical `CLIENT` environment, including a client hosting an integrated server. A dedicated server call is refused with `EndpointUnavailable`; see [getEndpoints](get-endpoints.md).

## Example

```java
client.sendKeyEvent(256, KeyAction.PRESS, 0);
client.sendKeyEvent(256, KeyAction.RELEASE, 0);
```

```python
from testkit_harness.ttypes import KeyAction

harness.sendKeyEvent(256, KeyAction.PRESS, 0)
harness.sendKeyEvent(256, KeyAction.RELEASE, 0)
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
