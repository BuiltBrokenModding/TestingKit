package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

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

	@Test
	@DisplayName("encodes only the requested rectangle")
	void encodesRequestedRegion() throws Exception
	{
		// Arrange
		final BufferedImage image = ScreenshotPngEncoder.toImage(2, 2, new int[]
		{0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFF00});

		// Act
		final BufferedImage cropped = ImageIO
				.read(new ByteArrayInputStream(ScreenshotPngEncoder.encodeRegion(image, 1, 0, 2, 2)));

		// Assert
		assertCroppedPixels(cropped);
	}

	@Test
	@DisplayName("rejects a region outside the framebuffer")
	void rejectsRegionOutsideImage()
	{
		// Arrange
		final Map<String, String> framebuffer = new HashMap<>();
		framebuffer.put("framebufferWidth", "2");
		framebuffer.put("framebufferHeight", "2");

		// Act
		final HarnessRefusal refusal = refusalOf(
				() -> ScreenshotPngEncoder.encodeRegion(ScreenshotPngEncoder.toImage(2, 2, new int[4]), 1, 1, 3, 2));

		// Assert
		assertEquals(Arrays.asList(harnessConstants.ERROR_REQUEST_INVALID, framebuffer),
				Arrays.asList(refusal.getError().getKey(), refusal.getError().getDetails()),
				"A region outside the framebuffer is an invalid request that reports the framebuffer size");
	}

	private static HarnessRefusal refusalOf(Executable call)
	{
		return assertThrows(HarnessRefusal.class, call,
				"A requested screenshot region must fit inside the framebuffer");
	}

	private static void assertCroppedPixels(BufferedImage cropped)
	{
		assertEquals(1, cropped.getWidth(), "The crop width must be endX minus startX");
		assertEquals(2, cropped.getHeight(), "The crop height must be endY minus startY");
		assertEquals(0xFF00FF00, cropped.getRGB(0, 0), "The crop must begin at its requested top-left pixel");
		assertEquals(0xFFFFFF00, cropped.getRGB(0, 1), "The crop must include pixels before its exclusive end");
	}

	private static BufferedImage decodedPng() throws Exception
	{
		final byte[] png = ScreenshotPngEncoder.encode(2, 1, new int[]
		{0xFFFF0000, 0xFF00FF00});
		return ImageIO.read(new ByteArrayInputStream(png));
	}
}
