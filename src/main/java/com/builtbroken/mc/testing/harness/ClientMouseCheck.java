package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.MousePosition;
import java.nio.DoubleBuffer;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.client.MainWindow;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.system.MemoryStack;

/**
 * Reads and moves the client cursor. GLFW cursor access must run on the client
 * thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ClientMouseCheck
{
	private static final long CLIENT_THREAD_TIMEOUT_SECONDS = 10;

	static MousePosition currentPosition()
	{
		return callOnClientThread(() ->
		{
			final MainWindow window = mainWindow();
			try (MemoryStack stack = MemoryStack.stackPush())
			{
				final DoubleBuffer x = stack.mallocDouble(1);
				final DoubleBuffer y = stack.mallocDouble(1);
				GLFW.glfwGetCursorPos(window.getHandle(), x, y);
				return toGuiPosition(x.get(0), y.get(0), window.getWidth(), window.getHeight(), window.getScaledWidth(),
						window.getScaledHeight());
			}
		});
	}

	static void setPosition(double x, double y)
	{
		if (!Double.isFinite(x) || !Double.isFinite(y))
		{
			throw new IllegalArgumentException("Mouse coordinates must be finite numbers");
		}
		callOnClientThread(() ->
		{
			final MainWindow window = mainWindow();
			GLFW.glfwSetCursorPos(window.getHandle(), toWindowCoordinate(x, window.getWidth(), window.getScaledWidth()),
					toWindowCoordinate(y, window.getHeight(), window.getScaledHeight()));
			return null;
		});
	}

	static MousePosition toGuiPosition(double x, double y, int windowWidth, int windowHeight, int guiWidth,
			int guiHeight)
	{
		return new MousePosition().setX(toGuiCoordinate(x, windowWidth, guiWidth))
				.setY(toGuiCoordinate(y, windowHeight, guiHeight));
	}

	static double toGuiCoordinate(double windowCoordinate, int windowSize, int guiSize)
	{
		validateDimensions(windowSize, guiSize);
		return windowCoordinate * guiSize / windowSize;
	}

	static double toWindowCoordinate(double guiCoordinate, int windowSize, int guiSize)
	{
		validateDimensions(windowSize, guiSize);
		if (guiCoordinate < 0 || guiCoordinate > guiSize)
		{
			throw new IllegalArgumentException("Mouse coordinate must be within the scaled game window");
		}
		return guiCoordinate * windowSize / guiSize;
	}

	private static MainWindow mainWindow()
	{
		final MainWindow window = Minecraft.getInstance().mainWindow;
		if (window == null || window.getHandle() == 0)
		{
			throw new IllegalStateException("The Minecraft window is not available");
		}
		return window;
	}

	private static void validateDimensions(int windowSize, int guiSize)
	{
		if (windowSize <= 0 || guiSize <= 0)
		{
			throw new IllegalStateException("The Minecraft window dimensions are not available");
		}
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
			throw new IllegalStateException("Interrupted while accessing the Minecraft mouse", e);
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
			throw new IllegalStateException("Unable to access the Minecraft mouse", e);
		} catch (TimeoutException e)
		{
			throw new IllegalStateException("Timed out waiting for the Minecraft client thread", e);
		}
	}
}
