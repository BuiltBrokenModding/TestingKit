package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.WindowFocusState;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.concurrent.CompletableFuture;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.client.MainWindow;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWWindowFocusCallback;

/**
 * Fakes the focus state of the Minecraft client window, so a window that is in
 * the background, or has its operating system input blocked, can still behave
 * as focused. Must only be referenced on the physical client (e.g. through
 * {@code DistExecutor}).
 * <p>
 * Minecraft only learns about focus from the GLFW window focus callback, which
 * calls {@code Minecraft.setGameFocused}. While focus is faked that callback is
 * detached and the flag is set directly, so nothing but this class changes it.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ClientWindowFocus
{
	private static final WindowFocusControl CONTROL = new WindowFocusControl(new LiveWindow());

	static WindowFocusState state()
	{
		return ClientMouseCheck.callOnClientThread(CONTROL::state);
	}

	static CompletableFuture<WindowFocusState> set(boolean focused)
	{
		return ClientMouseCheck.submitToClientThread(() -> CONTROL.set(focused));
	}

	static CompletableFuture<WindowFocusState> clear()
	{
		return ClientMouseCheck.submitToClientThread(CONTROL::clear);
	}

	/** The real Minecraft window; every method runs on the client thread. */
	private static final class LiveWindow implements WindowFocusControl.Window
	{
		private GLFWWindowFocusCallback detachedCallback;
		private long detachedHandle;

		@Override
		public boolean gameFocused()
		{
			return Minecraft.getInstance().isGameFocused();
		}

		@Override
		public void setGameFocused(boolean focused)
		{
			Minecraft.getInstance().setGameFocused(focused);
		}

		@Override
		public boolean osFocused()
		{
			return GLFW.glfwGetWindowAttrib(handle(), GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE;
		}

		@Override
		public void detachFocusEvents()
		{
			detachedHandle = handle();
			detachedCallback = GLFW.glfwSetWindowFocusCallback(detachedHandle, null);
		}

		@Override
		public void attachFocusEvents()
		{
			GLFW.glfwSetWindowFocusCallback(detachedHandle, detachedCallback);
		}

		@SuppressWarnings("PMD.CloseResource") // The window is owned by the process-wide Minecraft client.
		private static long handle()
		{
			final MainWindow window = Minecraft.getInstance().mainWindow;
			if (window == null || window.getHandle() == 0)
			{
				throw HarnessErrors.refusal(harnessConstants.ERROR_WINDOW_UNAVAILABLE);
			}
			return window.getHandle();
		}
	}
}
