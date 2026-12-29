# setWindowFocus

Makes the game treat its window as focused (or unfocused) whatever the operating system says, so a window that sits in the background, or has its [operating system input blocked](../README.md#blocking-operating-system-input), keeps behaving as focused. Back to the [harness overview](../README.md).

## Signature

```thrift
WindowFocusState setWindowFocus(1: bool focused) throws (1: EndpointUnavailable unavailable)
```

`focused` is the focus the game should see. The call returns the resulting [`WindowFocusState`](get-window-focus.md#result). Undo it with [clearWindowFocus](clear-window-focus.md); read it with [getWindowFocus](get-window-focus.md).

## What it changes

Minecraft keeps one flag for window focus, set only by the window's GLFW focus callback. The flag is read by the mouse handler, which captures the cursor only while the game is focused, and by the renderer, which opens the pause menu when focus is lost and `pauseOnLostFocus` is on. Sources: `Minecraft.isGameFocused`, `MainWindow` (registers `glfwSetWindowFocusCallback`), `MouseHelper`, `GameRenderer`; names checked against the Forge 1.14.4 jar and the `20200119` mappings.

The first call detaches the window's focus callback and sets the flag directly, so a later focus event from the operating system cannot undo it. Calling it again only changes the faked value. Nothing is sent to the operating system and the window is not moved or focused.

## Effects seen live

Checked in a running client with OS input blocked and `pauseOnLostFocus` left on, on Windows:

- With focus faked on, entering a world did not open the pause menu, and the cursor was captured (`cursorGrabbed` was `true`, so a guarded click was refused as described in [sendMouseButtonEvent](send-mouse-button-event.md#guarding-a-press-with-an-expected-position)).
- Faking focus off in that world opened the pause menu within a few seconds.
- The faked value held across a wait with no further calls.

## Errors

- `EndpointUnavailable`: not a physical client; see Environments.
- A failure to reach the window (for example before it exists) is reported as a server error, not a typed exception.

## Environments

Available only in a physical `CLIENT` environment, including a client hosting an integrated server. A dedicated server call is refused with `EndpointUnavailable`; see [getEndpoints](get-endpoints.md).

## Example

```java
client.setWindowFocus(true);   // do this at the main menu, before opening a world
// ... drive the game with setMousePosition and clickMouseButton ...
client.clearWindowFocus();
```

```python
harness.setWindowFocus(True)
state = harness.getWindowFocus()
print(state.focused, state.overridden, state.osFocused)
harness.clearWindowFocus()
```

## Limits

- Call it before the game would pause. A world that is already paused because focus was lost stays on the pause menu until you resume it, for example with a click on its resume button.
- Checked live on Windows only. Whether other systems behave the same has not been checked.
- The window was never moved to the background by hand in these runs. With OS input blocked it never had keyboard focus, which is the case that was checked; a window covered by another one while input is not blocked has not been run.
- Only the focus flag is faked. Other input is unchanged: with blocking on there is still no keyboard endpoint.

## Source and tests

- Control logic: [`WindowFocusControl`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/WindowFocusControl.java); live window access: [`ClientWindowFocus`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientWindowFocus.java)
- Handler and environment checks: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`EndpointRegistry`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EndpointRegistry.java)
- Tests: [`WindowFocusControlTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/WindowFocusControlTest.java), [`HarnessWindowFocusTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessWindowFocusTest.java), [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java). They use stand-ins for Minecraft, so they do not prove behavior in a running game.
