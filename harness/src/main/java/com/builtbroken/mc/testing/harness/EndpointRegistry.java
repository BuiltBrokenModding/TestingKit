package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.EndpointCatalog;
import com.builtbroken.mc.testing.harness.thrift.EndpointInfo;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Knows which environments each harness endpoint works in, so the harness can
 * list the calls that are usable right now and refuse the ones that are not.
 * <p>
 * Every endpoint of {@code HarnessService} needs an entry here; the handler
 * checks it before running a gated call.
 */
public final class EndpointRegistry
{
	public static final String IS_READY = "isReady";
	public static final String GET_STATUS = "getStatus";
	public static final String GET_CURRENT_PLAYER_WORLD = "getCurrentPlayerWorld";
	public static final String GET_WORLD_INFO = "getWorldInfo";
	public static final String GET_WORLDS = "getWorlds";
	public static final String SET_GAME_RULE = "setGameRule";
	public static final String GET_ENTITY = "getEntity";
	public static final String GET_PLAYER = "getPlayer";
	public static final String TELEPORT_PLAYER = "teleportPlayer";
	public static final String GET_PLAYER_AIM = "getPlayerAim";
	public static final String SET_PLAYER_AIM = "setPlayerAim";
	public static final String AIM_AT = "aimAt";
	public static final String GET_BLOCK = "getBlock";
	public static final String GET_REGISTERED_BLOCK = "getRegisteredBlock";
	public static final String GET_REGISTERED_BLOCKS = "getRegisteredBlocks";
	public static final String GET_TILE_ENTITY = "getTileEntity";
	public static final String GET_ITEM_STACK = "getItemStack";
	public static final String GET_REGISTERED_ITEM = "getRegisteredItem";
	public static final String GET_REGISTERED_ITEMS = "getRegisteredItems";
	public static final String GET_REGISTERED_ENTITY = "getRegisteredEntity";
	public static final String GET_REGISTERED_ENTITIES = "getRegisteredEntities";
	public static final String SCAN_BLOCKS = "scanBlocks";
	public static final String SCAN_ENTITIES = "scanEntities";
	public static final String RAYTRACE = "raytrace";
	public static final String GET_SCREEN = "getScreen";
	public static final String GET_CREATIVE_TABS = "getCreativeTabs";
	public static final String GET_CONTAINER_SLOTS = "getContainerSlots";
	public static final String GET_MOUSE_POSITION = "getMousePosition";
	public static final String SET_MOUSE_POSITION = "setMousePosition";
	public static final String SEND_MOUSE_BUTTON_EVENT = "sendMouseButtonEvent";
	public static final String CLICK_MOUSE_BUTTON = "clickMouseButton";
	public static final String SCROLL_MOUSE_WHEEL = "scrollMouseWheel";
	public static final String SEND_KEY_EVENT = "sendKeyEvent";
	public static final String CLICK_KEY = "clickKey";
	public static final String TYPE_TEXT = "typeText";
	public static final String GET_WINDOW_FOCUS = "getWindowFocus";
	public static final String SET_WINDOW_FOCUS = "setWindowFocus";
	public static final String CLEAR_WINDOW_FOCUS = "clearWindowFocus";
	public static final String TAKE_SCREENSHOT = "takeScreenshot";
	public static final String TAKE_SCREENSHOT_REGION = "takeScreenshotRegion";
	public static final String GET_ENDPOINTS = "getEndpoints";
	public static final String WAIT_FOR_OPERATION = "waitForOperation";
	public static final String RUN_SEQUENCE = "runSequence";

	private final List<EndpointDefinition> definitions;

	public EndpointRegistry(List<EndpointDefinition> definitions)
	{
		this.definitions = Collections.unmodifiableList(new ArrayList<>(definitions));
	}

