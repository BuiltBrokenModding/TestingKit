package com.builtbroken.mc.testing.harness;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ScreenshotPngEncoder
{
	static byte[] encode(int width, int height, int... argbPixels)
	{
		return encode(toImage(width, height, argbPixels));
	}

	static BufferedImage toImage(int width, int height, int... argbPixels)
	{
		final long pixelCount = (long) width * height;
		if (width <= 0 || height <= 0 || argbPixels == null || pixelCount != argbPixels.length)
		{
			throw new IllegalArgumentException("Screenshot dimensions must match the pixel array");
		}
		final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		image.setRGB(0, 0, width, height, argbPixels, 0, width);
		return image;
	}

	static byte[] encode(BufferedImage image)
	{
		try (ByteArrayOutputStream output = new ByteArrayOutputStream())
		{
			if (!ImageIO.write(image, "png", output))
			{
				throw new IllegalStateException("No PNG image writer is available");
			}
			return output.toByteArray();
		} catch (IOException e)
		{
			throw new IllegalStateException("Unable to encode screenshot as PNG", e);
		}
	}
}
