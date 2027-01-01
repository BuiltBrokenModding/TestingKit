package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.BlockInfo;
import com.builtbroken.mc.testing.harness.thrift.BlockPosition;
import com.builtbroken.mc.testing.harness.thrift.BlockScanRequest;
import com.builtbroken.mc.testing.harness.thrift.BlockScanResult;
import com.builtbroken.mc.testing.harness.thrift.BlockTypeInfo;
import com.builtbroken.mc.testing.harness.thrift.EntityScanRequest;
import com.builtbroken.mc.testing.harness.thrift.EntityScanResult;
import com.builtbroken.mc.testing.harness.thrift.EntityTypeInfo;
import com.builtbroken.mc.testing.harness.thrift.ContainerSlots;
import com.builtbroken.mc.testing.harness.thrift.CreativeTabsInfo;
import com.builtbroken.mc.testing.harness.thrift.EntityInfo;
import com.builtbroken.mc.testing.harness.thrift.GameRuleResult;
import com.builtbroken.mc.testing.harness.thrift.Item;
import com.builtbroken.mc.testing.harness.thrift.ItemStack;
import com.builtbroken.mc.testing.harness.thrift.InputResult;
import com.builtbroken.mc.testing.harness.thrift.KeyAction;
import com.builtbroken.mc.testing.harness.thrift.MouseButtonAction;
import com.builtbroken.mc.testing.harness.thrift.MouseButtonResult;
import com.builtbroken.mc.testing.harness.thrift.MousePosition;
import com.builtbroken.mc.testing.harness.thrift.PlayerAim;
import com.builtbroken.mc.testing.harness.thrift.PlayerInfo;
import com.builtbroken.mc.testing.harness.thrift.RaytraceRequest;
import com.builtbroken.mc.testing.harness.thrift.RaytraceResult;
import com.builtbroken.mc.testing.harness.thrift.ScreenElement;
import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import com.builtbroken.mc.testing.harness.thrift.TileEntityInfo;
import com.builtbroken.mc.testing.harness.thrift.Vec3d;
import com.builtbroken.mc.testing.harness.thrift.WindowFocusState;
import com.builtbroken.mc.testing.harness.thrift.WorldReference;
import com.builtbroken.mc.testing.harness.thrift.WorldSnapshot;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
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
	 * @return completed once the server thread has set the rule, or failed with a
	 *         {@link HarnessRefusal} saying why it could not
	 * @throws HarnessRefusal
	 *             if there is no server to do it
	 */
	default CompletableFuture<GameRuleResult> setGameRule(String dimensionId, String ruleName, String value)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_SERVER_NOT_RUNNING);
	}

	/**
	 * @param entity
	 *            UUID or player name read from the server, or null for the local
	 *            client player
	 * @return the entity's basic state
	 * @throws HarnessRefusal
	 *             if there is no such entity
	 */
	default EntityInfo entity(String entity)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_WORLD_NOT_LOADED);
	}

	/**
	 * @param player
	 *            UUID or name of a player on the server, or null for the local
	 *            client player
	 * @return the player's state
	 * @throws HarnessRefusal
	 *             if there is no such player
	 */
	default PlayerInfo player(String player)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_WORLD_NOT_LOADED);
	}

	/**
	 * Moves a player within their current dimension through the server.
	 *
	 * @param position
	 *            finite position for the player's feet
	 * @param player
	 *            UUID or name of a player on the server, or null for the local
	 *            client player
	 * @return completed with the player's state once the player has moved
	 * @throws HarnessRefusal
	 *             if the move cannot be started
	 */
	default CompletableFuture<PlayerInfo> teleportPlayer(Vec3d position, String player)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_WORLD_NOT_LOADED);
	}

	/**
	 * @param player
	 *            UUID or name of a player on the server, or null for the local
	 *            client player
	 * @return where the player is looking
	 * @throws HarnessRefusal
	 *             if there is no such player
	 */
	default PlayerAim playerAim(String player)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_WORLD_NOT_LOADED);
	}

	/**
	 * Turns a player's view.
	 *
	 * @param target
	 *            gives the angles to end on from the player's eye position
	 * @param durationTicks
	 *            ticks to turn over, or 0 to snap
	 * @param player
	 *            UUID or name of a player on the server, or null for the local
	 *            client player
	 * @return completed with the player's aim once the game has applied the turn
	 * @throws HarnessRefusal
	 *             if the turn cannot be started
	 */
	default CompletableFuture<PlayerAim> turnPlayer(Function<Vec3d, AimAngles> target, int durationTicks, String player)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_WORLD_NOT_LOADED);
	}

	/**
	 * @return the block at the position in the target world
	 * @throws HarnessRefusal
	 *             if the target has no loaded world
	 */
	default BlockInfo block(BlockPosition position, WorldTarget target)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_WORLD_NOT_LOADED);
	}

	/**
	 * @return the registered block type and its localized properties
	 * @throws HarnessRefusal
	 *             if the registry name is invalid or unknown
	 */
	default BlockTypeInfo blockInfo(String key)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT,
				"This probe does not provide block registry access");
	}

	/**
	 * @return every registered block type and its localized properties
	 */
	default List<BlockTypeInfo> registeredBlocks()
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT,
				"This probe does not provide block registry access");
	}

	/**
	 * @return the registered entity type and its localized properties
	 * @throws HarnessRefusal
	 *             if the registry name is invalid or unknown
	 */
	default EntityTypeInfo entityTypeInfo(String key)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT,
				"This probe does not provide entity type registry access");
	}

	/**
	 * @return every registered entity type and its localized properties
	 */
	default List<EntityTypeInfo> registeredEntityTypes()
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT,
				"This probe does not provide entity type registry access");
	}

	/**
	 * @return the tile entity at the position in the target world, with its NBT
	 * @throws HarnessRefusal
	 *             if the target has no loaded world, the chunk is not loaded, there
	 *             is no tile entity or it fails to save
	 */
	default TileEntityInfo tileEntity(BlockPosition position, WorldTarget target)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_WORLD_NOT_LOADED);
	}

	/**
	 * @param player
	 *            whose server copy to read, or null for the local client player
	 * @return the item stack in the slot of the menu the player has open, with its
	 *         NBT
	 * @throws HarnessRefusal
	 *             if there is no such player or slot, the slot is empty or the
	 *             stack fails to save
	 */
	default ItemStack itemStack(int slot, String player)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_WORLD_NOT_LOADED);
	}

	/**
	 * @return the registered item type and its localized properties
	 * @throws HarnessRefusal
	 *             if the registry name is invalid or unknown
	 */
	default Item itemInfo(String key)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT,
				"This probe does not provide item registry access");
	}

	/**
	 * @return every registered item type and its localized properties
	 */
	default List<Item> registeredItems()
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT,
				"This probe does not provide item registry access");
	}

	/**
	 * @param request
	 *            an area within the size limits
	 * @return the matching blocks in the target world
	 * @throws HarnessRefusal
	 *             if the target has no loaded world
	 */
	default BlockScanResult scanBlocks(BlockScanRequest request, WorldTarget target)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_WORLD_NOT_LOADED);
	}

	/**
	 * @param request
	 *            a box within the size limits
	 * @return the matching entities in the target world
	 * @throws HarnessRefusal
	 *             if the target has no loaded world
	 */
	default EntityScanResult scanEntities(EntityScanRequest request, WorldTarget target)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_WORLD_NOT_LOADED);
	}

	/**
	 * @param request
	 *            a request with valid angles and distance
	 * @param player
	 *            UUID or name of a player on the server, or null for the local
	 *            client player
	 * @return what the player's line of sight meets
	 * @throws HarnessRefusal
	 *             if there is no such player
	 */
	default RaytraceResult raytrace(RaytraceRequest request, String player)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_WORLD_NOT_LOADED);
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
	 * @return the selected creative tab and all registered tab identities and
	 *         bounds
	 * @throws HarnessRefusal
	 *             if the active screen is not a creative screen or cannot be
	 *             inspected
	 */
	default CreativeTabsInfo currentCreativeTabs()
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT);
	}

	/**
	 * @return every slot in the active client container screen's menu
	 * @throws HarnessRefusal
	 *             if no active container screen can be inspected
	 */
	default ContainerSlots currentContainerSlots()
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_SCREEN_NO_CONTAINER);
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
	 * moving the operating system cursor. Probes without a live client refuse, as
	 * do the other input methods.
	 *
	 * @param x
	 *            horizontal coordinate
	 * @param y
	 *            vertical coordinate
	 * @return completed with the cursor position after the move
	 */
	default CompletableFuture<MousePosition> setMousePosition(double x, double y)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT);
	}

	/**
	 * Scrolls the game's mouse wheel without sending operating system input.
	 *
	 * @param horizontal
	 *            horizontal GLFW scroll offset
	 * @param vertical
	 *            vertical GLFW scroll offset
	 * @return completed once the client has processed the event
	 */
	default CompletableFuture<InputResult> scrollMouseWheel(double horizontal, double vertical)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT);
	}

	/**
	 * Presses or releases a mouse button inside the game without sending operating
	 * system input.
	 *
	 * @param button
	 *            GLFW button number
	 * @param action
	 *            the transition to send
	 * @param expected
	 *            GUI-scaled position the cursor must be at for a press, or null for
	 *            no check
	 * @return completed with the position sampled before the transition and the
	 *         observed target; fails if a press was refused because the cursor was
	 *         elsewhere
	 * @throws HarnessRefusal
	 *             if the button is not supported
	 */
	default CompletableFuture<MouseButtonResult> sendMouseButtonEvent(int button, MouseButtonAction action,
			MousePosition expected)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT);
	}

	/**
	 * Presses and releases a mouse button inside the game without sending operating
	 * system input.
	 *
	 * @param button
	 *            GLFW button number
	 * @param expected
	 *            GUI-scaled position the cursor must be at, or null for no check
	 * @return completed with the press position and the observed target; fails if
	 *         the press was refused because the cursor was elsewhere
	 * @throws HarnessRefusal
	 *             if the button is not supported
	 */
	default CompletableFuture<MouseButtonResult> clickMouseButton(int button, MousePosition expected)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT);
	}

	/**
	 * Presses or releases a keyboard key inside the game without sending operating
	 * system input.
	 *
	 * @param key
	 *            GLFW key code
	 * @param action
	 *            the transition to send
	 * @param modifiers
	 *            GLFW modifier bits
	 * @return completed once the client has processed the event
	 * @throws HarnessRefusal
	 *             if the key, action or modifiers are not supported
	 */
	default CompletableFuture<InputResult> sendKeyEvent(int key, KeyAction action, int modifiers)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT);
	}

	/**
	 * Presses and releases a keyboard key inside the game without sending operating
	 * system input.
	 *
	 * @param key
	 *            GLFW key code
	 * @param modifiers
	 *            GLFW modifier bits
	 * @return completed once the client has processed the events
	 * @throws HarnessRefusal
	 *             if the key or modifiers are not supported
	 */
	default CompletableFuture<InputResult> clickKey(int key, int modifiers)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT);
	}

	/**
	 * Types text into the game, one code point at a time, without pressing keys.
	 *
	 * @param text
	 *            the text to type
	 * @return completed once the client has processed the text; fails when nothing
	 *         is there to receive it
	 * @throws HarnessRefusal
	 *             if the text is empty or not valid
	 */
	default CompletableFuture<InputResult> typeText(String text)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT);
	}

	/**
	 * @param screen
	 *            simple class name of the screen to wait for, empty for none
	 * @param timeoutMillis
	 *            how long it may take
	 * @return completed with the screen at the start and the awaited one
	 */
	default CompletableFuture<InputResult> awaitScreen(String screen, long timeoutMillis)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT);
	}

	/**
	 * @param loaded
	 *            true to wait for a world with a local player, false for no world
	 * @param timeoutMillis
	 *            how long it may take
	 * @return completed with the screen at the start and at the end
	 */
	default CompletableFuture<InputResult> awaitWorld(boolean loaded, long timeoutMillis)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT);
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
	 * @return completed with the state after the change
	 */
	default CompletableFuture<WindowFocusState> setWindowFocus(boolean focused)
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT);
	}

	/**
	 * Stops faking the window focus and returns to the real operating system focus.
	 *
	 * @return completed with the state after the change
	 */
	default CompletableFuture<WindowFocusState> clearWindowFocus()
	{
		throw HarnessErrors.refusal(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT);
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
