package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.MouseButtonAction;
import com.builtbroken.mc.testing.harness.thrift.MouseButtonResult;
import com.builtbroken.mc.testing.harness.thrift.MouseButtonTarget;
import com.builtbroken.mc.testing.harness.thrift.MousePosition;
import com.builtbroken.mc.testing.harness.thrift.MousePositionMismatch;
import com.builtbroken.mc.testing.harness.thrift.MouseTargetType;
import com.builtbroken.mc.testing.harness.thrift.ScreenBounds;
import com.builtbroken.mc.testing.harness.thrift.ScreenElement;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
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
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.BlockRayTraceResult;
import net.minecraft.util.math.EntityRayTraceResult;
import net.minecraft.util.math.RayTraceResult;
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
	/**
	 * Largest GUI-scaled distance, per axis, between expected and actual cursor.
	 */
	static final double POSITION_TOLERANCE = 1.0;

	/** SRG name of {@code MouseHelper.mouseButtonCallback(long, int, int, int)}. */
	private static final String BUTTON_CALLBACK = "func_198023_a";
	/** SRG name of {@code MouseHelper.cursorPosCallback(long, double, double)}. */
	private static final String CURSOR_CALLBACK = "func_198022_b";

	private static Method cachedButtonCallback;
	private static Method cachedCursorCallback;

	static MousePosition currentPosition()
	{
		return callOnClientThread(ClientMouseCheck::sampledPosition);
	}

	/** Reads the cursor without scheduling; only call it on the client thread. */
	@SuppressWarnings("PMD.CloseResource") // The window is owned by the process-wide Minecraft client.
	private static MousePosition sampledPosition()
	{
		final MainWindow window = mainWindow();
		final MouseHelper mouse = Minecraft.getInstance().mouseHelper;
		return toGuiPosition(mouse.getMouseX(), mouse.getMouseY(), window.getWidth(), window.getHeight(),
				window.getScaledWidth(), window.getScaledHeight());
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
	 * Presses or releases a mouse button at the game's current cursor position. The
	 * position check, target snapshot and dispatch run in one client-thread task.
	 *
	 * @param button
	 *            GLFW button number, 0 to {@link #MAX_BUTTON}
	 * @param action
	 *            the transition to send
	 * @param expected
	 *            GUI-scaled position the cursor must be at for a press, or null
	 * @return the position sampled immediately before the transition
	 * @throws MousePositionMismatch
	 *             if a press was refused because the cursor was elsewhere
	 */
	static MouseButtonResult sendButton(int button, MouseButtonAction action, MousePosition expected)
			throws MousePositionMismatch
	{
		validateButton(button);
		return onClientThread(() -> performTransition(new ClientSurface(), button, action, expected));
	}

	/**
	 * Presses and then releases a mouse button at the game's current cursor
	 * position, in one client-thread task.
	 *
	 * @return the position sampled immediately before the press
	 * @throws MousePositionMismatch
	 *             if the press was refused because the cursor was elsewhere
	 */
	static MouseButtonResult click(int button, MousePosition expected) throws MousePositionMismatch
	{
		validateButton(button);
		return onClientThread(() -> performClick(new ClientSurface(), button, expected));
	}

	/**
	 * What a button action needs from the client; the live implementation reads
	 * Minecraft, tests supply a fake. Methods run on the client thread.
	 */
	interface MouseSurface
	{
		/** @return the cursor in GUI-scaled coordinates */
		MousePosition position();

		/** @return true while gameplay has captured the cursor */
		boolean cursorGrabbed();

		/** @return what is under the cursor, or null when it cannot be identified */
		MouseButtonTarget target(MousePosition position, boolean cursorGrabbed);

		/** Delivers the button transition to Minecraft's mouse handling. */
		void dispatch(int button, boolean pressed);
	}

	static MouseButtonResult performTransition(MouseSurface surface, int button, MouseButtonAction action,
			MousePosition expected) throws MousePositionMismatch
	{
		validateButton(button);
		if (action == null)
		{
			throw new IllegalArgumentException("A mouse button action is required");
		}
		final boolean press = action == MouseButtonAction.PRESS;
		final MouseButtonResult result = press ? guardedPress(surface, expected) : sample(surface);
		surface.dispatch(button, press);
		return result;
	}

	static MouseButtonResult performClick(MouseSurface surface, int button, MousePosition expected)
			throws MousePositionMismatch
	{
		validateButton(button);
		final MouseButtonResult result = guardedPress(surface, expected);
		pressAndRelease(surface, button);
		return result;
	}

	/**
	 * Releases after the press even if the press failed; the press failure is the
	 * one reported.
	 */
	private static void pressAndRelease(MouseSurface surface, int button)
	{
		try
		{
			surface.dispatch(button, true);
		} catch (RuntimeException pressFailure)
		{
			releaseAfterFailure(surface, button, pressFailure);
			throw pressFailure;
		}
		surface.dispatch(button, false);
	}

	private static void releaseAfterFailure(MouseSurface surface, int button, RuntimeException pressFailure)
	{
		try
		{
			surface.dispatch(button, false);
		} catch (RuntimeException releaseFailure)
		{
			pressFailure.addSuppressed(releaseFailure);
		}
	}

	private static MouseButtonResult sample(MouseSurface surface)
	{
		return new MouseButtonResult().setPosition(surface.position()).setCursorGrabbed(surface.cursorGrabbed());
	}

	/**
	 * Samples the cursor, checks it against the expectation, and snapshots the
	 * target.
	 */
	private static MouseButtonResult guardedPress(MouseSurface surface, MousePosition expected)
			throws MousePositionMismatch
	{
		final MouseButtonResult result = sample(surface);
		checkExpected(result.getPosition(), expected, result.isCursorGrabbed());
		final MouseButtonTarget target = surface.target(result.getPosition(), result.isCursorGrabbed());
		if (target != null)
		{
			result.setTarget(target);
		}
		return result;
	}

	/**
	 * @throws MousePositionMismatch
	 *             if an expectation was given and the cursor is not within
	 *             {@link #POSITION_TOLERANCE} of it, or the cursor is grabbed so no
	 *             expectation can be honoured
	 */
	static void checkExpected(MousePosition actual, MousePosition expected, boolean cursorGrabbed)
			throws MousePositionMismatch
	{
		if (expected == null)
		{
			return;
		}
		if (!Double.isFinite(expected.getX()) || !Double.isFinite(expected.getY()))
		{
			throw new IllegalArgumentException("Expected mouse coordinates must be finite numbers");
		}
		if (cursorGrabbed || !withinTolerance(actual, expected))
		{
			throw new MousePositionMismatch().setExpected(expected).setActual(actual).setCursorGrabbed(cursorGrabbed);
		}
	}

	static boolean withinTolerance(MousePosition actual, MousePosition expected)
	{
		return Math.abs(actual.getX() - expected.getX()) <= POSITION_TOLERANCE
				&& Math.abs(actual.getY() - expected.getY()) <= POSITION_TOLERANCE;
	}

	/**
	 * @param elements
	 *            active-screen elements in draw order
	 * @return the visible widget drawn last that contains the position, or null
	 */
	static MouseButtonTarget screenTarget(List<ScreenElement> elements, MousePosition position)
	{
		for (int index = elements.size() - 1; index >= 0; index--)
		{
			final ScreenElement element = elements.get(index);
			if (element.isVisible() && element.isSetBounds() && contains(element.getBounds(), position))
			{
				return new MouseButtonTarget().setType(MouseTargetType.SCREEN_ELEMENT)
						.setIdentifier(element.getClassName());
			}
		}
		return null;
	}

	private static boolean contains(ScreenBounds bounds, MousePosition position)
	{
		return position.getX() >= bounds.getStartX() && position.getX() < bounds.getEndX()
				&& position.getY() >= bounds.getStartY() && position.getY() < bounds.getEndY();
	}

	/** Live Minecraft access for button actions; only use on the client thread. */
	@SuppressWarnings("PMD.CloseResource") // Minecraft is a process-wide client singleton managed by Forge.
	private static final class ClientSurface implements MouseSurface
	{
		@Override
		public MousePosition position()
		{
			return sampledPosition();
		}

		@Override
		public boolean cursorGrabbed()
		{
			return Minecraft.getInstance().mouseHelper.isMouseGrabbed();
		}

		@Override
		public MouseButtonTarget target(MousePosition position, boolean cursorGrabbed)
		{
			final Minecraft minecraft = Minecraft.getInstance();
			if (minecraft.currentScreen == null)
			{
				return worldTarget(minecraft);
			}
			return cursorGrabbed
					? null
					: screenTarget(ClientLoadCheck.screenUIItems(minecraft.currentScreen.children()), position);
		}

		@Override
		public void dispatch(int button, boolean pressed)
		{
			ClientMouseCheck.dispatch(button, pressed);
		}
	}

	private static MouseButtonTarget worldTarget(Minecraft minecraft)
	{
		final RayTraceResult hit = minecraft.objectMouseOver;
		if (hit == null || minecraft.world == null)
		{
			return null;
		}
		if (hit.getType() == RayTraceResult.Type.BLOCK)
		{
			final BlockPos pos = ((BlockRayTraceResult) hit).getPos();
			final ResourceLocation name = minecraft.world.getBlockState(pos).getBlock().getRegistryName();
			return name == null
					? null
					: new MouseButtonTarget().setType(MouseTargetType.BLOCK).setIdentifier(name.toString())
							.setBlockX(pos.getX()).setBlockY(pos.getY()).setBlockZ(pos.getZ());
		}
		if (hit.getType() == RayTraceResult.Type.ENTITY)
		{
			final Entity entity = ((EntityRayTraceResult) hit).getEntity();
			final ResourceLocation name = entity.getType().getRegistryName();
			return name == null
					? null
					: new MouseButtonTarget().setType(MouseTargetType.ENTITY).setIdentifier(name.toString());
		}
		return null;
	}

	/**
	 * Carries a position mismatch out of the client-thread task, which cannot throw
	 * checked exceptions.
	 */
	private static final class MismatchSignal extends RuntimeException
	{
		private static final long serialVersionUID = 1L;
		private final transient MousePositionMismatch mismatch;

		MismatchSignal(MousePositionMismatch mismatch)
		{
			super(mismatch);
			this.mismatch = mismatch;
		}
	}

	@FunctionalInterface
	private interface ButtonTask
	{
		MouseButtonResult run() throws MousePositionMismatch;
	}

	private static MouseButtonResult onClientThread(ButtonTask task) throws MousePositionMismatch
	{
		try
		{
			return callOnClientThread(() ->
			{
				try
				{
					return task.run();
				} catch (MousePositionMismatch e)
				{
					throw new MismatchSignal(e);
				}
			});
		} catch (MismatchSignal signal)
		{
			throw signal.mismatch;
		}
	}

	static void validateButton(int button)
	{
		if (button < 0 || button > MAX_BUTTON)
		{
			throw new IllegalArgumentException("Mouse button must be between 0 and " + MAX_BUTTON);
		}
	}

	private static void dispatch(int button, boolean pressed)
	{
		invoke(buttonCallback(), mainWindow().getHandle(), button, pressed ? GLFW.GLFW_PRESS : GLFW.GLFW_RELEASE, 0);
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
	static <T> T callOnClientThread(Supplier<T> operation)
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
			throw new IllegalStateException("Interrupted while waiting for the Minecraft client thread", e);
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
			throw new IllegalStateException("Unable to run the operation on the Minecraft client thread", e);
		} catch (TimeoutException e)
		{
			throw new IllegalStateException("Timed out waiting for the Minecraft client thread", e);
		}
	}
}
