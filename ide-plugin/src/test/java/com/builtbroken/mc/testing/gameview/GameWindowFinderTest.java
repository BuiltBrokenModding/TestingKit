package com.builtbroken.mc.testing.gameview;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
@DisplayName("GameWindowFinder")
class GameWindowFinderTest
{

	private final FakeWindowSystem windows = new FakeWindowSystem();
	private final GameWindowFinder finder = new GameWindowFinder(windows);

	@Test
	@DisplayName("finds the visible Minecraft window among other windows")
	void findsVisibleMinecraftWindow()
	{
		// Arrange - a helper window, a different GLFW app, and the game
		windows.add(1, "GLFW30", "GLFW message window").shown = false;
		windows.add(2, "GLFW30", "Another game");
		windows.add(3, "GLFW30", "Minecraft 1.14.4");

		// Act - search without ignoring anything
		final long found = finder.find(Set.of());

		// Assert - only the game matches
		assertEquals(3, found);
	}

	@Test
	@DisplayName("skips games that were already open before the launch")
	void skipsIgnoredWindows()
	{
		// Arrange - one game open before the launch, one opened after
		windows.add(1, "GLFW30", "Minecraft 1.14.4");
		final Set<Long> before = finder.openWindows();
		windows.add(2, "GLFW30", "Minecraft 1.14.4");

		// Act - search while ignoring the earlier game
		final long found = finder.find(before);

		// Assert - the new game is chosen
		assertEquals(2, found);
	}
}
