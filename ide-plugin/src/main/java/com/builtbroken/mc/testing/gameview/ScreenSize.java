package com.builtbroken.mc.testing.gameview;

import java.util.Arrays;

/**
 * Resolution the game is shown at, in physical pixels. {@link #AUTO} follows
 * the size of the view.
 */
enum ScreenSize
{

	AUTO(0, 0), SIZE_854_480(854, 480), SIZE_1280_720(1280, 720), SIZE_1280_800(1280, 800), SIZE_1366_768(1366,
			768), SIZE_1440_900(1440, 900), SIZE_1600_900(1600,
					900), SIZE_1920_1080(1920, 1080), SIZE_2560_1440(2560, 1440), SIZE_3840_2160(3840, 2160);

	final int width;
	final int height;

	ScreenSize(int width, int height)
	{
		this.width = width;
		this.height = height;
	}

	/** The size with the given enum name, or {@link #AUTO} if there is none. */
	static ScreenSize named(String name)
	{
		return Arrays.stream(values()).filter(size -> size.name().equals(name)).findFirst().orElse(AUTO);
	}

	/**
	 * Whether a horizontal and a vertical scrollbar of the given thickness are
	 * needed to show this size in an area of the given size.
	 */
	boolean[] overflows(int areaWidth, int areaHeight, int bar)
	{
		boolean horizontal = width > areaWidth;
		// One scrollbar takes space away, which can make the other one needed.
		final boolean vertical = height > areaHeight - (horizontal ? bar : 0);
		horizontal = horizontal || vertical && width > areaWidth - bar;
		return new boolean[]
		{horizontal, vertical};
	}

	@Override
	public String toString()
	{
		return this == AUTO ? "Auto" : width + " × " + height;
	}
}
