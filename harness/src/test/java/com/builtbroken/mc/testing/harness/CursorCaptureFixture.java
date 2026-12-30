package com.builtbroken.mc.testing.harness;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Stands in for Minecraft's {@code InputMappings}: the method has the same
 * signature as the one that moves and locks the OS cursor, and only counts its
 * calls.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CursorCaptureFixture
{
	private static int callCount;

	public static void setCursorPosAndMode(long window, int mode, double x, double y)
	{
		callCount++;
	}

	public static int calls()
	{
		return callCount;
	}
}
