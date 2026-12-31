# scrollMouseWheel

Sends horizontal and vertical mouse-wheel offsets to Minecraft's own mouse handler without operating system input. Use `clickMouseButton(2, ...)` for a middle-click; this endpoint is for wheel movement. Back to the [harness overview](../README.md).

## Signature

```thrift
OperationResult scrollMouseWheel(1: double horizontal, 2: double vertical, 3: i32 waitMillis)
    throws (1: HarnessFailure failure)
```

The values are GLFW scroll offsets, passed unchanged to the game's callback. Positive horizontal values scroll right; positive vertical values scroll up. Fractional offsets are accepted, and zero on either axis means no movement on that axis. Both values must be finite. `waitMillis` is described in [operation results](wait-for-operation.md#operation-results), and the payload is [`input`](wait-for-operation.md#operation-results).

The event is dispatched on the Minecraft client thread and acts at the current cursor position. With a screen open, move the cursor to the intended control first using [setMousePosition](set-mouse-position.md). What a screen or the game does with an offset depends on its current input handling.

## Errors

Besides the [common keys](wait-for-operation.md#errors), the call throws `HarnessFailure` with `error.input.invalid_scroll` for an offset that is not finite (`details.horizontal`, `details.vertical`), and sends no event. A `FAILED` result can have `error.window.unavailable`.

## Environments

This endpoint is available only in a physical `CLIENT` environment, including a client hosting an integrated server. A dedicated-server call is refused with `error.endpoint.unsupported_environment`; see [getEndpoints](get-endpoints.md).

## Example

`requireSuccess` in the Java example is the helper in [Recommended usage](../usage.md#java). It makes a `FAILED` result reach the `catch` too; without it only a refused call would.

```java
try
{
	requireSuccess("scrollMouseWheel", client.scrollMouseWheel(0.0, 1.0, 2000));
} catch (HarnessFailure failure)
{
	System.out.println(failure.getError().getKey() + " " + failure.getError().getDetails());
}
```

```python
from harness_client import ACTION_WAIT_MILLIS, require_success

require_success(harness.scrollMouseWheel(0.0, 1.0, ACTION_WAIT_MILLIS), "scrollMouseWheel")
```

## Source and tests

- Client-thread callback dispatch and finite-value validation: [`ClientMouseCheck`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientMouseCheck.java)
- Callback access: [`accesstransformer.cfg`](../../../harness/src/main/resources/META-INF/accesstransformer.cfg)
- Endpoint gating and invalid-value validation: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`EndpointRegistry`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EndpointRegistry.java)
- Tests: [`HarnessMouseTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessMouseTest.java), [`ClientMouseCheckTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/ClientMouseCheckTest.java), [`MouseAccessTransformerTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/MouseAccessTransformerTest.java), [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)