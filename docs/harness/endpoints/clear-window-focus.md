# clearWindowFocus

Stops faking the window focus set by [setWindowFocus](set-window-focus.md). Back to the [harness overview](../README.md).

## Signature

```thrift
WindowFocusState clearWindowFocus() throws (1: EndpointUnavailable unavailable)
```

Takes no arguments. It reattaches the window's own focus callback and gives the game the focus GLFW reports for the window (`osFocused` in the [result](get-window-focus.md#result)). It does nothing when focus is not faked, so it is safe to call twice. The returned `WindowFocusState` shows `overridden` as `false`.

Events that the window delivered while focus was faked were dropped, so the game may take a different value than it had before the fake. Live, with OS input blocked on Windows, the game's own flag started `false` and was `true` after clearing, because GLFW still reported the disabled window as active.

## Errors and environments

- `EndpointUnavailable`: not a physical client. Available in a `CLIENT` environment, including a client hosting an integrated server; see [getEndpoints](get-endpoints.md).

## Example

```java
client.setWindowFocus(true);
// ... run the test ...
client.clearWindowFocus();
```

```python
harness.setWindowFocus(True)
try:
    pass  # run the test
finally:
    harness.clearWindowFocus()
```

## Source and tests

- [`ClientWindowFocus`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientWindowFocus.java), [`WindowFocusControl`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/WindowFocusControl.java)
- Tests: [`WindowFocusControlTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/WindowFocusControlTest.java), [`HarnessWindowFocusTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessWindowFocusTest.java)
