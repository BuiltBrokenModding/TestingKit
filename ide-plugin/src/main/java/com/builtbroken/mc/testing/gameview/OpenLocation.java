package com.builtbroken.mc.testing.gameview;

/** Where the game view is shown. */
enum OpenLocation
{
	TOOL_WINDOW("Tool window"), EDITOR("Editor tab");

	private final String label;

	OpenLocation(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
