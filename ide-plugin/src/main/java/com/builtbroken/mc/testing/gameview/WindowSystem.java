package com.builtbroken.mc.testing.gameview;

import java.util.List;

/**
 * The native window operations needed to host another process's window. Windows
 * are identified by their handle, where 0 means no window.
 */
interface WindowSystem
{

	List<Long> windowsOfClass(String className);

	boolean exists(long window);

	boolean isVisible(long window);

	String title(long window);

	long style(long window);

	void setStyle(long window, long style);

	void setParent(long window, long parent);

	/**
	 * Moves and resizes the window, relative to the top left of its parent, and
	 * applies pending style changes.
	 */
	void place(long window, int x, int y, int width, int height);

	/** Width and height of the area inside the window, in physical pixels. */
	int[] clientSize(long window);

	void setShown(long window, boolean shown);

	/** Asks the window to close, as its close button does, without waiting. */
	void requestClose(long window);

	/** True if a mouse button is down, or was pressed since the previous call. */
	boolean mouseButtonPressed();

	long windowUnderCursor();

	long rootOf(long window);

	/** The window with keyboard focus in the thread that owns the given window. */
	long focusedWindow(long window);

	void focus(long window);
}
