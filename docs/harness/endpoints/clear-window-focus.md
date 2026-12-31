# clearWindowFocus

Stops faking the window focus set by [setWindowFocus](set-window-focus.md). Back to the [harness overview](../README.md).

## Signature

```thrift
OperationResult clearWindowFocus(1: i32 waitMillis) throws (1: HarnessFailure failure)
```

`waitMillis` is described in [operation results](wait-for-operation.md#operation-results). It reattaches the window's own focus callback and gives the game the focus GLFW reports for the window (`osFocused` in the [result](get-window-focus.md#result)). It does nothing when focus is not faked, so it is safe to call twice. The payload is `windowFocus`, a `WindowFocusState` with `overridden` `false`.

Events that the window delivered while focus was faked were dropped, so the game may take a different value than it had before the fake. Live, with OS input blocked on Windows, the game's own flag started `false` and was `true` after clearing, because GLFW still reported the disabled window as active.

## Errors and environments

The call throws `HarnessFailure` with the [common keys](wait-for-operation.md#errors). A `FAILED` result can have `error.window.unavailable`. Available in a `CLIENT` environment, including a client hosting an integrated server; see [getEndpoints](get-endpoints.md).

## Example

`requireSuccess` in the Java example is the helper in [Recommended usage](../usage.md#java).

```java
requireSuccess("setWindowFocus", client.setWindowFocus(true, 2000));
try
{
	// ... run the test ...
} finally
{
	requireSuccess("clearWindowFocus", client.clearWindowFocus(2000));
}
```

```python
from harness_client import ACTION_WAIT_MILLIS, require_success

require_success(harness.setWindowFocus(True, ACTION_WAIT_MILLIS), "setWindowFocus")
try:
    pass  # run the test
finally:
    require_success(harness.clearWindowFocus(ACTION_WAIT_MILLIS), "clearWindowFocus")
```

## Source and tests

- [`ClientWindowFocus`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientWindowFocus.java), [`WindowFocusControl`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/WindowFocusControl.java)
- Tests: [`WindowFocusControlTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/WindowFocusControlTest.java), [`HarnessWindowFocusTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessWindowFocusTest.java)
