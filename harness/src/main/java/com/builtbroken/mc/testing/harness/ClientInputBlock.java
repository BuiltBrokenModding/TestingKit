package com.builtbroken.mc.testing.harness;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MainWindow;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWNativeWin32;

/**
 * Stops the client from receiving mouse and keyboard input from the operating
 * system, so a person using the machine cannot disturb a running test. Harness
 * input is unaffected because it is delivered straight to Minecraft's own
 * handlers rather than through GLFW.
 * <p>
 * Two layers are used. The GLFW input callbacks are removed on every platform,
 * which drops key, character, cursor, button and scroll events. Minecraft also
 * polls a few keys (such as Shift and Control) directly from GLFW, which
 * callbacks cannot stop, so on Windows the game window is also disabled, which
 * makes the system stop sending it input at all.
 * <p>
 * Neither layer stops the game capturing the cursor itself; the
 * {@code coremods/cursor_capture.js} coremod does that for the same property.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ClientInputBlock
{
	/** System property that turns blocking on when set to {@code true}. */
	static final String BLOCK_PROPERTY = "testkit.harness.block.os.input";

	private static final Logger LOGGER = LogManager.getLogger(ClientInputBlock.class);
	private static final WindowTracker TRACKER = new WindowTracker();

	static boolean isRequested()
	{
		return isRequested(System.getProperty(BLOCK_PROPERTY));
	}

	static boolean isRequested(String setting)
	{
		return setting != null && "true".equalsIgnoreCase(setting.trim());
	}

	/**
	 * Blocks OS input for the current game window. Safe to call every tick: a
	 * window is only blocked once. Must run on the client thread.
	 */
	@SuppressWarnings("PMD.CloseResource") // Minecraft is a process-wide client singleton managed by Forge.
	static void apply()
	{
		final MainWindow window = Minecraft.getInstance().mainWindow;
		if (window == null || window.getHandle() == 0 || !TRACKER.shouldBlock(window.getHandle()))
		{
			return;
		}
		final long handle = window.getHandle();
		GLFW.glfwSetCursorPosCallback(handle, null);
		GLFW.glfwSetMouseButtonCallback(handle, null);
		GLFW.glfwSetScrollCallback(handle, null);
		GLFW.glfwSetKeyCallback(handle, null);
		GLFW.glfwSetCharModsCallback(handle, null);
		if (isWindows())
		{
			disableWindowsWindow(handle);
		}
		LOGGER.info("Blocked operating system mouse and keyboard input for the game window");
	}

	private static boolean isWindows()
	{
		return System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("windows");
	}

	private static void disableWindowsWindow(long handle)
	{
		try
		{
			final long nativeWindow = GLFWNativeWin32.glfwGetWin32Window(handle);
			if (nativeWindow != 0)
			{
				Native.loadLibrary("user32", User32.class).EnableWindow(new Pointer(nativeWindow), false);
			}
		} catch (LinkageError | RuntimeException e)
		{
			LOGGER.warn("Unable to disable the game window; polled keys such as Shift can still come from the OS", e);
		}
	}

	/** The part of user32 that is needed to stop a window receiving input. */
	private interface User32 extends Library
	{
		boolean EnableWindow(Pointer window, boolean enable);
	}

	/** Remembers which window handle has already been blocked. */
	static final class WindowTracker
	{
		private long blockedHandle;

		/**
		 * @param handle
		 *            current GLFW window handle
		 * @return true the first time a handle is seen, false when it is repeated
		 */
		boolean shouldBlock(long handle)
		{
			if (handle == blockedHandle)
			{
				return false;
			}
			blockedHandle = handle;
			return true;
		}
	}
}
