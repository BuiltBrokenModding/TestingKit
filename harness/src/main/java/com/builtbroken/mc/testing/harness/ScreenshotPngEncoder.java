package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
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

	static byte[] encodeRegion(BufferedImage image, int startX, int startY, int endX, int endY)
	{
		if (image == null)
		{
			throw new IllegalArgumentException("Screenshot image must not be null");
		}
		validateRegion(image.getWidth(), image.getHeight(), startX, startY, endX, endY);
		return encode(image.getSubimage(startX, startY, endX - startX, endY - startY));
	}

	static void validateRegion(int framebufferWidth, int framebufferHeight, int startX, int startY, int endX, int endY)
	{
		if (framebufferWidth <= 0 || framebufferHeight <= 0 || startX < 0 || startY < 0 || endX <= startX
				|| endY <= startY || endX > framebufferWidth || endY > framebufferHeight)
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_REQUEST_INVALID,
					"Screenshot region must be a non-empty rectangle inside the framebuffer", "framebufferWidth",
					String.valueOf(framebufferWidth), "framebufferHeight", String.valueOf(framebufferHeight));
		}
	}
}
