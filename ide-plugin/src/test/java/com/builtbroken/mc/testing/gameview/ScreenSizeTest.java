package com.builtbroken.mc.testing.gameview;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Tag("unit")
@DisplayName("ScreenSize")
class ScreenSizeTest
{

	@ParameterizedTest(name = "{0} in {1}x{2}: horizontal {3}, vertical {4}")
	@DisplayName("shows only the scrollbars it needs")
	@CsvSource(
	{"AUTO, 100, 100, false, false", "SIZE_1280_720, 1280, 720, false, false", "SIZE_1280_720, 1000, 800, true, false",
			"SIZE_1280_720, 1400, 600, false, true", "SIZE_1280_720, 1280, 600, true, true",
			"SIZE_1280_720, 1000, 725, true, true"})
	void overflows(ScreenSize size, int width, int height, boolean horizontal, boolean vertical)
	{
		assertArrayEquals(new boolean[]
		{horizontal, vertical}, size.overflows(width, height, 10));
	}
}
