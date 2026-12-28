package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.builtbroken.mc.testing.harness.thrift.KeyAction;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.lwjgl.glfw.GLFW;

@DisplayName("Client keyboard handling")
class ClientKeyboardCheckTest
{
	private static final int KEY_E = GLFW.GLFW_KEY_E;
	private static final int NO_MODIFIERS = 0;
	private static final String PRESS_FAILED = "press failed";
	private static final String RELEASE_FAILED = "release failed";

	private FakeSurface surface;

	@BeforeEach
	void setUp()
	{
		surface = new FakeSurface();
	}

	@Test
	@DisplayName("presses a key with its modifiers")
	void pressesKeyWithModifiers()
	{
		// Act
		ClientKeyboardCheck.performTransition(surface, KEY_E, KeyAction.PRESS, GLFW.GLFW_MOD_SHIFT);

		// Assert
		assertEquals(Arrays.asList(down(KEY_E, GLFW.GLFW_MOD_SHIFT)), surface.events,
				"The key and modifiers must reach Minecraft as a press");
	}

	@Test
	@DisplayName("releases a key with its modifiers")
	void releasesKeyWithModifiers()
	{
		// Act
		ClientKeyboardCheck.performTransition(surface, KEY_E, KeyAction.RELEASE, GLFW.GLFW_MOD_CONTROL);

		// Assert
		assertEquals(Arrays.asList(up(KEY_E, GLFW.GLFW_MOD_CONTROL)), surface.events,
				"The key and modifiers must reach Minecraft as a release");
	}

	@Test
	@DisplayName("accepts every modifier bit together")
	void acceptsEveryModifierBit()
	{
		// Act
		ClientKeyboardCheck.performTransition(surface, KEY_E, KeyAction.PRESS, ClientKeyboardCheck.MODIFIER_MASK);

		// Assert
		assertEquals(1, surface.events.size(), "A press with all GLFW modifier bits set must be sent");
	}

	@Test
	@DisplayName("accepts the highest GLFW key code")
	void acceptsHighestKey()
	{
		// Act
		ClientKeyboardCheck.performTransition(surface, GLFW.GLFW_KEY_LAST, KeyAction.PRESS, NO_MODIFIERS);

		// Assert
		assertEquals(1, surface.events.size(), "The last GLFW key is a supported key");
	}

	@Test
	@DisplayName("rejects a missing action")
	void rejectsMissingAction()
	{
		assertThrows(IllegalArgumentException.class,
				() -> ClientKeyboardCheck.performTransition(surface, KEY_E, null, NO_MODIFIERS),
				"A key transition needs an action");
	}

	@ParameterizedTest(name = "key {0}")
	@ValueSource(ints =
	{-1, GLFW.GLFW_KEY_LAST + 1, Integer.MIN_VALUE, Integer.MAX_VALUE})
	@DisplayName("rejects a key outside the GLFW key range")
	void rejectsKeyOutsideRange(int key)
	{
		assertThrows(IllegalArgumentException.class,
				() -> ClientKeyboardCheck.performTransition(surface, key, KeyAction.PRESS, NO_MODIFIERS),
				"A key outside the GLFW range must be refused");
	}

	@ParameterizedTest(name = "modifiers {0}")
	@ValueSource(ints =
	{-1, 64, 128, Integer.MAX_VALUE})
	@DisplayName("rejects modifier bits outside the GLFW modifier mask")
	void rejectsModifiersOutsideMask(int modifiers)
	{
		assertThrows(IllegalArgumentException.class,
				() -> ClientKeyboardCheck.performTransition(surface, KEY_E, KeyAction.PRESS, modifiers),
				"Unknown modifier bits must be refused");
	}

	@Test
	@DisplayName("sends nothing for a rejected key")
	void sendsNothingForRejectedKey()
	{
		// Act
		thrownBy(IllegalArgumentException.class,
				() -> ClientKeyboardCheck.performTransition(surface, -1, KeyAction.PRESS, NO_MODIFIERS),
				"A rejected key must be refused");

		// Assert
		assertTrue(surface.events.isEmpty(), "A rejected key must never reach Minecraft");
	}

	@Test
	@DisplayName("clicks as a press followed by a release")
	void clickPressesThenReleases()
	{
		// Act
		ClientKeyboardCheck.performClick(surface, KEY_E, GLFW.GLFW_MOD_ALT);

		// Assert
		assertEquals(Arrays.asList(down(KEY_E, GLFW.GLFW_MOD_ALT), up(KEY_E, GLFW.GLFW_MOD_ALT)), surface.events,
				"A click must be a press then a release with the same modifiers");
	}

	@Test
	@DisplayName("sends nothing for a click with a rejected key")
	void clickSendsNothingForRejectedKey()
	{
		// Act
		thrownBy(IllegalArgumentException.class,
				() -> ClientKeyboardCheck.performClick(surface, GLFW.GLFW_KEY_LAST + 1, NO_MODIFIERS),
				"A rejected key must be refused");

		// Assert
		assertTrue(surface.events.isEmpty(), "A refused click must neither press nor release");
	}

