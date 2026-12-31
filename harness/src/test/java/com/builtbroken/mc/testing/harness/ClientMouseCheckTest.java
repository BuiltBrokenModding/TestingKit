package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.builtbroken.mc.testing.harness.thrift.MouseButtonAction;
import com.builtbroken.mc.testing.harness.thrift.MousePosition;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

@DisplayName("Client mouse position conversion")
class ClientMouseCheckTest
{
	@Test
	@DisplayName("maps GLFW coordinates into GUI-scaled coordinates")
	void mapsWindowCoordinatesToGuiCoordinates()
	{
		// Act
		final MousePosition position = ClientMouseCheck.toGuiPosition(320, 180, 1280, 720, 640, 360);

		// Assert
		assertEquals(new MousePosition().setX(160).setY(90), position,
				"Cursor coordinates must use the same scaled space as screen elements");
	}

	@Test
	@DisplayName("maps GUI-scaled coordinates back into GLFW coordinates")
	void mapsGuiCoordinatesToWindowCoordinates()
	{
		// Act
		final double x = ClientMouseCheck.toWindowCoordinate(160, 1280, 640);
		final double y = ClientMouseCheck.toWindowCoordinate(90, 720, 360);

		// Assert
		assertEquals(new MousePosition().setX(320).setY(180), new MousePosition().setX(x).setY(y),
				"Mouse coordinates must be mapped back to the window coordinate space");
	}

	@Test
	@DisplayName("rejects positions outside the scaled window")
	void rejectsOutOfBoundsWindowCoordinates()
	{
		assertRefused(harnessConstants.ERROR_REQUEST_INVALID, () -> ClientMouseCheck.toWindowCoordinate(-1, 1280, 640),
				"A cursor position before the window must not move the OS cursor outside the game");
	}

	@Test
	@DisplayName("rejects positions beyond the scaled window")
	void rejectsCoordinatesBeyondTheWindow()
	{
		assertRefused(harnessConstants.ERROR_REQUEST_INVALID, () -> ClientMouseCheck.toWindowCoordinate(641, 1280, 640),
				"A cursor position after the window must not move the OS cursor outside the game");
	}

	@Test
	@DisplayName("rejects a negative mouse button")
	void rejectsNegativeButton()
	{
		assertButtonRefused("-1", () -> ClientMouseCheck.sendButton(-1, MouseButtonAction.PRESS, null),
				"A negative button must be rejected before accessing Minecraft");
	}

	@Test
	@DisplayName("rejects a mouse button beyond the GLFW range")
	void rejectsButtonBeyondGlfwRange()
	{
		assertButtonRefused("8", () -> ClientMouseCheck.sendButton(8, MouseButtonAction.PRESS, null),
				"GLFW defines buttons 0 to 7, so a larger button must be rejected");
	}

	@Test
	@DisplayName("rejects an unsupported button for a click")
	void rejectsInvalidClickButton()
	{
		assertButtonRefused("8", () -> ClientMouseCheck.click(8, null),
				"A click must validate its button before accessing Minecraft");
	}

	@Test
	@DisplayName("rejects non-finite cursor positions")
	void rejectsNonFiniteCoordinates()
	{
		assertRefused(harnessConstants.ERROR_REQUEST_INVALID, () -> ClientMouseCheck.setPosition(Double.NaN, 0),
				"A non-finite cursor position must be rejected before accessing Minecraft");
	}

	@Test
	@DisplayName("accepts fractional scroll offsets")
	void acceptsFractionalScrollOffsets()
	{
		assertDoesNotThrow(() -> ClientMouseCheck.validateScroll(-0.25, 1.5),
				"Finite fractional offsets must be accepted");
	}

	@Test
	@DisplayName("rejects a non-finite horizontal scroll offset")
	void rejectsNonFiniteHorizontalScrollOffset()
	{
		assertScrollRefused("NaN", "0.0", () -> ClientMouseCheck.validateScroll(Double.NaN, 0),
				"A non-finite horizontal scroll offset must be rejected before accessing Minecraft");
	}

	@Test
	@DisplayName("rejects a non-finite vertical scroll offset")
	void rejectsNonFiniteVerticalScrollOffset()
	{
		assertScrollRefused("0.0", "Infinity", () -> ClientMouseCheck.validateScroll(0, Double.POSITIVE_INFINITY),
				"A non-finite vertical scroll offset must be rejected before accessing Minecraft");
	}

	private static HarnessRefusal assertRefused(String key, Executable call, String message)
	{
		final HarnessRefusal refusal = assertThrows(HarnessRefusal.class, call, message);
		assertEquals(key, refusal.getError().getKey(), message);
		return refusal;
	}

	private static void assertButtonRefused(String button, Executable call, String message)
	{
		final HarnessRefusal refusal = assertRefused(harnessConstants.ERROR_INPUT_INVALID_BUTTON, call, message);
		assertEquals(Collections.singletonMap("button", button), refusal.getError().getDetails(), message);
	}

	private static void assertScrollRefused(String horizontal, String vertical, Executable call, String message)
	{
		final HarnessRefusal refusal = assertRefused(harnessConstants.ERROR_INPUT_INVALID_SCROLL, call, message);
		final Map<String, String> details = new HashMap<>();
		details.put("horizontal", horizontal);
		details.put("vertical", vertical);
		assertEquals(details, refusal.getError().getDetails(), message);
	}
}