	/**
	 * @return the endpoints this harness ships and the environments they support
	 */
	public static EndpointRegistry defaults()
	{
		final Set<HarnessEnvironment> everywhere = EnumSet.allOf(HarnessEnvironment.class);
		final Set<HarnessEnvironment> client = EnumSet.of(HarnessEnvironment.CLIENT);
		final Set<HarnessEnvironment> serverWorld = EnumSet.of(HarnessEnvironment.LAN_SERVER,
				HarnessEnvironment.DEDICATED_SERVER);
		return new EndpointRegistry(Arrays.asList(
				new EndpointDefinition(IS_READY, "Reports whether the game has fully loaded", everywhere),
				new EndpointDefinition(GET_STATUS, "Reports how far the game has got in starting up", everywhere),
				new EndpointDefinition(GET_CURRENT_PLAYER_WORLD, "Reports the local player's world", client),
				new EndpointDefinition(GET_WORLD_INFO, "Reports the specified server world's settings and game rules",
						serverWorld),
				new EndpointDefinition(GET_WORLDS, "Lists registered server dimensions and whether they are loaded",
						serverWorld),
				new EndpointDefinition(SET_GAME_RULE, "Sets a game rule on the specified server dimension",
						serverWorld),
				new EndpointDefinition(GET_ENTITY, "Reports the basic state of an entity", everywhere),
				new EndpointDefinition(GET_PLAYER, "Reports the state of a player", everywhere),
				new EndpointDefinition(TELEPORT_PLAYER, "Moves a player within their dimension", serverWorld),
				new EndpointDefinition(GET_PLAYER_AIM, "Reports where a player is looking", everywhere),
				new EndpointDefinition(SET_PLAYER_AIM, "Turns a player's view", everywhere),
				new EndpointDefinition(AIM_AT, "Turns a player to look at a point", everywhere),
				new EndpointDefinition(GET_BLOCK, "Reports one block in a world", everywhere),
				new EndpointDefinition(GET_REGISTERED_BLOCK, "Reports a block's registry and localized properties",
						everywhere),
				new EndpointDefinition(GET_REGISTERED_BLOCKS, "Lists registered blocks and their localized properties",
						everywhere),
				new EndpointDefinition(GET_TILE_ENTITY, "Reports a block's tile entity and its NBT", everywhere),
				new EndpointDefinition(GET_ITEM_STACK, "Reports an item stack in a player's menu and its NBT",
						everywhere),
				new EndpointDefinition(GET_REGISTERED_ITEM, "Reports an item's registry and localized properties",
						everywhere),
				new EndpointDefinition(GET_REGISTERED_ITEMS, "Lists registered items and their localized properties",
						everywhere),
				new EndpointDefinition(GET_REGISTERED_ENTITY,
						"Reports an entity type's registry and localized properties", everywhere),
				new EndpointDefinition(GET_REGISTERED_ENTITIES,
						"Lists registered entity types and their localized properties", everywhere),
				new EndpointDefinition(SCAN_BLOCKS, "Finds blocks in an area of a world", everywhere),
				new EndpointDefinition(SCAN_ENTITIES, "Finds entities in a box of a world", everywhere),
				new EndpointDefinition(RAYTRACE, "Reports what a player's line of sight meets", everywhere),
				new EndpointDefinition(GET_SCREEN, "Reports the active client screen and its UI items", client),
				new EndpointDefinition(GET_CREATIVE_TABS,
						"Reports creative tab identities, selection and clickable bounds", client),
				new EndpointDefinition(GET_CONTAINER_SLOTS,
						"Reports every slot in the active client screen's container", client),
				new EndpointDefinition(GET_MOUSE_POSITION, "Reports the client mouse cursor position", client),
				new EndpointDefinition(SET_MOUSE_POSITION, "Moves the client mouse cursor", client),
				new EndpointDefinition(SEND_MOUSE_BUTTON_EVENT, "Presses or releases a client mouse button", client),
				new EndpointDefinition(CLICK_MOUSE_BUTTON, "Presses and releases a client mouse button", client),
				new EndpointDefinition(SCROLL_MOUSE_WHEEL, "Scrolls the client mouse wheel", client),
				new EndpointDefinition(SEND_KEY_EVENT, "Presses or releases a client keyboard key", client),
				new EndpointDefinition(CLICK_KEY, "Presses and releases a client keyboard key", client),
				new EndpointDefinition(TYPE_TEXT, "Types text into the client", client),
				new EndpointDefinition(GET_WINDOW_FOCUS, "Reports whether the client window is treated as focused",
						client),
				new EndpointDefinition(SET_WINDOW_FOCUS, "Fakes the client window focus state", client),
				new EndpointDefinition(CLEAR_WINDOW_FOCUS, "Stops faking the client window focus state", client),
				new EndpointDefinition(TAKE_SCREENSHOT, "Captures the client window as a PNG image", client),
				new EndpointDefinition(TAKE_SCREENSHOT_REGION, "Captures a client framebuffer region as a PNG image",
						client),
				new EndpointDefinition(RUN_SEQUENCE, "Runs actions and waits in order", everywhere),
				new EndpointDefinition(WAIT_FOR_OPERATION, "Waits for an operation to finish", everywhere),
				new EndpointDefinition(GET_ENDPOINTS,
						"Lists every endpoint and whether it can be called in the current environment", everywhere)));
	}

	/**
	 * @param active
	 *            environments the game is running in right now
	 * @return every endpoint, with whether it is usable in {@code active}
	 */
	public EndpointCatalog catalog(Set<HarnessEnvironment> active)
	{
		final List<EndpointInfo> endpoints = new ArrayList<>();
		for (EndpointDefinition definition : definitions)
		{
			final boolean usable = definition.isUsableIn(active);
			endpoints.add(new EndpointInfo(definition.getName(), definition.getDescription(),
					names(definition.getSupportedEnvironments()), usable, usable ? "" : reason(definition, active)));
		}
		return new EndpointCatalog(names(active), endpoints);
	}

	/**
	 * @param name
	 *            endpoint being called
	 * @param active
	 *            environments the game is running in right now
	 * @throws HarnessRefusal
	 *             if the endpoint does not work in any of them
	 * @throws IllegalArgumentException
	 *             if no endpoint has that name
	 */
	public void require(String name, Set<HarnessEnvironment> active)
	{
		for (EndpointDefinition definition : definitions)
		{
			if (definition.getName().equals(name))
			{
				if (!definition.isUsableIn(active))
				{
					throw HarnessErrors.refusal(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT,
							reason(definition, active));
				}
				return;
			}
		}
		throw new IllegalArgumentException("No harness endpoint is defined with the name " + name);
	}

	private static String reason(EndpointDefinition definition, Set<HarnessEnvironment> active)
	{
		return definition.getName() + " requires one of " + names(definition.getSupportedEnvironments())
				+ " but the active environments are " + names(active);
	}

	/**
	 * @return the names in declaration order, whatever the order of the input set
	 */
	private static List<String> names(Set<HarnessEnvironment> environments)
	{
		final List<String> names = new ArrayList<>();
		for (HarnessEnvironment environment : HarnessEnvironment.values())
		{
			if (environments.contains(environment))
			{
				names.add(environment.name());
			}
		}
		return names;
	}
}
