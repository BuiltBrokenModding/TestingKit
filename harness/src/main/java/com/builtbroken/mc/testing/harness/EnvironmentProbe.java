package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.BlockInfo;
import com.builtbroken.mc.testing.harness.thrift.BlockPosition;
import com.builtbroken.mc.testing.harness.thrift.BlockScanRequest;
import com.builtbroken.mc.testing.harness.thrift.BlockScanResult;
import com.builtbroken.mc.testing.harness.thrift.ContainerSlots;
import com.builtbroken.mc.testing.harness.thrift.EntityInfo;
import com.builtbroken.mc.testing.harness.thrift.InvalidContainerRequest;
import com.builtbroken.mc.testing.harness.thrift.InvalidWorldRequest;
import com.builtbroken.mc.testing.harness.thrift.KeyAction;
import com.builtbroken.mc.testing.harness.thrift.MouseButtonAction;
import com.builtbroken.mc.testing.harness.thrift.MouseButtonResult;
import com.builtbroken.mc.testing.harness.thrift.MousePosition;
import com.builtbroken.mc.testing.harness.thrift.MousePositionMismatch;
import com.builtbroken.mc.testing.harness.thrift.PlayerAim;
import com.builtbroken.mc.testing.harness.thrift.PlayerInfo;
import com.builtbroken.mc.testing.harness.thrift.RaytraceRequest;
import com.builtbroken.mc.testing.harness.thrift.RaytraceResult;
import com.builtbroken.mc.testing.harness.thrift.ScreenElement;
import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import com.builtbroken.mc.testing.harness.thrift.Vec3d;
import com.builtbroken.mc.testing.harness.thrift.WindowFocusState;
import com.builtbroken.mc.testing.harness.thrift.WorldReference;
import com.builtbroken.mc.testing.harness.thrift.WorldSnapshot;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * Reads the parts of the game state that come from Forge and Minecraft, so
 * harness calls can be tested without a running game.
 */
public interface EnvironmentProbe
{
	/**
	 * Probe for when no game is running; reports nothing. As no environment can be
	 * ruled out, every endpoint counts as usable.
	 */
	EnvironmentProbe NONE = new EnvironmentProbe()
	{
		@Override
		public Set<HarnessEnvironment> activeEnvironments()
		{
			return EnumSet.allOf(HarnessEnvironment.class);
		}

		@Override
		public String side()
		{
			return "UNKNOWN";
		}

		@Override
		public String currentScreen()
		{
			return "";
		}

		@Override
		public boolean loadingFailed()
		{
			return false;
		}

		@Override
		public int loadingWarnings()
		{
			return 0;
		}

		@Override
		public List<StartupMessage> startupMessages()
		{
			return Collections.emptyList();
		}
	};

	/**
	 * Evaluated on every call, because a client gains and loses its integrated
	 * server as worlds are opened and closed.
	 *
	 * @return the environments the game is running in right now
	 */
	Set<HarnessEnvironment> activeEnvironments();

	/**
	 * @return {@code CLIENT} or {@code DEDICATED_SERVER}
	 */
	String side();

	/**
	 * @return simple class name of the screen the client is showing, or an empty
	 *         string when there is none (or on a server)
	 */
	String currentScreen();

	/**
	 * @return the current physical client's player-world settings and game rules,
	 *         or an unloaded snapshot when no player world is available
	 */
	default WorldSnapshot currentPlayerWorld()
	{
		return new WorldSnapshot().setLoaded(false).setGameRules(Collections.emptyMap());
	}

	/**
	 * @param dimensionId
	 *            registry name of the server dimension to inspect
	 * @return the dimension's settings and game rules, or an unloaded snapshot when
	 *         it is unavailable
	 */
	default WorldSnapshot worldInfo(String dimensionId)
	{
		return new WorldSnapshot().setLoaded(false).setDimensionId(dimensionId).setGameRules(Collections.emptyMap());
	}

	/**
	 * @return all registered server dimensions, whether loaded or not
	 */
	default List<WorldReference> worlds()
	{
		return Collections.emptyList();
	}

	/**
	 * Sets a registered game rule on a loaded server dimension.
	 *
	 * @param dimensionId
	 *            registry name of the server dimension to change
	 * @param ruleName
	 *            name of a registered game rule
	 * @param value
	 *            value encoded as a string
	 * @return true when the rule accepted the value and it was applied
	 */
	default boolean setGameRule(String dimensionId, String ruleName, String value)
	{
		return false;
	}

