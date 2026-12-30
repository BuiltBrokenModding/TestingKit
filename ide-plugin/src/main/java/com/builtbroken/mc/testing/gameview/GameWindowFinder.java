package com.builtbroken.mc.testing.gameview;

import java.util.Set;
import java.util.stream.Collectors;

class GameWindowFinder
{

	private static final String GLFW_WINDOW_CLASS = "GLFW30";
	private static final String TITLE_PREFIX = "Minecraft";

	private final WindowSystem windows;

	GameWindowFinder(WindowSystem windows)
	{
		this.windows = windows;
	}

	/**
	 * The first visible Minecraft window that is not in the ignored set, or 0 if
	 * there is none.
	 */
	long find(Set<Long> ignored)
	{
		return openWindows().stream().filter(window -> !ignored.contains(window)).findFirst().orElse(0L);
	}

	/** All Minecraft windows that are open now. */
	Set<Long> openWindows()
	{
		return windows.windowsOfClass(GLFW_WINDOW_CLASS).stream()
				.filter(window -> windows.isVisible(window) && windows.title(window).startsWith(TITLE_PREFIX))
				.collect(Collectors.toSet());
	}
}
