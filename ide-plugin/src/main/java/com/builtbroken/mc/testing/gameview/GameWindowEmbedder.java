package com.builtbroken.mc.testing.gameview;

import java.util.Arrays;

/**
 * Keeps one game window inside a host window. While there is no host (the view
 * is hidden) the game window is parked: hidden and top level, so destroying the
 * old host cannot destroy it.
 */
class GameWindowEmbedder
{

	private static final long WS_CHILD = 0x40000000L;
	private static final long WS_POPUP = 0x80000000L;
	private static final long WS_CLIPCHILDREN = 0x02000000L;
	private static final long WS_CAPTION = 0x00C00000L;
	private static final long WS_SYSMENU = 0x00080000L;
	private static final long WS_THICKFRAME = 0x00040000L;
	private static final long WS_MINIMIZEBOX = 0x00020000L;
	private static final long WS_MAXIMIZEBOX = 0x00010000L;
	private static final long DECORATIONS = WS_POPUP | WS_CAPTION | WS_SYSMENU | WS_THICKFRAME | WS_MINIMIZEBOX
			| WS_MAXIMIZEBOX;

	private final WindowSystem windows;
	private long window;
	private long host;
	private long originalStyle;
	private long poppedOut;
	private long closeRequested;
	private ScreenSize size = ScreenSize.AUTO;
	private int scrollX;
	private int scrollY;
	/** Where the game was last put within the host. */
	private int[] bounds;

	GameWindowEmbedder(WindowSystem windows)
	{
		this.windows = windows;
	}

	/** The game window being managed, or 0. */
	long window()
	{
		return window;
	}

	/** True while the game is inside the host. */
	boolean isEmbedded()
	{
		return host != 0;
	}

	void attach(long gameWindow, long hostWindow)
	{
		poppedOut = 0;
		if (gameWindow != window)
		{
			release();
			window = gameWindow;
			originalStyle = windows.style(gameWindow);
		}
		if (hostWindow == 0)
		{
			park();
		} else
		{
			embed(hostWindow);
		}
	}

	void resume(long hostWindow)
	{
		if (window != 0 && hostWindow != 0 && windows.exists(window))
		{
			embed(hostWindow);
		}
	}

	void park()
	{
		if (window != 0 && windows.exists(window))
		{
			windows.setShown(window, false);
			detach();
		}
	}

	void release()
	{
		if (window != 0 && windows.exists(window))
		{
			detach();
			final int[] size = windows.clientSize(window);
			windows.place(window, 0, 0, size[0], size[1]);
			windows.setShown(window, true);
		}
		window = 0;
		host = 0;
	}

	/** Like {@link #release()}, but the game can be docked again. */
	void popOut()
	{
		final long game = window;
		release();
		poppedOut = game;
	}

	/** True if a popped out game is still running. */
	boolean canDock()
	{
		return poppedOut != 0 && windows.exists(poppedOut);
	}

	void dock(long hostWindow)
	{
		if (canDock())
		{
			attach(poppedOut, hostWindow);
		}
	}

	/**
	 * Asks the game to shut itself down, docked or popped out. False if there is no
	 * game window to ask, or it was asked already.
	 */
	boolean requestClose()
	{
		final long game = window != 0 ? window : poppedOut;
		if (game == 0 || game == closeRequested || !windows.exists(game))
		{
			return false;
		}
		closeRequested = game;
		windows.requestClose(game);
		return true;
	}

	ScreenSize size()
	{
		return size;
	}

	/** Shows the game at the given resolution. */
	void setSize(ScreenSize screenSize)
	{
		size = screenSize;
		fit();
	}

	/** Moves a game larger than the host, in pixels from its top left. */
	void scrollTo(int x, int y)
	{
		scrollX = x;
		scrollY = y;
		fit();
	}

	/**
	 * Position and size of an embedded game within the host, or null if it is not
	 * embedded or simply fills the host.
	 */
	int[] fixedBounds()
	{
		return host == 0 || size == ScreenSize.AUTO || bounds == null ? null : bounds.clone();
	}

	void fit()
	{
		if (host == 0)
		{
			return;
		}
		final int[] area = windows.clientSize(host);
		if (area[0] <= 0 || area[1] <= 0)
		{
			return;
		}
		final int[] target = target(area);
		final int[] actual = windows.clientSize(window);
		if (!Arrays.equals(target, bounds) || target[2] != actual[0] || target[3] != actual[1])
		{
			place(target);
		}
	}

	// A fixed size is centred while it fits, and scrolled once it does not.
	private int[] target(int[] area)
	{
		if (size == ScreenSize.AUTO)
		{
			return new int[]
			{0, 0, area[0], area[1]};
		}
		return new int[]
		{offset(area[0], size.width, scrollX), offset(area[1], size.height, scrollY), size.width, size.height};
	}

	private static int offset(int area, int game, int scroll)
	{
		return game <= area ? (area - game) / 2 : -Math.max(0, Math.min(scroll, game - area));
	}

	private void place(int[] target)
	{
		bounds = target;
		windows.place(window, target[0], target[1], target[2], target[3]);
	}

	/**
	 * Call often. Moves keyboard focus into or out of the game to follow mouse
	 * clicks.
	 */
	void update()
	{
		if (window == 0)
		{
			return;
		}
		if (!windows.exists(window))
		{
			window = 0;
			host = 0;
			return;
		}
		if (host != 0)
		{
			fit();
			followClick();
		}
	}

	private void embed(long hostWindow)
	{
		host = hostWindow;
		windows.setStyle(host, windows.style(host) | WS_CLIPCHILDREN);
		windows.setStyle(window, originalStyle & ~DECORATIONS | WS_CHILD);
		windows.setParent(window, host);
		windows.setShown(window, true);
		// Always placed, because that also applies the new style.
		place(target(windows.clientSize(host)));
	}

	private void detach()
	{
		if (host != 0)
		{
			windows.setParent(window, 0);
			windows.setStyle(window, originalStyle);
			host = 0;
		}
	}

	// The game window belongs to another process, so AWT never sees its clicks or
	// moves focus for it.
	private void followClick()
	{
		if (!windows.mouseButtonPressed())
		{
			return;
		}
		final long clicked = windows.windowUnderCursor();
		if (clicked == window)
		{
			windows.focus(window);
		} else if (clicked != 0 && windows.focusedWindow(window) == window
				&& windows.rootOf(clicked) == windows.rootOf(window))
		{
			windows.focus(windows.rootOf(window));
		}
	}
}
