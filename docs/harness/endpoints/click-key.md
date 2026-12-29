# clickKey

Presses and then releases a keyboard key inside the game in one call, without sending any operating system input. Back to the [harness overview](../README.md).

## Signature

```thrift
void clickKey(
    1: i32 key,
    2: i32 modifiers
) throws (1: EndpointUnavailable unavailable, 2: InvalidKeyboardInput invalidInput)
```

`key` is a GLFW key code from `0` to `348` and `modifiers` is a GLFW modifier bit mask from `0` to `63`; both are described in [sendKeyEvent](send-key-event.md#signature).

The whole click runs as one task on the Minecraft client thread. The release is attempted even if the press fails, so a key is not left held. If both fail, the press failure is the one reported and the release failure is attached to it as a suppressed exception. The press and the release carry the same `modifiers`. Use [sendKeyEvent](send-key-event.md) when you need to hold a key.

The click is a press and release with no pause between them. Minecraft handles a key press when it arrives, so this suits key bindings that react to a press, such as opening a screen, and screen keys such as Escape and Backspace. It does not suit an action that needs the key to be seen as held across game ticks.

## Errors

- `EndpointUnavailable`: not a physical client; see Environments.
- `InvalidKeyboardInput`: `key` is outside `0` to `348`, or `modifiers` has a bit outside `0` to `63`. Nothing was sent, not even a release.

## Environments

This endpoint is available only in a physical `CLIENT` environment, including a client hosting an integrated server. A dedicated server call is refused with `EndpointUnavailable`; see [getEndpoints](get-endpoints.md).

## Example

```java
client.clickKey(256, 0); // Escape
```

```python
harness.clickKey(256, 0)  # Escape
```

## Limits

- The same limits as [sendKeyEvent](send-key-event.md#limits) apply, including that Control and Shift shortcuts do not work through `modifiers`.
- Checked live: Escape sent with `clickKey` returned the game from the world selection screen to the title screen.

## Source and tests

- Click handling: [`ClientKeyboardCheck`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientKeyboardCheck.java)
- Handler and environment checks: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`EndpointRegistry`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EndpointRegistry.java)
- Tests: [`HarnessKeyboardTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessKeyboardTest.java), [`ClientKeyboardCheckTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/ClientKeyboardCheckTest.java), [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)
