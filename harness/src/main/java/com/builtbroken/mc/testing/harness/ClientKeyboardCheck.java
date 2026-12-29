package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.KeyAction;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.client.KeyboardListener;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import org.lwjgl.glfw.GLFW;

/**
 * Drives the client's keyboard. Input is delivered to Minecraft's own keyboard
 * listener, the same callbacks GLFW invokes for real input, so no operating
 * system keys are sent. Keyboard access runs on the client thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ClientKeyboardCheck
{
	/** Highest key code GLFW defines (GLFW_KEY_LAST). */
	static final int MAX_KEY = GLFW.GLFW_KEY_LAST;
	/** Every modifier bit GLFW defines, combined. */
	static final int MODIFIER_MASK = GLFW.GLFW_MOD_SHIFT | GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT
			| GLFW.GLFW_MOD_SUPER | GLFW.GLFW_MOD_CAPS_LOCK | GLFW.GLFW_MOD_NUM_LOCK;

	/**
	 * SRG name of {@code KeyboardListener.onKeyEvent(long, int, int, int, int)}.
	 */
	private static final String KEY_CALLBACK = "func_197961_a";
	/** SRG name of {@code KeyboardListener.onCharEvent(long, int, int)}. */
	private static final String CHAR_CALLBACK = "func_197963_a";
	/** The key callback's scancode; Minecraft looks key bindings up by key code. */
	private static final int NO_SCANCODE = 0;

	private static Method cachedKeyCallback;
	private static Method cachedCharCallback;

	/**
	 * Presses or releases a key.
	 *
	 * @param key
	 *            GLFW key code, 0 to {@link #MAX_KEY}
	 * @param action
	 *            the transition to send
	 * @param modifiers
	 *            GLFW modifier bits, within {@link #MODIFIER_MASK}
	 */
	static void sendKey(int key, KeyAction action, int modifiers)
	{
		validateKey(key, modifiers);
		ClientMouseCheck.callOnClientThread(() ->
		{
			performTransition(new ClientSurface(), key, action, modifiers);
			return null;
		});
	}

	/** Presses and then releases a key in one client-thread task. */
	static void click(int key, int modifiers)
	{
		validateKey(key, modifiers);
		ClientMouseCheck.callOnClientThread(() ->
		{
			performClick(new ClientSurface(), key, modifiers);
			return null;
		});
	}

	/**
	 * Types text, one code point at a time, in one client-thread task.
	 */
	static void type(String text)
	{
		validateText(text);
		ClientMouseCheck.callOnClientThread(() ->
		{
			performType(new ClientSurface(), text);
			return null;
		});
	}

	/**
	 * What keyboard input needs from the client; the live implementation drives
	 * Minecraft, tests supply a fake. Methods run on the client thread.
	 */
	interface KeySurface
	{
		/** Delivers a key transition to Minecraft's keyboard handling. */
		void dispatchKey(int key, boolean pressed, int modifiers);

		/** Delivers a typed character to Minecraft's keyboard handling. */
		void dispatchCharacter(int codePoint);
	}

	static void performTransition(KeySurface surface, int key, KeyAction action, int modifiers)
	{
		validateKey(key, modifiers);
		if (action == null)
		{
			throw new IllegalArgumentException("A key action is required");
		}
		surface.dispatchKey(key, action == KeyAction.PRESS, modifiers);
	}

	/**
	 * Releases after the press even if the press failed; the press failure is the
	 * one reported.
	 */
	static void performClick(KeySurface surface, int key, int modifiers)
	{
		validateKey(key, modifiers);
		try
		{
			surface.dispatchKey(key, true, modifiers);
		} catch (RuntimeException pressFailure)
		{
			releaseAfterFailure(surface, key, modifiers, pressFailure);
			throw pressFailure;
		}
		surface.dispatchKey(key, false, modifiers);
	}

	private static void releaseAfterFailure(KeySurface surface, int key, int modifiers, RuntimeException pressFailure)
	{
		try
		{
			surface.dispatchKey(key, false, modifiers);
		} catch (RuntimeException releaseFailure)
		{
			pressFailure.addSuppressed(releaseFailure);
		}
	}

	/** Validates all of the text first, so invalid text types nothing. */
	static void performType(KeySurface surface, String text)
	{
		validateText(text);
		text.codePoints().forEach(surface::dispatchCharacter);
	}

	static void validateKey(int key, int modifiers)
	{
		if (key < 0 || key > MAX_KEY)
		{
			throw new IllegalArgumentException("Key must be between 0 and " + MAX_KEY);
		}
		if (modifiers < 0 || (modifiers & ~MODIFIER_MASK) != 0)
		{
			throw new IllegalArgumentException("Modifiers must only use the GLFW modifier bits, 0 to " + MODIFIER_MASK);
		}
	}

	static void validateText(String text)
	{
		if (text == null || text.isEmpty())
		{
			throw new IllegalArgumentException("Text must not be empty");
		}
		if (text.codePoints().anyMatch(ClientKeyboardCheck::isSurrogate))
		{
			throw new IllegalArgumentException("Text must not contain an unpaired surrogate");
		}
	}

	/** A code point stays in the surrogate range only when it was not paired. */
	private static boolean isSurrogate(int codePoint)
	{
		return codePoint >= Character.MIN_SURROGATE && codePoint <= Character.MAX_SURROGATE;
	}

	/** Live Minecraft access for keyboard input; only use on the client thread. */
	private static final class ClientSurface implements KeySurface
	{
		@Override
		public void dispatchKey(int key, boolean pressed, int modifiers)
		{
			invoke(keyCallback(), windowHandle(), key, NO_SCANCODE, pressed ? GLFW.GLFW_PRESS : GLFW.GLFW_RELEASE,
					modifiers);
		}

		@Override
		public void dispatchCharacter(int codePoint)
		{
			invoke(charCallback(), windowHandle(), codePoint, 0);
		}
	}

	@SuppressWarnings("PMD.CloseResource") // Minecraft is a process-wide client singleton managed by Forge.
	private static long windowHandle()
	{
		final Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.mainWindow == null || minecraft.mainWindow.getHandle() == 0)
		{
			throw new IllegalStateException("The Minecraft window is not available");
		}
		return minecraft.mainWindow.getHandle();
	}

	private static Method keyCallback()
	{
		if (cachedKeyCallback == null)
		{
			cachedKeyCallback = ObfuscationReflectionHelper.findMethod(KeyboardListener.class, KEY_CALLBACK, long.class,
					int.class, int.class, int.class, int.class);
		}
		return cachedKeyCallback;
	}

	private static Method charCallback()
	{
		if (cachedCharCallback == null)
		{
			cachedCharCallback = ObfuscationReflectionHelper.findMethod(KeyboardListener.class, CHAR_CALLBACK,
					long.class, int.class, int.class);
		}
		return cachedCharCallback;
	}

	@SuppressWarnings("PMD.CloseResource") // Minecraft is a process-wide client singleton managed by Forge.
	private static void invoke(Method callback, Object... arguments)
	{
		try
		{
			callback.invoke(Minecraft.getInstance().keyboardListener, arguments);
		} catch (IllegalAccessException e)
		{
			throw new IllegalStateException("Unable to reach the Minecraft keyboard handler", e);
		} catch (InvocationTargetException e)
		{
			final Throwable cause = e.getCause();
			if (cause instanceof RuntimeException)
			{
				throw (RuntimeException) cause;
			}
			throw new IllegalStateException("The Minecraft keyboard handler failed", e);
		}
	}
}
