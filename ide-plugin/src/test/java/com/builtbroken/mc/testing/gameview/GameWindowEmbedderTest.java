package com.builtbroken.mc.testing.gameview;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
@DisplayName("GameWindowEmbedder")
class GameWindowEmbedderTest
{

	private static final long FRAME = 1;
	private static final long HOST = 2;
	private static final long GAME = 3;
	private static final long ORIGINAL_STYLE = 0x14CF0000L;
	private static final long CHILD_STYLE = 0x54000000L;

	private final FakeWindowSystem windows = new FakeWindowSystem();
	private final GameWindowEmbedder embedder = new GameWindowEmbedder(windows);
	private FakeWindow host;
	private FakeWindow game;

	@BeforeEach
	void setUp()
	{
		windows.add(FRAME, "SunAwtFrame", "IDE");
		host = windows.add(HOST, "SunAwtCanvas", "");
		host.parent = FRAME;
		host.width = 800;
		host.height = 600;
		game = windows.add(GAME, "GLFW30", "Minecraft 1.14.4");
		game.style = ORIGINAL_STYLE;
	}

	@Test
	@DisplayName("turns the game into a borderless child that fills the host")
	void attachMakesBorderlessChild()
	{
		// Act - attach the game
		embedder.attach(GAME, HOST);

		// Assert - child of the host, undecorated, host sized
		assertAll(() -> assertEquals(HOST, game.parent), () -> assertEquals(CHILD_STYLE, game.style),
				() -> assertEquals(800, game.width), () -> assertEquals(600, game.height));
	}

	@Test
	@DisplayName("hides the game outside the host when parked")
	void parkDetachesAndHides()
	{
		// Arrange - an embedded game
		embedder.attach(GAME, HOST);

		// Act - the view is hidden
		embedder.park();

		// Assert - the game no longer depends on the host
		assertAll(() -> assertEquals(0, game.parent), () -> assertEquals(false, game.shown));
	}

	@Test
	@DisplayName("waits hidden when attached while there is no host")
	void attachWithoutHostParksUntilResumed()
	{
		// Act - attach while hidden, then show the view
		embedder.attach(GAME, 0);
		embedder.resume(HOST);

		// Assert - embedded and visible
		assertAll(() -> assertEquals(HOST, game.parent), () -> assertTrue(game.shown));
	}

	@Test
	@DisplayName("restores a normal visible window on release")
	void releaseRestoresWindow()
	{
		// Arrange - a parked game
		embedder.attach(GAME, HOST);
		embedder.park();

		// Act - give the window back
		embedder.release();

		// Assert - original style, top level, visible, forgotten
		assertAll(() -> assertEquals(ORIGINAL_STYLE, game.style), () -> assertEquals(0, game.parent),
				() -> assertTrue(game.shown), () -> assertEquals(0, embedder.window()));
	}

	@Test
	@DisplayName("docks a popped out game again")
	void dockRestoresPoppedOutGame()
	{
		// Arrange - an embedded game that was popped out
		embedder.attach(GAME, HOST);
		embedder.popOut();

		// Act - dock it again
		embedder.dock(HOST);

		// Assert - embedded as before, with nothing left to dock
		assertAll(() -> assertEquals(HOST, game.parent), () -> assertEquals(CHILD_STYLE, game.style),
				() -> assertFalse(embedder.canDock()));
	}

	@Test
	@DisplayName("can not dock a popped out game that was closed")
	void cannotDockClosedGame()
	{
		// Arrange - a popped out game that then exits
		embedder.attach(GAME, HOST);
		embedder.popOut();
		windows.all.remove(GAME);

		// Assert - there is nothing to dock
		assertFalse(embedder.canDock());
	}

	@Test
	@DisplayName("asks an embedded game to close only once")
	void requestCloseAsksOnce()
	{
		// Arrange - an embedded game
		embedder.attach(GAME, HOST);

		// Act and assert - a repeated request is refused, so the caller can force it
		assertAll(() -> assertTrue(embedder.requestClose()), () -> assertFalse(embedder.requestClose()),
				() -> assertEquals(1, game.closeRequests));
	}

