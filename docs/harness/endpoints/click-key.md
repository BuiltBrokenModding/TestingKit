# clickKey

Presses and then releases a keyboard key inside the game in one call, without sending any operating system input. Back to the [harness overview](../README.md).

## Signature

```thrift
OperationResult clickKey(
    1: i32 key,
    2: i32 modifiers,
    3: i32 waitMillis
) throws (1: HarnessFailure failure)
```

`key` is a GLFW key code from `0` to `348` and `modifiers` is a GLFW modifier bit mask from `0` to `63`; both are described in [sendKeyEvent](send-key-event.md#signature). `waitMillis` is described in [operation results](wait-for-operation.md#operation-results), and the payload is [`input`](wait-for-operation.md#operation-results).

The whole click runs as one task on the Minecraft client thread. The release is attempted even if the press fails, so a key is not left held. If both fail, the press failure is the one reported and the release failure is attached to it as a suppressed exception. The press and the release carry the same `modifiers`. Use [sendKeyEvent](send-key-event.md) when you need to hold a key.

The click is a press and release with no pause between them. Minecraft handles a key press when it arrives, so this suits key bindings that react to a press, such as opening a screen, and screen keys such as Escape and Backspace. It does not suit an action that needs the key to be seen as held across game ticks.

## Errors

Besides the [common keys](wait-for-operation.md#errors), the call throws `HarnessFailure` with `error.input.invalid_key` when `key` is outside `0` to `348` or `modifiers` has a bit outside `0` to `63`. Nothing was sent, not even a release. A `FAILED` result can have `error.window.unavailable`.

## Environments

This endpoint is available only in a physical `CLIENT` environment, including a client hosting an integrated server. A dedicated server call is refused with `error.endpoint.unsupported_environment`; see [getEndpoints](get-endpoints.md).

## Example

`requireSuccess` in the Java example is the helper in [Recommended usage](../usage.md#java).

```java
requireSuccess("clickKey", client.clickKey(256, 0, 2000)); // Escape
```

```python
from harness_client import ACTION_WAIT_MILLIS, require_success

require_success(harness.clickKey(256, 0, ACTION_WAIT_MILLIS), "clickKey")  # Escape
```

## Limits

- The same limits as [sendKeyEvent](send-key-event.md#limits) apply, including that Control and Shift shortcuts do not work through `modifiers`.
- Checked live: Escape sent with `clickKey` returned the game from the world selection screen to the title screen.

## Source and tests

- Click handling: [`ClientKeyboardCheck`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientKeyboardCheck.java)
- Handler and environment checks: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`EndpointRegistry`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EndpointRegistry.java)
- Tests: [`HarnessKeyboardTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessKeyboardTest.java), [`ClientKeyboardCheckTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/ClientKeyboardCheckTest.java), [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)
