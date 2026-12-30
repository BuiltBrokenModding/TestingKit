package com.builtbroken.mc.testing.gameview;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
@DisplayName("GameCanvas")
class GameCanvasTest
{

	private static final long HOST = 2;
	private static final long GAME = 3;
	private static final int SIZE = 10;

	private final FakeWindowSystem windows = new FakeWindowSystem();
	private final GameWindowEmbedder embedder = new GameWindowEmbedder(windows);
	private final GameCanvas canvas = new GameCanvas(embedder);

	/** The colour of a pixel that was red before the canvas painted over it. */
	private Color paintOverRed(Consumer<Graphics> draw)
	{
		canvas.setSize(SIZE, SIZE);
		final BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
		final Graphics2D graphics = image.createGraphics();
		graphics.setColor(Color.RED);
		graphics.fillRect(0, 0, SIZE, SIZE);
		draw.accept(graphics);
		graphics.dispose();
		return new Color(image.getRGB(SIZE / 2, SIZE / 2));
	}

	@Test
	@DisplayName("clears left over pixels while it holds no game")
	void clearsWithoutGame()
	{
		assertEquals(Color.BLACK, paintOverRed(canvas::paint));
	}

	@Test
	@DisplayName("clears the area around a game smaller than itself")
	void clearsAroundSmallGame()
	{
		// Arrange - a game far smaller than a host that matches the canvas
		final FakeWindow host = windows.add(HOST, "SunAwtCanvas", "");
		host.width = 2000;
		host.height = 2000;
		windows.add(GAME, "GLFW30", "Minecraft 1.14.4");
		embedder.setSize(ScreenSize.SIZE_854_480);
		embedder.attach(GAME, HOST);

		// Act and assert - the pixel is outside the centred game
		assertEquals(Color.BLACK, paintOverRed(canvas::paint));
	}

	@Test
	@DisplayName("does not draw over an embedded game")
	void leavesGameAlone()
	{
		// Arrange - an embedded game
		windows.add(HOST, "SunAwtCanvas", "");
		windows.add(GAME, "GLFW30", "Minecraft 1.14.4");
		embedder.attach(GAME, HOST);

		// Act and assert - neither way of repainting draws anything
		assertEquals(Color.RED, paintOverRed(canvas::paint));
		assertEquals(Color.RED, paintOverRed(canvas::update));
	}
}