	@Test
	@DisplayName("asks a popped out game to close")
	void requestCloseReachesPoppedOutGame()
	{
		// Arrange - a game that was popped out
		embedder.attach(GAME, HOST);
		embedder.popOut();

		// Act and assert
		assertAll(() -> assertTrue(embedder.requestClose()), () -> assertEquals(1, game.closeRequests));
	}

	@Test
	@DisplayName("can not ask a game to close when there is no game window")
	void requestCloseWithoutGame()
	{
		assertFalse(embedder.requestClose());
	}

	@Test
	@DisplayName("centres a fixed size that fits in the host")
	void fixedSizeIsCentred()
	{
		// Arrange - a host larger than the chosen size
		host.width = 1000;
		host.height = 600;
		embedder.attach(GAME, HOST);

		// Act - choose a size
		embedder.setSize(ScreenSize.SIZE_854_480);

		// Assert - exact size, in the middle
		assertAll(() -> assertEquals(854, game.width), () -> assertEquals(480, game.height),
				() -> assertEquals(73, game.x), () -> assertEquals(60, game.y));
	}

	@Test
	@DisplayName("scrolls a fixed size larger than the host, no further than its edge")
	void largeSizeScrolls()
	{
		// Arrange - a size that does not fit
		embedder.setSize(ScreenSize.SIZE_1280_720);
		embedder.attach(GAME, HOST);

		// Act - scroll past the right edge
		embedder.scrollTo(9999, 50);

		// Assert - full size, shifted up and left
		assertAll(() -> assertEquals(1280, game.width), () -> assertEquals(720, game.height),
				() -> assertEquals(-480, game.x), () -> assertEquals(-50, game.y));
	}

	@Test
	@DisplayName("fills the host again when the size returns to auto")
	void autoSizeFillsHost()
	{
		// Arrange - a scrolled fixed size
		embedder.setSize(ScreenSize.SIZE_1280_720);
		embedder.attach(GAME, HOST);
		embedder.scrollTo(100, 50);

		// Act - back to auto
		embedder.setSize(ScreenSize.AUTO);

		// Assert - host sized at the top left
		assertAll(() -> assertEquals(800, game.width), () -> assertEquals(600, game.height),
				() -> assertEquals(0, game.x), () -> assertEquals(0, game.y));
	}

	@Test
	@DisplayName("keeps the fixed size, on screen, when popped out")
	void popOutKeepsSize()
	{
		// Arrange - a scrolled fixed size
		embedder.setSize(ScreenSize.SIZE_1280_720);
		embedder.attach(GAME, HOST);
		embedder.scrollTo(100, 50);

		// Act - pop out
		embedder.popOut();

		// Assert - not left at the scrolled position
		assertAll(() -> assertEquals(1280, game.width), () -> assertEquals(0, game.x), () -> assertEquals(0, game.y));
	}

	@Test
	@DisplayName("forgets a game window that was closed")
	void updateForgetsClosedWindow()
	{
		// Arrange - an embedded game that then exits
		embedder.attach(GAME, HOST);
		windows.all.remove(GAME);

		// Act - periodic update
		embedder.update();

		// Assert - nothing is embedded
		assertEquals(0, embedder.window());
	}

	@Test
	@DisplayName("gives the game keyboard focus when it is clicked")
	void clickInGameFocusesGame()
	{
		// Arrange - the cursor is over the embedded game
		embedder.attach(GAME, HOST);
		windows.underCursor = GAME;
		windows.pressed = true;

		// Act - periodic update
		embedder.update();

		// Assert - the game has focus
		assertEquals(GAME, windows.focused);
	}

	@Test
	@DisplayName("returns keyboard focus to the IDE when the IDE is clicked")
	void clickOutsideGameFocusesFrame()
	{
		// Arrange - the game has focus and the cursor is over the IDE
		embedder.attach(GAME, HOST);
		windows.focused = GAME;
		windows.underCursor = FRAME;
		windows.pressed = true;

		// Act - periodic update
		embedder.update();

		// Assert - the IDE frame has focus
		assertEquals(FRAME, windows.focused);
	}
}
