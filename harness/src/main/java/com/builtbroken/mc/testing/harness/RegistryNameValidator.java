package com.builtbroken.mc.testing.harness;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** Validates the full namespace:path form used by Minecraft registry names. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class RegistryNameValidator
{
	static boolean isValid(String key)
	{
		if (key == null || key.isEmpty())
		{
			return false;
		}
		final int separator = key.indexOf(':');
		if (separator != key.lastIndexOf(':') || separator == 0 || separator == key.length() - 1)
		{
			return false;
		}
		for (int index = 0; index < separator; index++)
		{
			if (!isNamespaceCharacter(key.charAt(index)))
			{
				return false;
			}
		}
		for (int index = separator + 1; index < key.length(); index++)
		{
			final char character = key.charAt(index);
			if (!isNamespaceCharacter(character) && character != '/')
			{
				return false;
			}
		}
		return true;
	}

	private static boolean isNamespaceCharacter(char character)
	{
		return (character >= 'a' && character <= 'z') || (character >= '0' && character <= '9') || character == '_'
				|| character == '-' || character == '.';
	}
}
