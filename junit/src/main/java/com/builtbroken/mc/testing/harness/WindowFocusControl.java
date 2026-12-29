package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.WindowFocusState;

/**
 * Fakes the game's window focus state. While focus is faked the window's own
 * focus events are detached, so the operating system cannot undo the faked
 * value, for example when a blocked window is sent to the background.
 * <p>
 * The window is reached through {@link Window} so the logic can be tested
 * without a running game. Callers must use it from the client thread.
 */
final class WindowFocusControl
{
	private final Window window;
	private boolean overridden;

	WindowFocusControl(Window window)
	{
		this.window = window;
	}

	/**
	 * @return the focus the game sees, whether it is faked, and the real focus
	 */
	WindowFocusState state()
	{
		return new WindowFocusState().setFocused(window.gameFocused()).setOverridden(overridden)
				.setOsFocused(window.osFocused());
	}

	/**
	 * Makes the game see {@code focused} until {@link #clear()} is called.
	 *
	 * @param focused
	 *            the focus state the game should see
	 * @return the state after the change
	 */
	WindowFocusState set(boolean focused)
	{
		if (!overridden)
		{
			window.detachFocusEvents();
			overridden = true;
		}
		window.setGameFocused(focused);
		return state();
	}

	/**
	 * Returns focus handling to the window: its events are attached again and the
	 * game takes the real focus state. Does nothing when focus is not faked.
	 *
	 * @return the state after the change
	 */
	WindowFocusState clear()
	{
		if (overridden)
		{
			window.attachFocusEvents();
			window.setGameFocused(window.osFocused());
			overridden = false;
		}
		return state();
	}

	/** The parts of the game window that focus faking needs. */
	interface Window
	{
		/** @return the focus the game currently believes it has */
		boolean gameFocused();

		/** Sets the focus the game believes it has. */
		void setGameFocused(boolean focused);

		/** @return whether the operating system reports the window as focused */
		boolean osFocused();

		/** Stops the window's focus events reaching the game. */
		void detachFocusEvents();

		/** Lets the window's focus events reach the game again. */
		void attachFocusEvents();
	}
}