	@Test
	@DisplayName("releases after a press that failed")
	void clickReleasesAfterPressFailure()
	{
		// Arrange
		surface.pressFailure = new IllegalStateException(PRESS_FAILED);

		// Act
		thrownBy(IllegalStateException.class, () -> ClientKeyboardCheck.performClick(surface, KEY_E, NO_MODIFIERS),
				"The press failure must be reported");

		// Assert
		assertEquals(Arrays.asList(up(KEY_E, NO_MODIFIERS)), surface.events,
				"The release must be attempted even if the press failed, so no key stays held");
	}

	@Test
	@DisplayName("reports the press failure when it is the only one")
	void clickReportsPressFailure()
	{
		// Arrange
		surface.pressFailure = new IllegalStateException(PRESS_FAILED);

		// Act
		final IllegalStateException thrown = thrownBy(IllegalStateException.class,
				() -> ClientKeyboardCheck.performClick(surface, KEY_E, NO_MODIFIERS), "The click must fail");

		// Assert
		assertSame(surface.pressFailure, thrown, "The original press failure must be reported");
	}

	@Test
	@DisplayName("keeps a failed release as suppressed on the press failure")
	void clickSuppressesReleaseFailure()
	{
		// Arrange
		surface.pressFailure = new IllegalStateException(PRESS_FAILED);
		surface.releaseFailure = new IllegalStateException(RELEASE_FAILED);

		// Act
		final IllegalStateException thrown = thrownBy(IllegalStateException.class,
				() -> ClientKeyboardCheck.performClick(surface, KEY_E, NO_MODIFIERS), "The click must fail");

		// Assert
		assertEquals(Arrays.asList(surface.releaseFailure), Arrays.asList(thrown.getSuppressed()),
				"A release failure must not mask the press failure");
	}

	@Test
	@DisplayName("reports a release failure after a successful press")
	void clickReportsReleaseFailure()
	{
		// Arrange
		surface.releaseFailure = new IllegalStateException(RELEASE_FAILED);

		// Act
		final IllegalStateException thrown = thrownBy(IllegalStateException.class,
				() -> ClientKeyboardCheck.performClick(surface, KEY_E, NO_MODIFIERS), "The click must fail");

		// Assert
		assertSame(surface.releaseFailure, thrown, "A failed release must not be hidden");
	}

	@Test
	@DisplayName("types each character of the text in order")
	void typesCharactersInOrder()
	{
		// Act
		ClientKeyboardCheck.performType(surface, "Hi!");

		// Assert
		assertEquals(Arrays.asList(typed('H'), typed('i'), typed('!')), surface.events,
				"Every character must be sent once, in order");
	}

	@Test
	@DisplayName("types a character outside the basic plane as one code point")
	void typesSupplementaryCharacterAsOneCodePoint()
	{
		// Arrange
		final int grinningFace = 0x1F600;
		final String text = new String(Character.toChars(grinningFace));

		// Act
		ClientKeyboardCheck.performType(surface, text);

		// Assert
		assertEquals(Arrays.asList(typed(grinningFace)), surface.events,
				"A surrogate pair must be sent as a single code point");
	}

	@Test
	@DisplayName("types text without pressing any key")
	void typingPressesNoKeys()
	{
		// Act
		ClientKeyboardCheck.performType(surface, "a");

		// Assert
		assertEquals(Arrays.asList(typed('a')), surface.events, "Typing text must only send characters");
	}

	@ParameterizedTest(name = "text \"{0}\"")
	@ValueSource(strings =
	{""})
	@DisplayName("rejects empty text")
	void rejectsEmptyText(String text)
	{
		assertThrows(IllegalArgumentException.class, () -> ClientKeyboardCheck.performType(surface, text),
				"Empty text has nothing to type");
	}

	@Test
	@DisplayName("rejects missing text")
	void rejectsMissingText()
	{
		assertThrows(IllegalArgumentException.class, () -> ClientKeyboardCheck.performType(surface, null),
				"Missing text must be refused");
	}

	@Test
	@DisplayName("rejects text with an unpaired surrogate before typing anything")
	void rejectsUnpairedSurrogateBeforeTyping()
	{
		// Act
		thrownBy(IllegalArgumentException.class, () -> ClientKeyboardCheck.performType(surface, "ab\uD800"),
				"An unpaired surrogate is not a valid character");

		// Assert
		assertTrue(surface.events.isEmpty(), "Invalid text must be refused as a whole, with nothing typed");
	}

	private static <T extends Throwable> T thrownBy(Class<T> type, Executable call, String message)
	{
		return assertThrows(type, call, message);
	}

	private static String down(int key, int modifiers)
	{
		return key + ":down:" + modifiers;
	}

	private static String up(int key, int modifiers)
	{
		return key + ":up:" + modifiers;
	}

	private static String typed(int codePoint)
	{
		return "char:" + codePoint;
	}

	private static class FakeSurface implements ClientKeyboardCheck.KeySurface
	{
		private final List<String> events = new ArrayList<>();
		private RuntimeException pressFailure;
		private RuntimeException releaseFailure;

		@Override
		public void dispatchKey(int key, boolean pressed, int modifiers)
		{
			final RuntimeException failure = pressed ? pressFailure : releaseFailure;
			if (failure != null)
			{
				throw failure;
			}
			events.add(pressed ? down(key, modifiers) : up(key, modifiers));
		}

		@Override
		public void dispatchCharacter(int codePoint)
		{
			events.add(typed(codePoint));
		}
	}
}
