# typeText

Types text into whatever the game currently accepts typed characters in, without sending any operating system input. Back to the [harness overview](../README.md).

## Signature

```thrift
OperationResult typeText(
    1: string text,
    2: i32 waitMillis
) throws (1: HarnessFailure failure)
```

`text` is sent one Unicode code point at a time to Minecraft's own character handler, the same one GLFW calls for real typing. A character outside the Basic Multilingual Plane, such as an emoji, is sent as one code point. The whole call runs as one task on the Minecraft client thread. `waitMillis` is described in [operation results](wait-for-operation.md#operation-results), and the payload is [`input`](wait-for-operation.md#operation-results).

Typing is separate from key presses. It does not press any key, so it does not trigger key bindings, and a key press sent with [sendKeyEvent](send-key-event.md) does not type a character. Use `typeText` for characters and [clickKey](click-key.md) for keys such as Enter (`257`), Backspace (`259`) and Escape (`256`).

## What receives the text

Only something that accepts typed characters receives them, for example a text field that has focus on the open screen, or the chat box. With no screen open the operation fails with `error.input.no_target`. A screen with no focused text field still drops the text without an error. A text field only has focus once it has been focused, for example by a click: after the world selection screen opened, typed text did not appear in its search field until the field was clicked with [clickMouseButton](click-mouse-button.md). Find the field's position with [getScreen](get-screen.md).

The game decides which characters it accepts; for example it drops control characters. Text is sent as given, with no key modifiers.

## Errors

Besides the [common keys](wait-for-operation.md#errors), the call throws `HarnessFailure` with `error.request.invalid` when `text` is empty or contains an unpaired surrogate. The text is checked as a whole before anything is typed, so a rejected call types nothing.

A `FAILED` result has `error.input.no_target` (no screen is open) or `error.window.unavailable`.

## Environments

This endpoint is available only in a physical `CLIENT` environment, including a client hosting an integrated server. A dedicated server call is refused with `error.endpoint.unsupported_environment`; see [getEndpoints](get-endpoints.md).

## Example

`requireSuccess` in the Java example is the helper in [Recommended usage](../usage.md#java).

```java
requireSuccess("setMousePosition", client.setMousePosition(213, 32, 2000));
requireSuccess("clickMouseButton", client.clickMouseButton(0, null, 2000)); // focus the field first
requireSuccess("typeText", client.typeText("my world", 2000));
```

```python
from harness_client import ACTION_WAIT_MILLIS, require_success

require_success(harness.setMousePosition(213, 32, ACTION_WAIT_MILLIS), "setMousePosition")
# focus the field first
require_success(harness.clickMouseButton(0, None, ACTION_WAIT_MILLIS), "clickMouseButton")
require_success(harness.typeText("my world", ACTION_WAIT_MILLIS), "typeText")
```

## Limits

- A successful operation does not mean the game used the text. Read the result from the game, for example with [takeScreenshot](take-screenshot.md).
- Checked live: on the world selection screen, text typed before the search field was clicked did not appear. After the field was clicked, `abc`, Backspace through [clickKey](click-key.md) and `d` left `abd` in the field.
- Not run live: typing into the chat box, and characters outside the Basic Multilingual Plane (the game received the call without error).

## Source and tests

- Typing and validation: [`ClientKeyboardCheck`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientKeyboardCheck.java)
- Handler and environment checks: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`EndpointRegistry`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EndpointRegistry.java)
- Tests: [`HarnessKeyboardTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessKeyboardTest.java), [`ClientKeyboardCheckTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/ClientKeyboardCheckTest.java), [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)
