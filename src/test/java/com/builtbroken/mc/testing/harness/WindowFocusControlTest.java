package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.builtbroken.mc.testing.harness.thrift.WindowFocusState;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Window focus control")
class WindowFocusControlTest
{
	private static final String DETACH = "detach";
	private static final String ATTACH = "attach";
	private static final String SET_FOCUSED = "setGameFocused:true";
	private static final String SET_UNFOCUSED = "setGameFocused:false";

	private FakeWindow window;
	private WindowFocusControl control;

	@BeforeEach
	void setUp()
	{
		window = new FakeWindow();
		control = new WindowFocusControl(window);
	}

	@Test
	@DisplayName("reports the game's own focus when nothing is faked")
	void reportsRealFocusWithoutAnOverride()
	{
		// Arrange
		window.gameFlag = true;
		window.osFlag = true;

		// Act
		final WindowFocusState state = control.state();

		// Assert
		assertEquals(new WindowFocusState().setFocused(true).setOverridden(false).setOsFocused(true), state,
				"Without an override the game's focus and the operating system's focus must be reported as they are");
	}

	@Test
	@DisplayName("makes an unfocused window look focused")
	void fakesFocus()
	{
		// Arrange
		window.osFlag = false;

		// Act
		final WindowFocusState state = control.set(true);

		// Assert
		assertEquals(new WindowFocusState().setFocused(true).setOverridden(true).setOsFocused(false), state,
				"The game must see a focused window while the operating system reports none");
	}

	@Test
	@DisplayName("makes a focused window look unfocused")
	void fakesLostFocus()
	{
		// Arrange
		window.osFlag = true;
		window.gameFlag = true;

		// Act
		final WindowFocusState state = control.set(false);

		// Assert
		assertEquals(new WindowFocusState().setFocused(false).setOverridden(true).setOsFocused(true), state,
				"The game must see an unfocused window while the operating system reports focus");
	}

	@Test
	@DisplayName("stops the window's own focus events before changing the game state")
	void detachesFocusEventsFirst()
	{
		// Act
		control.set(true);

		// Assert
		assertEquals(Arrays.asList(DETACH, SET_FOCUSED), window.calls,
				"Real focus events must be dropped first so they cannot undo the faked value");
	}

	@Test
	@DisplayName("detaches focus events only once while faking")
	void detachesOnce()
	{
		// Act
		control.set(true);
		control.set(false);

		// Assert
		assertEquals(Arrays.asList(DETACH, SET_FOCUSED, SET_UNFOCUSED), window.calls,
				"Changing the faked value must not detach the focus events a second time");
	}

	@Test
	@DisplayName("keeps the faked value when the game's own state changes")
	void reportsTheFakedValue()
	{
		// Arrange
		control.set(true);
		window.gameFlag = false;

		// Act
		final boolean overridden = control.state().isOverridden();

		// Assert
		assertTrue(overridden, "The control must keep reporting that focus is faked");
	}

	@Test
	@DisplayName("restores real focus events and the real focus state when cleared")
	void clearRestoresRealFocus()
	{
		// Arrange
		window.osFlag = false;
		control.set(true);
		window.calls.clear();

		// Act
		control.clear();

		// Assert
		assertEquals(Arrays.asList(ATTACH, SET_UNFOCUSED), window.calls,
				"Clearing must reattach the focus events and give the game the real focus state");
	}

	@Test
	@DisplayName("reports focus as no longer faked once cleared")
	void clearedStateIsNotOverridden()
	{
		// Arrange
		window.osFlag = false;
		control.set(true);

		// Act
		final WindowFocusState state = control.clear();

		// Assert
		assertEquals(new WindowFocusState().setFocused(false).setOverridden(false).setOsFocused(false), state,
				"The cleared state must no longer be marked as faked");
	}

	@Test
	@DisplayName("does nothing when cleared without an override")
	void clearWithoutOverrideChangesNothing()
	{
		// Act
		control.clear();

		// Assert
		assertEquals(Collections.emptyList(), window.calls, "Clearing when nothing is faked must not touch the window");
	}

	@Test
	@DisplayName("can fake focus again after being cleared")
	void canBeSetAgainAfterClear()
	{
		// Arrange
		control.set(true);
		control.clear();
		window.calls.clear();

		// Act
		control.set(true);

		// Assert
		assertEquals(Arrays.asList(DETACH, SET_FOCUSED), window.calls,
				"A new override must detach the focus events again");
	}

	private static class FakeWindow implements WindowFocusControl.Window
	{
		private boolean gameFlag;
		private boolean osFlag;
		private final List<String> calls = new ArrayList<>();

		@Override
		public boolean gameFocused()
		{
			return gameFlag;
		}

		@Override
		public void setGameFocused(boolean focused)
		{
			calls.add(focused ? SET_FOCUSED : SET_UNFOCUSED);
			gameFlag = focused;
		}

		@Override
		public boolean osFocused()
		{
			return osFlag;
		}

		@Override
		public void detachFocusEvents()
		{
			calls.add(DETACH);
		}

		@Override
		public void attachFocusEvents()
		{
			calls.add(ATTACH);
		}
	}
}