	/**
	 * @param entity
	 *            UUID or player name read from the server, or null for the local
	 *            client player
	 * @return the entity's basic state
	 * @throws InvalidWorldRequest
	 *             if there is no such entity
	 */
	default EntityInfo entity(String entity) throws InvalidWorldRequest
	{
		throw new InvalidWorldRequest("No live game to read entities from");
	}

	/**
	 * @param player
	 *            UUID or name of a player on the server, or null for the local
	 *            client player
	 * @return the player's state
	 * @throws InvalidWorldRequest
	 *             if there is no such player
	 */
	default PlayerInfo player(String player) throws InvalidWorldRequest
	{
		throw new InvalidWorldRequest("No live game to read players from");
	}

	/**
	 * Moves a player within their current dimension through the server.
	 *
	 * @param position
	 *            finite position for the player's feet
	 * @param player
	 *            UUID or name of a player on the server, or null for the local
	 *            client player
	 * @return the player's state after the move
	 * @throws InvalidWorldRequest
	 *             if there is no such player
	 */
	default PlayerInfo teleportPlayer(Vec3d position, String player) throws InvalidWorldRequest
	{
		throw new InvalidWorldRequest("No live game to teleport players in");
	}

	/**
	 * @param player
	 *            UUID or name of a player on the server, or null for the local
	 *            client player
	 * @return where the player is looking
	 * @throws InvalidWorldRequest
	 *             if there is no such player
	 */
	default PlayerAim playerAim(String player) throws InvalidWorldRequest
	{
		throw new InvalidWorldRequest("No live game to read a player's aim from");
	}

	/**
	 * Turns a player's view and waits until the game has applied it.
	 *
	 * @param target
	 *            gives the angles to end on from the player's eye position
	 * @param durationTicks
	 *            ticks to turn over, or 0 to snap
	 * @param player
	 *            UUID or name of a player on the server, or null for the local
	 *            client player
	 * @return the player's aim after the turn
	 * @throws InvalidWorldRequest
	 *             if there is no such player or the turn was cancelled
	 */
	default PlayerAim turnPlayer(Function<Vec3d, AimAngles> target, int durationTicks, String player)
			throws InvalidWorldRequest
	{
		throw new InvalidWorldRequest("No live game to turn a player in");
	}

	/**
	 * @return the block at the position in the target world
	 * @throws InvalidWorldRequest
	 *             if the target has no loaded world
	 */
	default BlockInfo block(BlockPosition position, WorldTarget target) throws InvalidWorldRequest
	{
		throw new InvalidWorldRequest("No live game to read blocks from");
	}

	/**
	 * @param request
	 *            an area within the size limits
	 * @return the matching blocks in the target world
	 * @throws InvalidWorldRequest
	 *             if the target has no loaded world
	 */
	default BlockScanResult scanBlocks(BlockScanRequest request, WorldTarget target) throws InvalidWorldRequest
	{
		throw new InvalidWorldRequest("No live game to scan blocks in");
	}

	/**
	 * @param request
	 *            a request with valid angles and distance
	 * @param player
	 *            UUID or name of a player on the server, or null for the local
	 *            client player
	 * @return what the player's line of sight meets
	 * @throws InvalidWorldRequest
	 *             if there is no such player
	 */
	default RaytraceResult raytrace(RaytraceRequest request, String player) throws InvalidWorldRequest
	{
		throw new InvalidWorldRequest("No live game to trace in");
	}

	/**
	 * @return all inspectable UI items on the active screen, or an empty list when
	 *         there is no screen or the environment cannot inspect one
	 */
	default List<ScreenElement> currentScreenUIItems()
	{
		return Collections.emptyList();
	}

	/**
	 * @return every slot in the active client container screen's menu
	 * @throws InvalidContainerRequest
	 *             if no active container screen can be inspected
	 */
	default ContainerSlots currentContainerSlots() throws InvalidContainerRequest
	{
		throw new InvalidContainerRequest("No active client container screen is available");
	}

	/**
	 * @return the cursor position in Minecraft GUI-scaled screen coordinates
	 */
	default MousePosition currentMousePosition()
	{
		return new MousePosition().setX(0).setY(0);
	}

	/**
	 * Moves the game's cursor to Minecraft GUI-scaled screen coordinates without
	 * moving the operating system cursor. Probes without a live client ignore the
	 * request.
	 *
	 * @param x
	 *            horizontal coordinate
	 * @param y
	 *            vertical coordinate
	 */
	default void setMousePosition(double x, double y)
	{
		// No live client is available in the default probe.
	}

