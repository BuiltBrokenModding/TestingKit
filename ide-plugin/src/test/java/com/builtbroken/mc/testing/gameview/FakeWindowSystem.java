package com.builtbroken.mc.testing.gameview;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

class FakeWindowSystem implements WindowSystem
{

	final Map<Long, FakeWindow> all = new LinkedHashMap<>();
	boolean pressed;
	long underCursor;
	long focused;

	FakeWindow add(long handle, String className, String title)
	{
		final FakeWindow window = new FakeWindow(handle, className, title);
		all.put(handle, window);
		return window;
	}

	@Override
	public List<Long> windowsOfClass(String className)
	{
		return all.values().stream().filter(w -> w.className.equals(className)).map(w -> w.handle).toList();
	}

	@Override
	public boolean exists(long window)
	{
		return all.containsKey(window);
	}

	@Override
	public boolean isVisible(long window)
	{
		return all.get(window).shown;
	}

	@Override
	public String title(long window)
	{
		return all.get(window).title;
	}

	@Override
	public long style(long window)
	{
		return all.get(window).style;
	}

	@Override
	public void setStyle(long window, long style)
	{
		all.get(window).style = style;
	}

	@Override
	public void setParent(long window, long parent)
	{
		all.get(window).parent = parent;
	}

	@Override
	public void place(long window, int x, int y, int width, int height)
	{
		all.get(window).x = x;
		all.get(window).y = y;
		all.get(window).width = width;
		all.get(window).height = height;
	}

	@Override
	public int[] clientSize(long window)
	{
		return new int[]
		{all.get(window).width, all.get(window).height};
	}

	@Override
	public void setShown(long window, boolean shown)
	{
		all.get(window).shown = shown;
	}

	@Override
	public void requestClose(long window)
	{
		all.get(window).closeRequests++;
	}

	@Override
	public boolean mouseButtonPressed()
	{
		return pressed;
	}

	@Override
	public long windowUnderCursor()
	{
		return underCursor;
	}

	@Override
	public long rootOf(long window)
	{
		long current = window;
		while (all.get(current).parent != 0)
		{
			current = all.get(current).parent;
		}
		return current;
	}

	@Override
	public long focusedWindow(long window)
	{
		return focused;
	}

	@Override
	public void focus(long window)
	{
		focused = window;
	}
}
