package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.builtbroken.mc.testing.harness.thrift.MouseButtonAction;
import com.builtbroken.mc.testing.harness.thrift.MousePosition;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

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
		assertThrows(IllegalArgumentException.class, () -> ClientMouseCheck.toWindowCoordinate(-1, 1280, 640),
				"A cursor position before the window must not move the OS cursor outside the game");
	}

	@Test
	@DisplayName("rejects positions beyond the scaled window")
	void rejectsCoordinatesBeyondTheWindow()
	{
		assertThrows(IllegalArgumentException.class, () -> ClientMouseCheck.toWindowCoordinate(641, 1280, 640),
				"A cursor position after the window must not move the OS cursor outside the game");
	}

	@Test
	@DisplayName("rejects a negative mouse button")
	void rejectsNegativeButton()
	{
		assertThrows(IllegalArgumentException.class,
				() -> ClientMouseCheck.sendButton(-1, MouseButtonAction.PRESS, null),
				"A negative button must be rejected before accessing Minecraft");
	}

	@Test
	@DisplayName("rejects a mouse button beyond the GLFW range")
	void rejectsButtonBeyondGlfwRange()
	{
		assertThrows(IllegalArgumentException.class,
				() -> ClientMouseCheck.sendButton(8, MouseButtonAction.PRESS, null),
				"GLFW defines buttons 0 to 7, so a larger button must be rejected");
	}

	@Test
	@DisplayName("rejects an unsupported button for a click")
	void rejectsInvalidClickButton()
	{
		assertThrows(IllegalArgumentException.class, () -> ClientMouseCheck.click(8, null),
				"A click must validate its button before accessing Minecraft");
	}

	@Test
	@DisplayName("rejects non-finite cursor positions")
	void rejectsNonFiniteCoordinates()
	{
		assertThrows(IllegalArgumentException.class, () -> ClientMouseCheck.setPosition(Double.NaN, 0),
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
		assertThrows(IllegalArgumentException.class, () -> ClientMouseCheck.validateScroll(Double.NaN, 0),
				"A non-finite horizontal scroll offset must be rejected before accessing Minecraft");
	}

	@Test
	@DisplayName("rejects a non-finite vertical scroll offset")
	void rejectsNonFiniteVerticalScrollOffset()
	{
		assertThrows(IllegalArgumentException.class, () -> ClientMouseCheck.validateScroll(0, Double.POSITIVE_INFINITY),
				"A non-finite vertical scroll offset must be rejected before accessing Minecraft");
	}
}
