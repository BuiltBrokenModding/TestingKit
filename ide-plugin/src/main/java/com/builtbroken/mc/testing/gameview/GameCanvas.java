package com.builtbroken.mc.testing.gameview;

import java.awt.Canvas;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.lang.reflect.Method;

/**
 * Heavyweight component whose native window hosts the game. AWT destroys that
 * window, and every child with it, when the component leaves the screen, so the
 * game is moved out first.
 */
class GameCanvas extends Canvas
{

	private final transient GameWindowEmbedder embedder;

	GameCanvas(GameWindowEmbedder embedder)
	{
		this.embedder = embedder;
		setBackground(Color.BLACK);
	}

	/** Native handle of this canvas, or 0 while it is not on screen. */
	long handle()
	{
		if (!isDisplayable())
		{
			return 0;
		}
		try
		{
			// AWT has no public API for window handles. The IDE opens these packages to
			// plugins.
			final Object accessor = Class.forName("sun.awt.AWTAccessor").getMethod("getComponentAccessor").invoke(null);
			final Object peer = Class.forName("sun.awt.AWTAccessor$ComponentAccessor")
					.getMethod("getPeer", Component.class).invoke(accessor, this);
			final Method getHandle = peer.getClass().getMethod("getHWnd");
			getHandle.setAccessible(true);
			return (long) getHandle.invoke(peer);
		} catch (ReflectiveOperationException e)
		{
			throw new IllegalStateException("Could not get the native window of the game view", e);
		}
	}

	@Override
	public void addNotify()
	{
		super.addNotify();
		embedder.resume(handle());
	}

	@Override
	public void removeNotify()
	{
		embedder.park();
		super.removeNotify();
	}

	@Override
	public void paint(Graphics graphics)
	{
		// The game draws over the whole canvas.
	}
}
