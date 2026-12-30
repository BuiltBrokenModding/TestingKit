package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import net.minecraft.client.KeyboardListener;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Keyboard access transformer")
class KeyboardAccessTransformerTest
{
	@Test
	@DisplayName("exposes the character callback for direct harness calls")
	void exposesCharacterCallback()
	{
		// Assert
		assertTrue(Modifier.isPublic(characterCallback().getModifiers()),
				"The harness access transformer must expose Minecraft's character callback");
	}

	private static Method characterCallback()
	{
		try
		{
			return KeyboardListener.class.getDeclaredMethod("onCharEvent", long.class, int.class, int.class);
		} catch (NoSuchMethodException e)
		{
			throw new AssertionError("Minecraft's character callback must be present", e);
		}
	}
}
