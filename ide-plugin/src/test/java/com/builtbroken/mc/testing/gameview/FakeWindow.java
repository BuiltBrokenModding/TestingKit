package com.builtbroken.mc.testing.gameview;

class FakeWindow
{

	final long handle;
	final String className;
	final String title;
	long style;
	long parent;
	int x;
	int y;
	int width;
	int height;
	boolean shown = true;
	int closeRequests;

	FakeWindow(long handle, String className, String title)
	{
		this.handle = handle;
		this.className = className;
		this.title = title;
	}
}
