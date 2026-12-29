# typeText

Types text into whatever the game currently accepts typed characters in, without sending any operating system input. Back to the [harness overview](../README.md).

## Signature

```thrift
void typeText(
    1: string text
) throws (1: EndpointUnavailable unavailable, 2: InvalidKeyboardInput invalidInput)
```

`text` is sent one Unicode code point at a time to Minecraft's own character handler, the same one GLFW calls for real typing. A character outside the Basic Multilingual Plane, such as an emoji, is sent as one code point. The whole call runs as one task on the Minecraft client thread.

Typing is separate from key presses. It does not press any key, so it does not trigger key bindings, and a key press sent with [sendKeyEvent](send-key-event.md) does not type a character. Use `typeText` for characters and [clickKey](click-key.md) for keys such as Enter (`257`), Backspace (`259`) and Escape (`256`).

## What receives the text

Only something that accepts typed characters receives them, for example a text field that has focus on the open screen, or the chat box. Text sent when nothing accepts characters is dropped by the game without an error. A text field only has focus once it has been focused, for example by a click: after the world selection screen opened, typed text did not appear in its search field until the field was clicked with [clickMouseButton](click-mouse-button.md). Find the field's position with [getScreen](get-screen.md).

The game decides which characters it accepts; for example it drops control characters. Text is sent as given, with no key modifiers.

## Errors

- `EndpointUnavailable`: not a physical client; see Environments.
- `InvalidKeyboardInput`: `text` is empty, or contains an unpaired surrogate. The text is checked as a whole before anything is typed, so a rejected call types nothing.

## Environments

This endpoint is available only in a physical `CLIENT` environment, including a client hosting an integrated server. A dedicated server call is refused with `EndpointUnavailable`; see [getEndpoints](get-endpoints.md).

## Example

```java
client.setMousePosition(213, 32);
client.clickMouseButton(0, null); // focus the field first
client.typeText("my world");
```

```python
harness.setMousePosition(213, 32)
harness.clickMouseButton(0, None)  # focus the field first
harness.typeText("my world")
```

## Limits

- The call does not report whether the game used the text. Read the result from the game, for example with [takeScreenshot](take-screenshot.md).
- Checked live: on the world selection screen, text typed before the search field was clicked did not appear. After the field was clicked, `abc`, Backspace through [clickKey](click-key.md) and `d` left `abd` in the field.
- Not run live: typing into the chat box, and characters outside the Basic Multilingual Plane (the game received the call without error).

## Source and tests

- Typing and validation: [`ClientKeyboardCheck`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientKeyboardCheck.java)
- Handler and environment checks: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`EndpointRegistry`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EndpointRegistry.java)
- Tests: [`HarnessKeyboardTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessKeyboardTest.java), [`ClientKeyboardCheckTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/ClientKeyboardCheckTest.java), [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)
