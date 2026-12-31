# getWindowFocus

Reports whether the game treats its window as focused, whether that is faked by [setWindowFocus](set-window-focus.md), and what the operating system layer reports. Back to the [harness overview](../README.md).

## Signature

```thrift
WindowFocusState getWindowFocus() throws (1: HarnessFailure failure)
```

Takes no arguments and runs on the Minecraft client thread.

## Result

| Field | Type | Meaning |
| --- | --- | --- |
| `focused` | `bool` | What the game believes: `true` when it treats its window as focused |
| `overridden` | `bool` | `true` while focus is faked by `setWindowFocus`, so the window's own focus events are ignored |
| `osFocused` | `bool` | Whether GLFW reports the game window as the active window right now; this is the value [clearWindowFocus](clear-window-focus.md) gives the game back |

With OS input blocking on, Windows disables the game window. Live, the game's own `focused` flag started `false` while GLFW still reported the window as active, so `osFocused` was `true`. Treat `osFocused` as GLFW's answer, not proof that the window has keyboard focus.

## Errors and environments

The call throws `HarnessFailure` with `error.endpoint.unsupported_environment` when this is not a physical client, or `error.window.unavailable`; see [Harness errors](../errors.md). Available in a `CLIENT` environment, including a client hosting an integrated server; see [getEndpoints](get-endpoints.md).

## Example

```java
WindowFocusState state = client.getWindowFocus();
System.out.println("game sees focus: " + state.isFocused() + ", faked: " + state.isOverridden());
```

```python
state = harness.getWindowFocus()
print(state.focused, state.overridden, state.osFocused)
```

## Source and tests

- [`ClientWindowFocus`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientWindowFocus.java), [`WindowFocusControl`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/WindowFocusControl.java)
- Tests: [`WindowFocusControlTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/WindowFocusControlTest.java), [`HarnessWindowFocusTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessWindowFocusTest.java)
