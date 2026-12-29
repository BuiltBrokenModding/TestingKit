package com.builtbroken.mc.testing.harness;

import java.awt.image.BufferedImage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.client.MainWindow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.NativeImage;
import net.minecraft.util.ScreenShotHelper;

/**
 * Captures the client framebuffer. OpenGL framebuffer access must run on the
 * client thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ClientScreenshotCheck
{
	private static final long CLIENT_THREAD_TIMEOUT_SECONDS = 10;

	static byte[] capture()
	{
		return ScreenshotPngEncoder.encode(captureImage(0, 0, 0, 0, false));
	}

	static byte[] captureRegion(int startX, int startY, int endX, int endY)
	{
		return ScreenshotPngEncoder.encodeRegion(captureImage(startX, startY, endX, endY, true), startX, startY, endX,
				endY);
	}

	private static BufferedImage captureImage(int startX, int startY, int endX, int endY, boolean crop)
	{
		return callOnClientThread(() ->
		{
			final Minecraft minecraft = Minecraft.getInstance();
			final MainWindow window = minecraft.mainWindow;
			if (window == null || window.getHandle() == 0)
			{
				throw new IllegalStateException("The Minecraft window is not available");
			}
			final int width = window.getFramebufferWidth();
			final int height = window.getFramebufferHeight();
			if (width <= 0 || height <= 0)
			{
				throw new IllegalStateException("The Minecraft framebuffer dimensions are not available");
			}
			if (crop)
			{
				ScreenshotPngEncoder.validateRegion(width, height, startX, startY, endX, endY);
			}
			try (NativeImage screenshot = ScreenShotHelper.createScreenshot(width, height, minecraft.getFramebuffer()))
			{
				return ScreenshotPngEncoder.toImage(screenshot.getWidth(), screenshot.getHeight(),
						screenshot.makePixelArray());
			}
		});
	}

	@SuppressWarnings("PMD.CloseResource") // Minecraft is a process-wide client singleton managed by Forge.
	private static <T> T callOnClientThread(Supplier<T> operation)
	{
		final Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.isOnExecutionThread())
		{
			return operation.get();
		}
		final FutureTask<T> task = new FutureTask<>(operation::get);
		minecraft.execute(task);
		try
		{
			return task.get(CLIENT_THREAD_TIMEOUT_SECONDS, TimeUnit.SECONDS);
		} catch (InterruptedException e)
		{
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Interrupted while accessing the Minecraft screenshot", e);
		} catch (ExecutionException e)
		{
			final Throwable cause = e.getCause();
			if (cause instanceof RuntimeException)
			{
				throw (RuntimeException) cause;
			}
			if (cause instanceof Error)
			{
				throw (Error) cause;
			}
			throw new IllegalStateException("Unable to access the Minecraft screenshot", e);
		} catch (TimeoutException e)
		{
			throw new IllegalStateException("Timed out waiting for the Minecraft client thread to capture a screenshot",
					e);
		}
	}
}