	/**
	 * Scrolls the game's mouse wheel without sending operating system input. Probes
	 * without a live client ignore the request.
	 *
	 * @param horizontal
	 *            horizontal GLFW scroll offset
	 * @param vertical
	 *            vertical GLFW scroll offset
	 */
	default void scrollMouseWheel(double horizontal, double vertical)
	{
		// No live client is available in the default probe.
	}

	/**
	 * Presses or releases a mouse button inside the game without sending operating
	 * system input. Probes without a live client ignore the request and report the
	 * current cursor position.
	 *
	 * @param button
	 *            GLFW button number
	 * @param action
	 *            the transition to send
	 * @param expected
	 *            GUI-scaled position the cursor must be at for a press, or null for
	 *            no check
	 * @return the position sampled before the transition and the observed target
	 * @throws MousePositionMismatch
	 *             if a press was refused because the cursor was elsewhere
	 * @throws IllegalArgumentException
	 *             if the button is not supported
	 */
	default MouseButtonResult sendMouseButtonEvent(int button, MouseButtonAction action, MousePosition expected)
			throws MousePositionMismatch
	{
		return new MouseButtonResult().setPosition(currentMousePosition());
	}

	/**
	 * Presses and releases a mouse button inside the game without sending operating
	 * system input. Probes without a live client ignore the request and report the
	 * current cursor position.
	 *
	 * @param button
	 *            GLFW button number
	 * @param expected
	 *            GUI-scaled position the cursor must be at, or null for no check
	 * @return the press position and the observed target
	 * @throws MousePositionMismatch
	 *             if the press was refused because the cursor was elsewhere
	 * @throws IllegalArgumentException
	 *             if the button is not supported
	 */
	default MouseButtonResult clickMouseButton(int button, MousePosition expected) throws MousePositionMismatch
	{
		return new MouseButtonResult().setPosition(currentMousePosition());
	}

	/**
	 * Presses or releases a keyboard key inside the game without sending operating
	 * system input. Probes without a live client ignore the request.
	 *
	 * @param key
	 *            GLFW key code
	 * @param action
	 *            the transition to send
	 * @param modifiers
	 *            GLFW modifier bits
	 * @throws IllegalArgumentException
	 *             if the key, action or modifiers are not supported
	 */
	default void sendKeyEvent(int key, KeyAction action, int modifiers)
	{
		// No live client is available in the default probe.
	}

	/**
	 * Presses and releases a keyboard key inside the game without sending operating
	 * system input. Probes without a live client ignore the request.
	 *
	 * @param key
	 *            GLFW key code
	 * @param modifiers
	 *            GLFW modifier bits
	 * @throws IllegalArgumentException
	 *             if the key or modifiers are not supported
	 */
	default void clickKey(int key, int modifiers)
	{
		// No live client is available in the default probe.
	}

	/**
	 * Types text into the game, one code point at a time, without pressing keys.
	 * Probes without a live client ignore the request.
	 *
	 * @param text
	 *            the text to type
	 * @throws IllegalArgumentException
	 *             if the text is empty or not valid
	 */
	default void typeText(String text)
	{
		// No live client is available in the default probe.
	}

	/**
	 * @return whether the game treats its window as focused, whether that is faked,
	 *         and the real operating system focus; all false for probes without a
	 *         live client
	 */
	default WindowFocusState windowFocus()
	{
		return new WindowFocusState();
	}

	/**
	 * Makes the game treat its window as focused or unfocused whatever the
	 * operating system reports, until {@link #clearWindowFocus()} is called.
	 *
	 * @param focused
	 *            the focus state the game should see
	 * @return the state after the change
	 */
	default WindowFocusState setWindowFocus(boolean focused)
	{
		return windowFocus();
	}

	/**
	 * Stops faking the window focus and returns to the real operating system focus.
	 *
	 * @return the state after the change
	 */
	default WindowFocusState clearWindowFocus()
	{
		return windowFocus();
	}

	/**
	 * @return the active client window as PNG bytes, or an empty byte array when
	 *         the probe cannot capture a client window
	 */
	default byte[] takeScreenshot()
	{
		return new byte[0];
	}

	/**
	 * @return the requested framebuffer-pixel rectangle as PNG bytes, or an empty
	 *         byte array when the probe cannot capture a client window
	 */
	default byte[] takeScreenshotRegion(int startX, int startY, int endX, int endY)
	{
		return new byte[0];
	}

	/**
	 * @return true if Forge reported that mod loading failed
	 */
	boolean loadingFailed();

	/**
	 * @return number of mod loading warnings Forge has recorded
	 */
	int loadingWarnings();

	/**
	 * @return Forge's startup progress messages, oldest first
	 */
	List<StartupMessage> startupMessages();
}
