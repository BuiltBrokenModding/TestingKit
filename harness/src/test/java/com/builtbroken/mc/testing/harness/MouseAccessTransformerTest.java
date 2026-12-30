package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import net.minecraft.client.MouseHelper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Mouse access transformer")
class MouseAccessTransformerTest
{
	@Test
	@DisplayName("exposes the button callback for direct harness calls")
	void exposesButtonCallback()
	{
		// Assert
		assertTrue(Modifier.isPublic(buttonCallback().getModifiers()),
				"The harness access transformer must expose Minecraft's mouse button callback");
	}

	@Test
	@DisplayName("exposes the cursor callback for direct harness calls")
	void exposesCursorCallback()
	{
		// Assert
		assertTrue(Modifier.isPublic(cursorCallback().getModifiers()),
				"The harness access transformer must expose Minecraft's cursor position callback");
	}

	@Test
	@DisplayName("exposes the scroll callback for direct harness calls")
	void exposesScrollCallback()
	{
		// Assert
		assertTrue(Modifier.isPublic(scrollCallback().getModifiers()),
				"The harness access transformer must expose Minecraft's mouse scroll callback");
	}

	private static Method buttonCallback()
	{
		try
		{
			return MouseHelper.class.getDeclaredMethod("mouseButtonCallback", long.class, int.class, int.class,
					int.class);
		} catch (NoSuchMethodException e)
		{
			throw new AssertionError("Minecraft's mouse button callback must be present", e);
		}
	}

	private static Method cursorCallback()
	{
		try
		{
			return MouseHelper.class.getDeclaredMethod("cursorPosCallback", long.class, double.class, double.class);
		} catch (NoSuchMethodException e)
		{
			throw new AssertionError("Minecraft's cursor position callback must be present", e);
		}
	}

	private static Method scrollCallback()
	{
		try
		{
			return MouseHelper.class.getDeclaredMethod("scrollCallback", long.class, double.class, double.class);
		} catch (NoSuchMethodException e)
		{
			throw new AssertionError("Minecraft's mouse scroll callback must be present", e);
		}
	}
}
