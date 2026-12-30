# scrollMouseWheel

Sends horizontal and vertical mouse-wheel offsets to Minecraft's own mouse handler without operating system input. Use `clickMouseButton(2, ...)` for a middle-click; this endpoint is for wheel movement. Back to the [harness overview](../README.md).

## Signature

```thrift
void scrollMouseWheel(1: double horizontal, 2: double vertical)
    throws (1: EndpointUnavailable unavailable, 2: InvalidMouseScroll invalidScroll)
```

The values are GLFW scroll offsets, passed unchanged to the game's callback. Positive horizontal values scroll right; positive vertical values scroll up. Fractional offsets are accepted, and zero on either axis means no movement on that axis. Both values must be finite; otherwise the call sends no event and throws `InvalidMouseScroll` with the rejected offsets and a reason.

The event is dispatched on the Minecraft client thread and acts at the current cursor position. With a screen open, move the cursor to the intended control first using [setMousePosition](set-mouse-position.md). What a screen or the game does with an offset depends on its current input handling.

## Environments

This endpoint is available only in a physical `CLIENT` environment, including a client hosting an integrated server. A dedicated-server call is refused with `EndpointUnavailable`; see [getEndpoints](get-endpoints.md).

## Example

```java
try
{
	client.scrollMouseWheel(0.0, 1.0);
} catch (InvalidMouseScroll invalid)
{
	System.out.println("Rejected wheel offsets: " + invalid.getHorizontal() + ", " + invalid.getVertical());
}
```

```python
from testkit_harness.ttypes import InvalidMouseScroll

try:
    harness.scrollMouseWheel(0.0, 1.0)
except InvalidMouseScroll as invalid:
    print("Rejected wheel offsets:", invalid.horizontal, invalid.vertical)
```

## Source and tests

- Client-thread callback dispatch and finite-value validation: [`ClientMouseCheck`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientMouseCheck.java)
- Callback access: [`accesstransformer.cfg`](../../../harness/src/main/resources/META-INF/accesstransformer.cfg)
- Endpoint gating and invalid-value validation: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`EndpointRegistry`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EndpointRegistry.java)
- Tests: [`HarnessMouseTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessMouseTest.java), [`ClientMouseCheckTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/ClientMouseCheckTest.java), [`MouseAccessTransformerTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/MouseAccessTransformerTest.java), [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)