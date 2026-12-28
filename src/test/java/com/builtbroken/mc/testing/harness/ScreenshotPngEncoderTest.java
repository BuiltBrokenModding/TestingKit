package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Screenshot PNG encoding")
class ScreenshotPngEncoderTest
{
	@Test
	@DisplayName("encodes a decodable PNG")
	void encodesDecodablePng() throws Exception
	{
		assertNotNull(decodedPng(), "The result must be a readable PNG image");
	}

	@Test
	@DisplayName("preserves the image width")
	void preservesWidth() throws Exception
	{
		assertEquals(2, decodedPng().getWidth(), "The encoded image must preserve its width");
	}

	@Test
	@DisplayName("preserves the image height")
	void preservesHeight() throws Exception
	{
		assertEquals(1, decodedPng().getHeight(), "The encoded image must preserve its height");
	}

	@Test
	@DisplayName("preserves the first pixel color")
	void preservesFirstPixel() throws Exception
	{
		assertEquals(0xFFFF0000, decodedPng().getRGB(0, 0), "The encoded image must preserve its pixel colors");
	}

	@Test
	@DisplayName("preserves the second pixel color")
	void preservesSecondPixel() throws Exception
	{
		assertEquals(0xFF00FF00, decodedPng().getRGB(1, 0), "The encoded image must preserve its pixel colors");
	}

	@Test
	@DisplayName("rejects pixel arrays that do not match the dimensions")
	void rejectsIncorrectPixelCount()
	{
		assertThrows(IllegalArgumentException.class, () -> ScreenshotPngEncoder.encode(2, 1, new int[]
		{0xFFFFFFFF}), "Every image pixel must have a corresponding ARGB value");
	}

	@Test
	@DisplayName("rejects non-positive image dimensions")
	void rejectsInvalidDimensions()
	{
		assertThrows(IllegalArgumentException.class, () -> ScreenshotPngEncoder.encode(0, 1, new int[0]),
				"Screenshot dimensions must be positive");
	}

	private static BufferedImage decodedPng() throws Exception
	{
		final byte[] png = ScreenshotPngEncoder.encode(2, 1, new int[]
		{0xFFFF0000, 0xFF00FF00});
		return ImageIO.read(new ByteArrayInputStream(png));
	}
}
