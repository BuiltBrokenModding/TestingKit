package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.MousePosition;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.client.MainWindow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHelper;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import org.lwjgl.glfw.GLFW;

/**
 * Reads and drives the client's mouse. Input is delivered to Minecraft's own
 * mouse handler, the same callbacks GLFW invokes for real input, so the
 * operating system cursor is never moved and no OS clicks are sent. Mouse
 * access must run on the client thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ClientMouseCheck
{
	private static final long CLIENT_THREAD_TIMEOUT_SECONDS = 10;
	/** Highest button number GLFW defines (GLFW_MOUSE_BUTTON_LAST). */
	static final int MAX_BUTTON = GLFW.GLFW_MOUSE_BUTTON_LAST;

	/** SRG name of {@code MouseHelper.mouseButtonCallback(long, int, int, int)}. */
	private static final String BUTTON_CALLBACK = "func_198023_a";
	/** SRG name of {@code MouseHelper.cursorPosCallback(long, double, double)}. */
	private static final String CURSOR_CALLBACK = "func_198022_b";

	private static Method cachedButtonCallback;
	private static Method cachedCursorCallback;

	static MousePosition currentPosition()
	{
		return callOnClientThread(() ->
		{
			final MainWindow window = mainWindow();
			final MouseHelper mouse = Minecraft.getInstance().mouseHelper;
			return toGuiPosition(mouse.getMouseX(), mouse.getMouseY(), window.getWidth(), window.getHeight(),
					window.getScaledWidth(), window.getScaledHeight());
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
			invoke(cursorCallback(), window.getHandle(),
					toWindowCoordinate(x, window.getWidth(), window.getScaledWidth()),
					toWindowCoordinate(y, window.getHeight(), window.getScaledHeight()));
			return null;
		});
	}

	/**
	 * Presses or releases a mouse button at the game's current cursor position.
	 *
	 * @param button
	 *            GLFW button number, 0 to {@link #MAX_BUTTON}
	 * @param pressed
	 *            true to press, false to release
	 */
	static void setButton(int button, boolean pressed)
	{
		if (button < 0 || button > MAX_BUTTON)
		{
			throw new IllegalArgumentException("Mouse button must be between 0 and " + MAX_BUTTON);
		}
		callOnClientThread(() ->
		{
			invoke(buttonCallback(), mainWindow().getHandle(), button, pressed ? GLFW.GLFW_PRESS : GLFW.GLFW_RELEASE,
					0);
			return null;
		});
	}

	private static Method buttonCallback()
	{
		if (cachedButtonCallback == null)
		{
			cachedButtonCallback = ObfuscationReflectionHelper.findMethod(MouseHelper.class, BUTTON_CALLBACK,
					long.class, int.class, int.class, int.class);
		}
		return cachedButtonCallback;
	}

	private static Method cursorCallback()
	{
		if (cachedCursorCallback == null)
		{
			cachedCursorCallback = ObfuscationReflectionHelper.findMethod(MouseHelper.class, CURSOR_CALLBACK,
					long.class, double.class, double.class);
		}
		return cachedCursorCallback;
	}

	private static void invoke(Method callback, Object... arguments)
	{
		try
		{
			callback.invoke(Minecraft.getInstance().mouseHelper, arguments);
		} catch (IllegalAccessException e)
		{
			throw new IllegalStateException("Unable to reach the Minecraft mouse handler", e);
		} catch (InvocationTargetException e)
		{
			final Throwable cause = e.getCause();
			if (cause instanceof RuntimeException)
			{
				throw (RuntimeException) cause;
			}
			throw new IllegalStateException("The Minecraft mouse handler failed", e);
		}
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
