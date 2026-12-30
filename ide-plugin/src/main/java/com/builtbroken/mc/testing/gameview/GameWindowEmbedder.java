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
			windows.fill(window, size[0], size[1]);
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

	void fit()
	{
		if (host == 0)
		{
			return;
		}
		final int[] size = windows.clientSize(host);
		if (size[0] > 0 && size[1] > 0 && !Arrays.equals(size, windows.clientSize(window)))
		{
			windows.fill(window, size[0], size[1]);
		}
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
		final int[] size = windows.clientSize(host);
		windows.fill(window, size[0], size[1]);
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
