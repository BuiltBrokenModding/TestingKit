package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.builtbroken.mc.testing.harness.thrift.EndpointCatalog;
import com.builtbroken.mc.testing.harness.thrift.EndpointInfo;
import com.builtbroken.mc.testing.harness.thrift.GameRuleResult;
import com.builtbroken.mc.testing.harness.thrift.HarnessFailure;
import com.builtbroken.mc.testing.harness.thrift.BlockTypeInfo;
import com.builtbroken.mc.testing.harness.thrift.EntityTypeInfo;
import com.builtbroken.mc.testing.harness.thrift.Item;
import com.builtbroken.mc.testing.harness.thrift.OperationResult;
import com.builtbroken.mc.testing.harness.thrift.OperationState;
import com.builtbroken.mc.testing.harness.thrift.HarnessService;
import com.builtbroken.mc.testing.harness.thrift.KeyAction;
import com.builtbroken.mc.testing.harness.thrift.MouseButtonAction;
import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import com.builtbroken.mc.testing.harness.thrift.WorldReference;
import com.builtbroken.mc.testing.harness.thrift.WorldSnapshot;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import org.apache.thrift.TException;
import org.apache.thrift.transport.TSocket;
import org.apache.thrift.transport.TTransport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

@DisplayName("Harness endpoint registry and calls")
class HarnessEndpointsTest
{
	private static final String CLIENT = "CLIENT";
	private static final String LAN_SERVER = "LAN_SERVER";
	private static final String DEDICATED_SERVER = "DEDICATED_SERVER";
	private static final List<String> ALL_NAMES = Arrays.asList(CLIENT, LAN_SERVER, DEDICATED_SERVER);
	private static final Set<String> CLIENT_ONLY_DEFAULT_CALLS = new HashSet<>(Arrays.asList(
			EndpointRegistry.GET_SCREEN, EndpointRegistry.GET_CREATIVE_TABS, EndpointRegistry.GET_CONTAINER_SLOTS,
			EndpointRegistry.GET_MOUSE_POSITION, EndpointRegistry.SET_MOUSE_POSITION,
			EndpointRegistry.SEND_MOUSE_BUTTON_EVENT, EndpointRegistry.CLICK_MOUSE_BUTTON,
			EndpointRegistry.SCROLL_MOUSE_WHEEL, EndpointRegistry.SEND_KEY_EVENT, EndpointRegistry.CLICK_KEY,
			EndpointRegistry.TYPE_TEXT, EndpointRegistry.GET_WINDOW_FOCUS, EndpointRegistry.SET_WINDOW_FOCUS,
			EndpointRegistry.CLEAR_WINDOW_FOCUS, EndpointRegistry.TAKE_SCREENSHOT,
			EndpointRegistry.TAKE_SCREENSHOT_REGION, EndpointRegistry.GET_CURRENT_PLAYER_WORLD));
	private static final Set<String> SERVER_WORLD_DEFAULT_CALLS = new HashSet<>(
			Arrays.asList(EndpointRegistry.GET_WORLD_INFO, EndpointRegistry.GET_WORLDS, EndpointRegistry.SET_GAME_RULE,
					EndpointRegistry.TELEPORT_PLAYER));

	private static final String CLIENT_ONLY_CALL = "screenshot";
	private static final String LAN_ONLY_CALL = "listPlayers";
	private static final String NO_SUCH_CALL = "noSuchCall";
	private static final String MOD_DIMENSION_ID = "mod:moon";
	private static final String NETHER_DIMENSION_ID = "minecraft:the_nether";
	private static final String OVERWORLD_DIMENSION_ID = "minecraft:overworld";
	private static final String DAYLIGHT_CYCLE_RULE = "doDaylightCycle";
	private static final String FALSE_RULE_VALUE = "false";

	private static final Set<HarnessEnvironment> CLIENT_ONLY = EnumSet.of(HarnessEnvironment.CLIENT);
	private static final Set<HarnessEnvironment> DEDICATED_ONLY = EnumSet.of(HarnessEnvironment.DEDICATED_SERVER);
	private static final Set<HarnessEnvironment> SERVER_WORLDS = EnumSet.of(HarnessEnvironment.LAN_SERVER,
			HarnessEnvironment.DEDICATED_SERVER);
	private static final Set<HarnessEnvironment> EVERYWHERE = EnumSet.allOf(HarnessEnvironment.class);

	private FakeEnvironmentProbe probe;

	@BeforeEach
	void setUp()
	{
		probe = new FakeEnvironmentProbe(CLIENT_ONLY);
	}

	@Test
	void environmentNamesAreStableOnTheWire()
	{
		assertEquals(ALL_NAMES, names(EVERYWHERE), "The environment names are part of the wire API");
	}

	@Test
	@DisplayName("world info lists integrated and dedicated server support")
	void worldInfoEndpointListsServerWorldEnvironments()
	{
		// Act
		final EndpointInfo info = find(defaultHandler().getEndpoints(), EndpointRegistry.GET_WORLD_INFO);

		// Assert
		assertEquals(Arrays.asList(LAN_SERVER, DEDICATED_SERVER), info.getSupportedEnvironments(),
				"World info needs the logical server, not just a physical client");
	}

	@Test
	@DisplayName("game-rule setter lists integrated and dedicated server support")
	void setGameRuleEndpointListsServerWorldEnvironments()
	{
		// Act
		final EndpointInfo info = find(defaultHandler().getEndpoints(), EndpointRegistry.SET_GAME_RULE);

		// Assert
		assertEquals(Arrays.asList(LAN_SERVER, DEDICATED_SERVER), info.getSupportedEnvironments(),
				"Game-rule changes need the logical server, not just a physical client");
	}

	@Test
	@DisplayName("current-player-world endpoint lists client support")
	void currentPlayerWorldEndpointListsClientEnvironment()
	{
		// Act
		final EndpointInfo info = find(defaultHandler().getEndpoints(), EndpointRegistry.GET_CURRENT_PLAYER_WORLD);

		// Assert
		assertEquals(Collections.singletonList(CLIENT), info.getSupportedEnvironments(),
				"The player world is read from the physical client's current player");
	}

	@Test
	@DisplayName("current-player-world availability follows the physical client")
	void currentPlayerWorldEndpointIsAvailableWithOrWithoutAnIntegratedServer()
	{
		// Arrange
		probe.environments = CLIENT_ONLY;
		final boolean availableOnClient = find(defaultHandler().getEndpoints(),
				EndpointRegistry.GET_CURRENT_PLAYER_WORLD).isAvailable();
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT, HarnessEnvironment.LAN_SERVER);
		final boolean availableOnIntegratedServer = find(defaultHandler().getEndpoints(),
				EndpointRegistry.GET_CURRENT_PLAYER_WORLD).isAvailable();
		probe.environments = DEDICATED_ONLY;
		final boolean availableOnDedicatedServer = find(defaultHandler().getEndpoints(),
				EndpointRegistry.GET_CURRENT_PLAYER_WORLD).isAvailable();

		// Assert
		assertEquals(Arrays.asList(true, true, false),
				Arrays.asList(availableOnClient, availableOnIntegratedServer, availableOnDedicatedServer),
				"The client player's world is available on clients, including integrated-server clients");
	}

	@Test
	@DisplayName("world info availability follows active server environments")
	void worldInfoEndpointIsAvailableOnlyWhenAServerWorldIsActive()
	{
		// Arrange
		probe.environments = CLIENT_ONLY;
		final boolean availableOnClient = find(defaultHandler().getEndpoints(), EndpointRegistry.GET_WORLD_INFO)
				.isAvailable();
		final boolean worldsAvailableOnClient = find(defaultHandler().getEndpoints(), EndpointRegistry.GET_WORLDS)
				.isAvailable();
		final boolean gameRulesAvailableOnClient = find(defaultHandler().getEndpoints(), EndpointRegistry.SET_GAME_RULE)
				.isAvailable();

		// Act - start an integrated server, then a dedicated server
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT, HarnessEnvironment.LAN_SERVER);
		final boolean availableOnIntegratedServer = find(defaultHandler().getEndpoints(),
				EndpointRegistry.GET_WORLD_INFO).isAvailable();
		final boolean worldsAvailableOnIntegratedServer = find(defaultHandler().getEndpoints(),
				EndpointRegistry.GET_WORLDS).isAvailable();
		final boolean gameRulesAvailableOnIntegratedServer = find(defaultHandler().getEndpoints(),
				EndpointRegistry.SET_GAME_RULE).isAvailable();
		probe.environments = DEDICATED_ONLY;
		final boolean availableOnDedicatedServer = find(defaultHandler().getEndpoints(),
				EndpointRegistry.GET_WORLD_INFO).isAvailable();
		final boolean worldsAvailableOnDedicatedServer = find(defaultHandler().getEndpoints(),
				EndpointRegistry.GET_WORLDS).isAvailable();
		final boolean gameRulesAvailableOnDedicatedServer = find(defaultHandler().getEndpoints(),
				EndpointRegistry.SET_GAME_RULE).isAvailable();

		// Assert
		assertEquals(Arrays.asList(false, false, false, true, true, true, true, true, true),
				Arrays.asList(availableOnClient, worldsAvailableOnClient, gameRulesAvailableOnClient,
						availableOnIntegratedServer, worldsAvailableOnIntegratedServer,
						gameRulesAvailableOnIntegratedServer, availableOnDedicatedServer,
						worldsAvailableOnDedicatedServer, gameRulesAvailableOnDedicatedServer),
				"World inspection and game-rule changes need an integrated or dedicated server");
	}

	@Test
	@DisplayName("handler sets a game rule on the probe's selected dimension")
	void setGameRulePassesTheSelectedDimensionAndValueToTheProbe() throws HarnessFailure
	{
		// Arrange
		probe.environments = DEDICATED_ONLY;

		// Act
		final OperationResult result = defaultHandler().setGameRule(MOD_DIMENSION_ID, DAYLIGHT_CYCLE_RULE,
				FALSE_RULE_VALUE, 0);

		// Assert
		assertEquals(
				Arrays.asList(OperationState.SUCCEEDED, probe.gameRuleResult, MOD_DIMENSION_ID, DAYLIGHT_CYCLE_RULE,
						FALSE_RULE_VALUE),
				Arrays.asList(result.getState(), result.getPayload().getGameRule(), probe.requestedRuleDimensionId,
						probe.requestedRuleName, probe.requestedRuleValue),
				"The handler must pass the selected dimension, rule, and value unchanged");
	}

	@Test
	@DisplayName("handler returns world settings and gamerules from the probe")
	void getWorldInfoReturnsProbeSnapshot() throws HarnessFailure
	{
		// Arrange
		probe.environments = DEDICATED_ONLY;
		final WorldSnapshot snapshot = new WorldSnapshot().setLoaded(true).setDimensionId(MOD_DIMENSION_ID)
				.setWorldName("test world").setGameMode("survival")
				.setGameRules(Collections.singletonMap(DAYLIGHT_CYCLE_RULE, FALSE_RULE_VALUE));
		probe.worldInfoSnapshot = snapshot;

		// Act
		final WorldSnapshot actual = defaultHandler().getWorldInfo(MOD_DIMENSION_ID);

		// Assert
		assertEquals(Arrays.asList(snapshot, MOD_DIMENSION_ID), Arrays.asList(actual, probe.requestedDimensionId),
				"The handler must return the probe snapshot and pass it the selected dimension");
	}

	@Test
	@DisplayName("current-player-world returns the probe snapshot")
	void getCurrentPlayerWorldReturnsProbeSnapshot() throws HarnessFailure
	{
		// Arrange
		final WorldSnapshot snapshot = new WorldSnapshot().setLoaded(true).setDimensionId(NETHER_DIMENSION_ID)
				.setWorldName("player world")
				.setGameRules(Collections.singletonMap(DAYLIGHT_CYCLE_RULE, FALSE_RULE_VALUE));
		probe.playerWorld = snapshot;

		// Act
		final WorldSnapshot actual = defaultHandler().getCurrentPlayerWorld();

		// Assert
		assertEquals(snapshot, actual, "The client endpoint must return the probe's player-world snapshot unchanged");
	}

	@Test
	@DisplayName("world info reports a requested unloaded dimension without settings")
	void getWorldInfoHandlesUnloadedDimension() throws HarnessFailure
	{
		// Arrange
		probe.environments = DEDICATED_ONLY;
		probe.worldInfoSnapshot = new WorldSnapshot().setLoaded(false).setDimensionId(MOD_DIMENSION_ID)
				.setGameRules(Collections.emptyMap());

		// Act
		final WorldSnapshot snapshot = defaultHandler().getWorldInfo(MOD_DIMENSION_ID);

		// Assert
		assertEquals(Arrays.asList(false, true, false, MOD_DIMENSION_ID),
				Arrays.asList(snapshot.isLoaded(), snapshot.getGameRules().isEmpty(), snapshot.isSetWorldName(),
						snapshot.getDimensionId()),
				"An unloaded dimension is identified but has no settings or gamerules");
	}

	@Test
	@DisplayName("getWorlds returns the probe's complete world list")
	void getWorldsReturnsProbeWorlds() throws HarnessFailure
	{
		// Arrange
		probe.environments = DEDICATED_ONLY;
		final List<WorldReference> worlds = Arrays.asList(new WorldReference(OVERWORLD_DIMENSION_ID, true),
				new WorldReference(MOD_DIMENSION_ID, false));
		probe.worldReferences = worlds;

		// Act
		final List<WorldReference> actual = defaultHandler().getWorlds();

		// Assert
		assertEquals(worlds, actual, "The handler must return loaded and unloaded worlds from the probe");
	}

	@Test
	@DisplayName("world info is refused when only a client is active")
	void getWorldInfoIsRefusedWhenNoServerWorldIsActive()
	{
		// Arrange
		probe.environments = CLIENT_ONLY;

		// Act
		final HarnessFailure refusal = refusalOf(() -> defaultHandler().getWorldInfo(OVERWORLD_DIMENSION_ID));

		// Assert
		assertEquals(EndpointRegistry.GET_WORLD_INFO, refusal.getEndpoint(), "The refusal must name getWorldInfo");
	}

	@Test
	@DisplayName("world list is refused when only a client is active")
	void getWorldsIsRefusedWhenNoServerWorldIsActive()
	{
		// Arrange
		probe.environments = CLIENT_ONLY;

		// Act
		final HarnessFailure refusal = refusalOf(() -> defaultHandler().getWorlds());

		// Assert
		assertEquals(EndpointRegistry.GET_WORLDS, refusal.getEndpoint(), "The refusal must name getWorlds");
	}

	@Test
	@DisplayName("game-rule changes are refused when only a client is active")
	void setGameRuleIsRefusedWhenNoServerWorldIsActive()
	{
		// Arrange
		probe.environments = CLIENT_ONLY;

		// Act
		final HarnessFailure refusal = refusalOf(
				() -> defaultHandler().setGameRule(OVERWORLD_DIMENSION_ID, DAYLIGHT_CYCLE_RULE, FALSE_RULE_VALUE, 0));

		// Assert
		assertEquals(EndpointRegistry.SET_GAME_RULE, refusal.getEndpoint(), "The refusal must name setGameRule");
	}

	@Test
	@DisplayName("current-player-world is refused on a dedicated server")
	void currentPlayerWorldIsRefusedOnDedicatedServer()
	{
		// Arrange
		probe.environments = DEDICATED_ONLY;

		// Act
		final HarnessFailure refusal = refusalOf(() -> defaultHandler().getCurrentPlayerWorld());

		// Assert
		assertEquals(EndpointRegistry.GET_CURRENT_PLAYER_WORLD, refusal.getEndpoint(),
				"The refusal must name getCurrentPlayerWorld");
	}

	@Test
	void catalogReportsActiveEnvironmentsInDeclaredOrder()
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.LAN_SERVER, HarnessEnvironment.CLIENT);

		// Act
		final EndpointCatalog catalog = defaultHandler().getEndpoints();

		// Assert
		assertEquals(Arrays.asList(CLIENT, LAN_SERVER), catalog.getActiveEnvironments(),
				"A client hosting an integrated server is both CLIENT and LAN_SERVER");
	}

	@Test
	void catalogListsEveryDefaultEndpoint()
	{
		// Act
		final EndpointCatalog catalog = defaultHandler().getEndpoints();

		// Assert
		assertEquals(Arrays.asList("isReady", "getStatus", "getCurrentPlayerWorld", "getWorldInfo", "getWorlds",
				"setGameRule", "getEntity", "getPlayer", "teleportPlayer", "getPlayerAim", "setPlayerAim", "aimAt",
				"getBlock", "getRegisteredBlock", "getRegisteredBlocks", "getTileEntity", "getItemStack",
				"getRegisteredItem", "getRegisteredItems", "getRegisteredEntity", "getRegisteredEntities", "scanBlocks",
				"scanEntities", "raytrace", "getScreen", "getCreativeTabs", "getContainerSlots", "getMousePosition",
				"setMousePosition", "sendMouseButtonEvent", "clickMouseButton", "scrollMouseWheel", "sendKeyEvent",
				"clickKey", "typeText", "getWindowFocus", "setWindowFocus", "clearWindowFocus", "takeScreenshot",
				"takeScreenshotRegion", "runSequence", "waitForOperation", "getEndpoints"), endpointNames(catalog),
				"The catalog must list each call of the service");
	}

	@Test
	void nonScreenDefaultEndpointsAreAvailableInEveryEnvironment()
	{
		// Act
		final List<String> unavailable = new ArrayList<>();
		for (HarnessEnvironment environment : HarnessEnvironment.values())
		{
			probe.environments = EnumSet.of(environment);
			for (EndpointInfo info : defaultHandler().getEndpoints().getEndpoints())
			{
				if (!CLIENT_ONLY_DEFAULT_CALLS.contains(info.getName())
						&& !SERVER_WORLD_DEFAULT_CALLS.contains(info.getName()) && !info.isAvailable())
				{
					unavailable.add(info.getName() + " on " + environment);
				}
			}
		}

		// Assert
		assertTrue(unavailable.isEmpty(), "Every default endpoint must work everywhere, but not: " + unavailable);
	}

	@Test
	void screenEndpointListsClientAsItsSupportedEnvironment()
	{
		// Arrange
		final EndpointInfo info = find(defaultHandler().getEndpoints(), EndpointRegistry.GET_SCREEN);

		// Assert
		assertEquals(Collections.singletonList(CLIENT), info.getSupportedEnvironments(),
				"Screen inspection is only supported by a physical client");
	}

	@Test
	void screenEndpointIsAvailableOnClient()
	{
		// Act
		final EndpointInfo info = find(defaultHandler().getEndpoints(), EndpointRegistry.GET_SCREEN);

		// Assert
		assertTrue(info.isAvailable(), "A client endpoint must be available in a client environment");
	}

	@Test
	void screenEndpointIsUnavailableOnDedicatedServer()
	{
		// Act
		probe.environments = DEDICATED_ONLY;

		// Assert
		assertFalse(find(defaultHandler().getEndpoints(), EndpointRegistry.GET_SCREEN).isAvailable(),
				"Screen inspection must not be available on a dedicated server");
	}

	@Test
	void creativeTabsEndpointListsClientAsItsOnlySupportedEnvironment()
	{
		final EndpointInfo info = find(defaultHandler().getEndpoints(), EndpointRegistry.GET_CREATIVE_TABS);

		assertEquals(Collections.singletonList(CLIENT), info.getSupportedEnvironments(),
				"Creative tab information is read from the physical client's active screen");
	}

	@Test
	void creativeTabsEndpointIsUnavailableOnDedicatedServer()
	{
		probe.environments = DEDICATED_ONLY;

		assertFalse(find(defaultHandler().getEndpoints(), EndpointRegistry.GET_CREATIVE_TABS).isAvailable(),
				"Creative tabs must not be available on a dedicated server");
	}

	@Test
	void containerSlotsEndpointListsClientAsItsOnlySupportedEnvironment()
	{
		// Act
		final EndpointInfo info = find(defaultHandler().getEndpoints(), EndpointRegistry.GET_CONTAINER_SLOTS);

		// Assert
		assertEquals(Collections.singletonList(CLIENT), info.getSupportedEnvironments(),
				"Container slots are read from the physical client's active screen");
	}

	@Test
	void containerSlotsEndpointIsAvailableOnClient()
	{
		// Act
		final EndpointInfo info = find(defaultHandler().getEndpoints(), EndpointRegistry.GET_CONTAINER_SLOTS);

		// Assert
		assertTrue(info.isAvailable(), "A client endpoint must be available in a client environment");
	}

	@Test
	void containerSlotsEndpointIsUnavailableOnDedicatedServer()
	{
		// Arrange
		probe.environments = DEDICATED_ONLY;

		// Act
		final EndpointInfo info = find(defaultHandler().getEndpoints(), EndpointRegistry.GET_CONTAINER_SLOTS);

		// Assert
		assertFalse(info.isAvailable(), "Container slots must not be available on a dedicated server");
	}

	@Test
	void screenshotEndpointListsClientAsItsOnlySupportedEnvironment()
	{
		// Act
		final EndpointInfo info = find(defaultHandler().getEndpoints(), EndpointRegistry.TAKE_SCREENSHOT);

		// Assert
		assertEquals(Collections.singletonList(CLIENT), info.getSupportedEnvironments(),
				"Screenshot capture is only supported by a physical client");
	}

	@Test
	void screenshotEndpointIsUnavailableOnDedicatedServer()
	{
		// Arrange
		probe.environments = DEDICATED_ONLY;

		// Act
		final EndpointInfo info = find(defaultHandler().getEndpoints(), EndpointRegistry.TAKE_SCREENSHOT);

		// Assert
		assertFalse(info.isAvailable(), "Screenshot capture must not be available on a dedicated server");
	}

	@Test
	void screenshotRegionEndpointListsClientAsItsOnlySupportedEnvironment()
	{
		// Act
		final EndpointInfo info = find(defaultHandler().getEndpoints(), EndpointRegistry.TAKE_SCREENSHOT_REGION);

		// Assert
		assertEquals(Collections.singletonList(CLIENT), info.getSupportedEnvironments(),
				"Region screenshot capture is only supported by a physical client");
	}

	@Test
	void screenshotRegionEndpointIsUnavailableOnDedicatedServer()
	{
		// Arrange
		probe.environments = DEDICATED_ONLY;

		// Act
		final EndpointInfo info = find(defaultHandler().getEndpoints(), EndpointRegistry.TAKE_SCREENSHOT_REGION);

		// Assert
		assertFalse(info.isAvailable(), "Region screenshot capture must not be available on a dedicated server");
	}

	@Test
	void getMousePositionListsTheClientAsItsOnlySupportedEnvironment()
	{
		// Act
		final EndpointInfo info = find(defaultHandler().getEndpoints(), EndpointRegistry.GET_MOUSE_POSITION);

		// Assert
		assertEquals(Collections.singletonList(CLIENT), info.getSupportedEnvironments(),
				"Mouse access must only be supported by a physical client");
	}

	@Test
	void setMousePositionListsTheClientAsItsOnlySupportedEnvironment()
	{
		// Act
		final EndpointInfo info = find(defaultHandler().getEndpoints(), EndpointRegistry.SET_MOUSE_POSITION);

		// Assert
		assertEquals(Collections.singletonList(CLIENT), info.getSupportedEnvironments(),
				"Mouse access must only be supported by a physical client");
	}

	@Test
	void scrollMouseWheelListsTheClientAsItsOnlySupportedEnvironment()
	{
		// Act
		final EndpointInfo info = find(defaultHandler().getEndpoints(), EndpointRegistry.SCROLL_MOUSE_WHEEL);

		// Assert
		assertEquals(Collections.singletonList(CLIENT), info.getSupportedEnvironments(),
				"Mouse wheel input must only be supported by a physical client");
	}

	@Test
	void scrollMouseWheelIsAvailableOnAClientHostingAnIntegratedServer()
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT, HarnessEnvironment.LAN_SERVER);

		// Act
		final EndpointInfo info = find(defaultHandler().getEndpoints(), EndpointRegistry.SCROLL_MOUSE_WHEEL);

		// Assert
		assertTrue(info.isAvailable(), "An integrated-server host is still a physical client");
	}

	@Test
	void scrollMouseWheelIsRefusedWhenItsEnvironmentIsNotActive()
	{
		// Arrange
		probe.environments = DEDICATED_ONLY;

		// Act
		final HarnessFailure refusal = refusalOf(() -> defaultHandler().scrollMouseWheel(0, 1, 0));

		// Assert
		assertEquals(EndpointRegistry.SCROLL_MOUSE_WHEEL, refusal.getEndpoint(),
				"The refusal must name scrollMouseWheel");
	}

	@Test
	void nonScreenDefaultEndpointsListAllEnvironmentsAsSupported()
	{
		// Act
		final Set<List<String>> supported = new HashSet<>();
		for (EndpointInfo info : defaultHandler().getEndpoints().getEndpoints())
		{
			if (!CLIENT_ONLY_DEFAULT_CALLS.contains(info.getName())
					&& !SERVER_WORLD_DEFAULT_CALLS.contains(info.getName()))
			{
				supported.add(info.getSupportedEnvironments());
			}
		}

		// Assert
		assertEquals(Collections.singleton(ALL_NAMES), supported,
				"Every default endpoint must list all three environments as supported");
	}

	@Test
	void availableEndpointHasNoUnavailableReason()
	{
		// Act
		final EndpointInfo info = find(restrictedHandler().getEndpoints(), CLIENT_ONLY_CALL);

		// Assert
		assertEquals("", info.getUnavailableReason(), "An available endpoint has no unavailable reason");
	}

	@Test
	void endpointNotSupportedByActiveEnvironmentIsListedAsUnavailable()
	{
		// Arrange
		probe.environments = DEDICATED_ONLY;

		// Act
		final EndpointInfo info = find(restrictedHandler().getEndpoints(), CLIENT_ONLY_CALL);

		// Assert
		assertFalse(info.isAvailable(), "A client-only call must not be usable on a dedicated server");
	}

	@Test
	void unavailableReasonNamesTheEnvironmentThatIsNeeded()
	{
		// Arrange
		probe.environments = DEDICATED_ONLY;

		// Act
		final EndpointInfo info = find(restrictedHandler().getEndpoints(), CLIENT_ONLY_CALL);

		// Assert
		assertTrue(info.getUnavailableReason().contains(CLIENT), "Reason must name the environment that is needed");
	}

	@Test
	void unavailableReasonNamesTheEnvironmentThatIsActive()
	{
		// Arrange
		probe.environments = DEDICATED_ONLY;

		// Act
		final EndpointInfo info = find(restrictedHandler().getEndpoints(), CLIENT_ONLY_CALL);

		// Assert
		assertTrue(info.getUnavailableReason().contains(DEDICATED_SERVER),
				"Reason must name the environment that is active");
	}

	@Test
	void endpointListsItsSupportedEnvironments()
	{
		// Act
		final EndpointInfo info = find(restrictedHandler().getEndpoints(), CLIENT_ONLY_CALL);

		// Assert
		assertEquals(Collections.singletonList(CLIENT), info.getSupportedEnvironments(),
				"The supported environments must be listed even when the endpoint is usable");
	}

	@Test
	void endpointSupportedByActiveEnvironmentIsListedAsAvailable()
	{
		// Act
		final EndpointInfo info = find(restrictedHandler().getEndpoints(), CLIENT_ONLY_CALL);

		// Assert
		assertTrue(info.isAvailable(), "A client-only call must be usable on a client");
	}

	@Test
	void lanServerCallIsUnavailableOnClientWithoutIntegratedServer()
	{
		// Act
		final EndpointInfo info = find(restrictedHandler().getEndpoints(), LAN_ONLY_CALL);

		// Assert
		assertFalse(info.isAvailable(), "A call needing an integrated server is unusable before a world is loaded");
	}

	@Test
	void lanServerCallBecomesAvailableOnceIntegratedServerRuns()
	{
		// Arrange
		final HarnessServiceHandler handler = restrictedHandler();
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT, HarnessEnvironment.LAN_SERVER);

		// Act
		final EndpointInfo info = find(handler.getEndpoints(), LAN_ONLY_CALL);

		// Assert
		assertTrue(info.isAvailable(), "Availability is evaluated on every call, not cached at startup");
	}

	@Test
	void lanServerCallBecomesUnavailableAgainWhenTheWorldCloses()
	{
		// Arrange
		final HarnessServiceHandler handler = restrictedHandler();
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT, HarnessEnvironment.LAN_SERVER);
		handler.getEndpoints();
		probe.environments = CLIENT_ONLY;

		// Act
		final EndpointInfo info = find(handler.getEndpoints(), LAN_ONLY_CALL);

		// Assert
		assertFalse(info.isAvailable(), "Closing the world must make LAN server calls unavailable again");
	}

	@Test
	void callingUnsupportedEndpointIsRefusedWithItsName()
	{
		// Act
		final HarnessRefusal refusal = refusalFor(CLIENT_ONLY_CALL, DEDICATED_ONLY);

		// Assert
		assertTrue(refusal.getError().getMessage().contains(CLIENT_ONLY_CALL),
				"The refusal must name the endpoint that was called");
	}

	@Test
	void callingUnsupportedEndpointIsRefusedWithAReason()
	{
		// Act
		final HarnessRefusal refusal = refusalFor(CLIENT_ONLY_CALL, DEDICATED_ONLY);

		// Assert
		assertTrue(refusal.getError().getMessage().contains(CLIENT),
				"The refusal must say which environment is needed");
	}

	@Test
	void callingSupportedEndpointIsAllowed()
	{
		assertDoesNotThrow(() -> restrictedRegistry().require(CLIENT_ONLY_CALL, CLIENT_ONLY),
				"A call that the active environment supports must not be refused");
	}

	@Test
	void requiringAnEndpointNobodyDefinedIsAProgrammingError()
	{
		assertThrows(IllegalArgumentException.class, () -> restrictedRegistry().require(NO_SUCH_CALL, EVERYWHERE),
				"An undefined endpoint name must be reported as a bug, not as an unavailable call");
	}

	@Test
	void isReadyIsRefusedWhenItsEnvironmentIsNotActive()
	{
		// Arrange
		final HarnessServiceHandler handler = clientOnlyHandler();
		probe.environments = DEDICATED_ONLY;

		// Act
		final HarnessFailure refusal = refusalOf(handler::isReady);

		// Assert
		assertEquals(EndpointRegistry.IS_READY, refusal.getEndpoint(), "The refusal must name isReady");
	}

	@Test
	void getStatusIsRefusedWhenItsEnvironmentIsNotActive()
	{
		// Arrange
		final HarnessServiceHandler handler = clientOnlyHandler();
		probe.environments = DEDICATED_ONLY;

		// Act
		final HarnessFailure refusal = refusalOf(handler::getStatus);

		// Assert
		assertEquals(EndpointRegistry.GET_STATUS, refusal.getEndpoint(), "The refusal must name getStatus");
	}

	@Test
	void getScreenIsRefusedWhenItsEnvironmentIsNotActive()
	{
		// Arrange
		final HarnessServiceHandler handler = clientOnlyHandler();
		probe.environments = DEDICATED_ONLY;

		// Act
		final HarnessFailure refusal = refusalOf(handler::getScreen);

		// Assert
		assertEquals(EndpointRegistry.GET_SCREEN, refusal.getEndpoint(), "The refusal must name getScreen");
	}

	@Test
	void getContainerSlotsIsRefusedWhenItsEnvironmentIsNotActive()
	{
		// Arrange
		final HarnessServiceHandler handler = defaultHandler();
		probe.environments = DEDICATED_ONLY;

		// Act
		final HarnessFailure refusal = refusalOf(handler::getContainerSlots);

		// Assert
		assertEquals(EndpointRegistry.GET_CONTAINER_SLOTS, refusal.getEndpoint(),
				"The refusal must name getContainerSlots");
	}

	@Test
	void getMousePositionIsRefusedWhenItsEnvironmentIsNotActive()
	{
		// Arrange
		final HarnessServiceHandler handler = defaultHandler();
		probe.environments = DEDICATED_ONLY;

		// Act
		final HarnessFailure refusal = refusalOf(handler::getMousePosition);

		// Assert
		assertEquals(EndpointRegistry.GET_MOUSE_POSITION, refusal.getEndpoint(),
				"The refusal must name getMousePosition");
	}

	@Test
	void setMousePositionIsRefusedWhenItsEnvironmentIsNotActive()
	{
		// Arrange
		probe.environments = DEDICATED_ONLY;

		// Act
		final HarnessFailure refusal = refusalOf(() -> defaultHandler().setMousePosition(1, 2, 0));

		// Assert
		assertEquals(EndpointRegistry.SET_MOUSE_POSITION, refusal.getEndpoint(),
				"The refusal must name setMousePosition");
	}

	@Test
	void mouseButtonEndpointsListTheClientAsTheirOnlySupportedEnvironment()
	{
		// Act
		final EndpointCatalog catalog = defaultHandler().getEndpoints();

		// Assert
		assertEquals(Arrays.asList(Collections.singletonList(CLIENT), Collections.singletonList(CLIENT)),
				Arrays.asList(find(catalog, EndpointRegistry.SEND_MOUSE_BUTTON_EVENT).getSupportedEnvironments(),
						find(catalog, EndpointRegistry.CLICK_MOUSE_BUTTON).getSupportedEnvironments()),
				"Mouse button input is only supported by a physical client");
	}

	@Test
	void mouseButtonEndpointsAreAvailableOnAClientHostingAnIntegratedServer()
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT, HarnessEnvironment.LAN_SERVER);

		// Act
		final EndpointCatalog catalog = defaultHandler().getEndpoints();

		// Assert
		assertEquals(Arrays.asList(true, true),
				Arrays.asList(find(catalog, EndpointRegistry.SEND_MOUSE_BUTTON_EVENT).isAvailable(),
						find(catalog, EndpointRegistry.CLICK_MOUSE_BUTTON).isAvailable()),
				"A client hosting an integrated server is still a client");
	}

	@Test
	void sendMouseButtonEventIsRefusedWhenItsEnvironmentIsNotActive()
	{
		// Arrange
		probe.environments = DEDICATED_ONLY;

		// Act
		final HarnessFailure refusal = refusalOf(
				() -> defaultHandler().sendMouseButtonEvent(0, MouseButtonAction.PRESS, null, 0));

		// Assert
		assertEquals(EndpointRegistry.SEND_MOUSE_BUTTON_EVENT, refusal.getEndpoint(),
				"The refusal must name sendMouseButtonEvent");
	}

	@Test
	void clickMouseButtonIsRefusedWhenItsEnvironmentIsNotActive()
	{
		// Arrange
		probe.environments = DEDICATED_ONLY;

		// Act
		final HarnessFailure refusal = refusalOf(() -> defaultHandler().clickMouseButton(0, null, 0));

		// Assert
		assertEquals(EndpointRegistry.CLICK_MOUSE_BUTTON, refusal.getEndpoint(),
				"The refusal must name clickMouseButton");
	}

	@Test
	void keyboardEndpointsListTheClientAsTheirOnlySupportedEnvironment()
	{
		// Act
		final EndpointCatalog catalog = defaultHandler().getEndpoints();

		// Assert
		assertEquals(
				Arrays.asList(Collections.singletonList(CLIENT), Collections.singletonList(CLIENT),
						Collections.singletonList(CLIENT)),
				Arrays.asList(find(catalog, EndpointRegistry.SEND_KEY_EVENT).getSupportedEnvironments(),
						find(catalog, EndpointRegistry.CLICK_KEY).getSupportedEnvironments(),
						find(catalog, EndpointRegistry.TYPE_TEXT).getSupportedEnvironments()),
				"Keyboard input is only supported by a physical client");
	}

	@Test
	void keyboardEndpointsAreAvailableOnAClientHostingAnIntegratedServer()
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT, HarnessEnvironment.LAN_SERVER);

		// Act
		final EndpointCatalog catalog = defaultHandler().getEndpoints();

		// Assert
		assertEquals(Arrays.asList(true, true, true),
				Arrays.asList(find(catalog, EndpointRegistry.SEND_KEY_EVENT).isAvailable(),
						find(catalog, EndpointRegistry.CLICK_KEY).isAvailable(),
						find(catalog, EndpointRegistry.TYPE_TEXT).isAvailable()),
				"A client hosting an integrated server is still a client");
	}

	@Test
	void keyboardEndpointsAreRefusedWhenTheirEnvironmentIsNotActive()
	{
		// Arrange
		probe.environments = DEDICATED_ONLY;

		// Act
		final List<String> refused = Arrays.asList(
				refusalOf(() -> defaultHandler().sendKeyEvent(69, KeyAction.PRESS, 0, 0)).getEndpoint(),
				refusalOf(() -> defaultHandler().clickKey(69, 0, 0)).getEndpoint(),
				refusalOf(() -> defaultHandler().typeText("a", 0)).getEndpoint());

		// Assert
		assertEquals(
				Arrays.asList(EndpointRegistry.SEND_KEY_EVENT, EndpointRegistry.CLICK_KEY, EndpointRegistry.TYPE_TEXT),
				refused, "Each refusal must name the keyboard endpoint that was called");
	}

	@Test
	void windowFocusEndpointsListTheClientAsTheirOnlySupportedEnvironment()
	{
		// Act
		final EndpointCatalog catalog = defaultHandler().getEndpoints();

		// Assert
		assertEquals(
				Arrays.asList(Collections.singletonList(CLIENT), Collections.singletonList(CLIENT),
						Collections.singletonList(CLIENT)),
				Arrays.asList(find(catalog, EndpointRegistry.GET_WINDOW_FOCUS).getSupportedEnvironments(),
						find(catalog, EndpointRegistry.SET_WINDOW_FOCUS).getSupportedEnvironments(),
						find(catalog, EndpointRegistry.CLEAR_WINDOW_FOCUS).getSupportedEnvironments()),
				"Window focus is only supported by a physical client");
	}

	@Test
	void windowFocusEndpointsAreAvailableOnAClientHostingAnIntegratedServer()
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT, HarnessEnvironment.LAN_SERVER);

		// Act
		final EndpointCatalog catalog = defaultHandler().getEndpoints();

		// Assert
		assertEquals(Arrays.asList(true, true, true),
				Arrays.asList(find(catalog, EndpointRegistry.GET_WINDOW_FOCUS).isAvailable(),
						find(catalog, EndpointRegistry.SET_WINDOW_FOCUS).isAvailable(),
						find(catalog, EndpointRegistry.CLEAR_WINDOW_FOCUS).isAvailable()),
				"A client hosting an integrated server is still a client");
	}

	@Test
	void windowFocusEndpointsAreRefusedWhenTheirEnvironmentIsNotActive()
	{
		// Arrange
		probe.environments = DEDICATED_ONLY;
		final HarnessServiceHandler handler = defaultHandler();

		// Act
		final List<String> refused = Arrays.asList(refusalOf(handler::getWindowFocus).getEndpoint(),
				refusalOf(() -> handler.setWindowFocus(true, 0)).getEndpoint(),
				refusalOf(() -> handler.clearWindowFocus(0)).getEndpoint());

		// Assert
		assertEquals(Arrays.asList(EndpointRegistry.GET_WINDOW_FOCUS, EndpointRegistry.SET_WINDOW_FOCUS,
				EndpointRegistry.CLEAR_WINDOW_FOCUS), refused, "Each refusal must name the focus call");
	}

	@Test
	void getEndpointsStaysCallableWhenOtherCallsAreRefused()
	{
		// Arrange
		final HarnessServiceHandler handler = clientOnlyHandler();
		probe.environments = DEDICATED_ONLY;

		// Act
		final EndpointCatalog catalog = handler.getEndpoints();

		// Assert
		assertEquals(4, catalog.getEndpoints().size(),
				"getEndpoints must stay callable so a runner can ask what works");
	}

	@Test
	void gatedCallsStillWorkWhenTheirEnvironmentIsActive()
	{
		// Arrange
		final HarnessServiceHandler handler = clientOnlyHandler();

		// Assert
		assertDoesNotThrow(handler::isReady, "isReady must run in a supported environment");
	}

	private static HarnessFailure refusalOf(Executable call)
	{
		final HarnessFailure failure = assertThrows(HarnessFailure.class, call,
				"The call must be refused in this environment");
		assertEquals(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT, failure.getError().getKey(),
				"The call must be refused for its environment");
		return failure;
	}

	private static HarnessRefusal refusalFor(String name, Set<HarnessEnvironment> active)
	{
		final HarnessRefusal refusal = assertThrows(HarnessRefusal.class,
				() -> restrictedRegistry().require(name, active), name + " must be refused in " + active);
		assertEquals(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT, refusal.getError().getKey(),
				"The call must be refused for its environment");
		return refusal;
	}

	private HarnessServiceHandler defaultHandler()
	{
		return new HarnessServiceHandler(loadedState(), new GamePhaseTracker(), probe);
	}

	private static GameLoadState loadedState()
	{
		final GameLoadState state = new GameLoadState();
		state.markLoaded();
		return state;
	}

	private HarnessServiceHandler restrictedHandler()
	{
		return new HarnessServiceHandler(new GameLoadState(), new GamePhaseTracker(), probe, restrictedRegistry());
	}

	private HarnessServiceHandler clientOnlyHandler()
	{
		return new HarnessServiceHandler(new GameLoadState(), new GamePhaseTracker(), probe, clientOnlyRegistry());
	}

	private static EndpointRegistry restrictedRegistry()
	{
		return new EndpointRegistry(Arrays.asList(new EndpointDefinition(CLIENT_ONLY_CALL, "client only", CLIENT_ONLY),
				new EndpointDefinition(LAN_ONLY_CALL, "needs integrated server",
						EnumSet.of(HarnessEnvironment.LAN_SERVER)),
				new EndpointDefinition(EndpointRegistry.GET_ENDPOINTS, "list", EVERYWHERE)));
	}

	/**
	 * isReady, getStatus and getScreen only work on a client; getEndpoints works
	 * everywhere.
	 */
	private static EndpointRegistry clientOnlyRegistry()
	{
		return new EndpointRegistry(
				Arrays.asList(new EndpointDefinition(EndpointRegistry.IS_READY, "ready", CLIENT_ONLY),
						new EndpointDefinition(EndpointRegistry.GET_STATUS, "status", CLIENT_ONLY),
						new EndpointDefinition(EndpointRegistry.GET_SCREEN, "screen", CLIENT_ONLY),
						new EndpointDefinition(EndpointRegistry.GET_ENDPOINTS, "list", EVERYWHERE)));
	}

	private static EndpointInfo find(EndpointCatalog catalog, String name)
	{
		for (EndpointInfo info : catalog.getEndpoints())
		{
			if (info.getName().equals(name))
			{
				return info;
			}
		}
		throw new AssertionError("Catalog does not list " + name);
	}

	private static List<String> endpointNames(EndpointCatalog catalog)
	{
		final List<String> names = new ArrayList<>();
		for (EndpointInfo info : catalog.getEndpoints())
		{
			names.add(info.getName());
		}
		return names;
	}

	private static List<String> names(Set<HarnessEnvironment> environments)
	{
		final List<String> names = new ArrayList<>();
		for (HarnessEnvironment environment : environments)
		{
			names.add(environment.name());
		}
		return names;
	}

	private static class FakeEnvironmentProbe implements EnvironmentProbe
	{
		private Set<HarnessEnvironment> environments;
		private WorldSnapshot worldInfoSnapshot = new WorldSnapshot().setLoaded(false)
				.setGameRules(Collections.emptyMap());
		private WorldSnapshot playerWorld = new WorldSnapshot().setLoaded(false).setGameRules(Collections.emptyMap());
		private List<WorldReference> worldReferences = Collections.emptyList();
		private String requestedDimensionId;
		private final GameRuleResult gameRuleResult = new GameRuleResult("doWeatherCycle", "true", "false", true);
		private final Item itemInfo = new Item("minecraft:stone", "Stone").setTranslationKey("item.minecraft.stone")
				.setMaxStackSize(64);
		private List<Item> itemEntries = Collections.emptyList();
		private final BlockTypeInfo blockTypeInfo = new BlockTypeInfo("minecraft:stone", "Stone")
				.setTranslationKey("block.minecraft.stone");
		private List<BlockTypeInfo> blockTypeEntries = Collections.emptyList();
		private final EntityTypeInfo entityTypeDetails = new EntityTypeInfo("minecraft:zombie", "Zombie")
				.setTranslationKey("entity.minecraft.zombie");
		private List<EntityTypeInfo> entityTypeEntries = Collections.emptyList();
		private String requestedRuleDimensionId;
		private String requestedRuleName;
		private String requestedRuleValue;

		FakeEnvironmentProbe(Set<HarnessEnvironment> environments)
		{
			this.environments = environments;
		}

		@Override
		public Set<HarnessEnvironment> activeEnvironments()
		{
			return environments;
		}

		@Override
		public String side()
		{
			return CLIENT;
		}

		@Override
		public String currentScreen()
		{
			return "";
		}

		@Override
		public WorldSnapshot currentPlayerWorld()
		{
			return playerWorld;
		}

		@Override
		public WorldSnapshot worldInfo(String dimensionId)
		{
			requestedDimensionId = dimensionId;
			return worldInfoSnapshot;
		}

		@Override
		public List<WorldReference> worlds()
		{
			return worldReferences;
		}

		@Override
		public Item itemInfo(String key)
		{
			return itemInfo;
		}

		@Override
		public List<Item> registeredItems()
		{
			return itemEntries;
		}

		@Override
		public BlockTypeInfo blockInfo(String key)
		{
			return blockTypeInfo;
		}

		@Override
		public List<BlockTypeInfo> registeredBlocks()
		{
			return blockTypeEntries;
		}

		@Override
		public EntityTypeInfo entityTypeInfo(String key)
		{
			return entityTypeDetails;
		}

		@Override
		public List<EntityTypeInfo> registeredEntityTypes()
		{
			return entityTypeEntries;
		}

		@Override
		public CompletableFuture<GameRuleResult> setGameRule(String dimensionId, String ruleName, String value)
		{
			requestedRuleDimensionId = dimensionId;
			requestedRuleName = ruleName;
			requestedRuleValue = value;
			return CompletableFuture.completedFuture(gameRuleResult);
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
	}

	/**
	 * Calls a handler on a dedicated server, where isReady is client-only, through
	 * a real loopback socket.
	 */
	@org.junit.jupiter.api.Nested
	@Tag("integration")
	@DisplayName("endpoint calls over the Thrift wire")
	class WireTest
	{
		private HarnessThriftServer server;
		private TTransport transport;
		private HarnessService.Client client;

		@BeforeEach
		void startServer() throws Exception
		{
			probe.environments = DEDICATED_ONLY;
			final HarnessServiceHandler handler = new HarnessServiceHandler(loadedState(), new GamePhaseTracker(),
					probe, wireRegistry());
			server = new HarnessThriftServer(0, handler, HarnessThriftTestClient.TEST_TOKEN);
			server.start();
			transport = new TSocket(InetAddress.getLoopbackAddress().getHostAddress(), server.getPort(), 5000);
			transport.open();
			client = HarnessThriftTestClient.authenticated(transport, HarnessThriftTestClient.TEST_TOKEN);
		}

		@AfterEach
		void stopServer()
		{
			transport.close();
			server.stop();
		}

		@Test
		@DisplayName("reports active environments over the wire")
		void catalogActiveEnvironmentsTravelOverTheWire() throws TException
		{
			// Act
			final EndpointCatalog catalog = client.getEndpoints();

			// Assert
			assertEquals(Collections.singletonList(DEDICATED_SERVER), catalog.getActiveEnvironments(),
					"The catalog must report the dedicated server environment");
		}

		@Test
		@DisplayName("returns the world snapshot over the Thrift wire")
		void worldSnapshotTravelsOverTheWire() throws TException
		{
			// Arrange
			final WorldSnapshot expected = new WorldSnapshot().setLoaded(true).setDimensionId(NETHER_DIMENSION_ID)
					.setWorldName("wire world").setGameMode("creative").setDifficulty("HARD").setHardcore(true)
					.setCommandsAllowed(true).setGenerateStructures(false).setDifficultyLocked(true)
					.setWorldType("flat").setGeneratorOptions("{layers:[]}").setSeed(123456L)
					.setGameRules(Collections.singletonMap("keepInventory", "true"));
			probe.worldInfoSnapshot = expected;

			// Act
			final WorldSnapshot actual = client.getWorldInfo(NETHER_DIMENSION_ID);

			// Assert
			assertEquals(expected, actual, "The whole snapshot must survive a Thrift round trip");
		}

		@Test
		@DisplayName("returns the registered world list over the Thrift wire")
		void worldListTravelsOverTheWire() throws TException
		{
			// Arrange
			final List<WorldReference> expected = Arrays.asList(new WorldReference(OVERWORLD_DIMENSION_ID, true),
					new WorldReference(MOD_DIMENSION_ID, false));
			probe.worldReferences = expected;

			// Act
			final List<WorldReference> actual = client.getWorlds();

			// Assert
			assertEquals(expected, actual, "Loaded status and dimension IDs must survive a Thrift round trip");
		}

		@Test
		@DisplayName("returns registered item details over the Thrift wire")
		void registeredItemInfoTravelsOverTheWire() throws TException
		{
			// Act
			final Item actual = client.getRegisteredItem("minecraft:stone");

			// Assert
			assertEquals(probe.itemInfo, actual, "Item metadata must survive a Thrift round trip");
		}

		@Test
		@DisplayName("returns the item registry over the Thrift wire")
		void itemListTravelsOverTheWire() throws TException
		{
			// Arrange
			final Item expectedItem = new Item("minecraft:stone", "Stone").setTranslationKey("block.minecraft.stone")
					.setMaxStackSize(64);
			probe.itemEntries = Collections.singletonList(expectedItem);

			// Act
			final List<Item> actual = client.getRegisteredItems();

			// Assert
			assertEquals(Collections.singletonList(expectedItem), actual,
					"Item metadata must survive a Thrift round trip");
		}

		@Test
		@DisplayName("returns block registry details over the Thrift wire")
		void blockInfoTravelsOverTheWire() throws TException
		{
			// Act
			final BlockTypeInfo actual = client.getRegisteredBlock("minecraft:stone");

			// Assert
			assertEquals(probe.blockTypeInfo, actual, "Block metadata must survive a Thrift round trip");
		}

		@Test
		@DisplayName("returns the block registry over the Thrift wire")
		void blockListTravelsOverTheWire() throws TException
		{
			// Arrange
			probe.blockTypeEntries = Collections.singletonList(probe.blockTypeInfo);

			// Act
			final List<BlockTypeInfo> actual = client.getRegisteredBlocks();

			// Assert
			assertEquals(Collections.singletonList(probe.blockTypeInfo), actual,
					"Block metadata must survive a Thrift round trip");
		}

		@Test
		@DisplayName("returns registered entity type details over the Thrift wire")
		void entityTypeInfoTravelsOverTheWire() throws TException
		{
			// Act
			final EntityTypeInfo actual = client.getRegisteredEntity("minecraft:zombie");

			// Assert
			assertEquals(probe.entityTypeDetails, actual, "Entity type metadata must survive a Thrift round trip");
		}

		@Test
		@DisplayName("returns the entity type registry over the Thrift wire")
		void entityTypeListTravelsOverTheWire() throws TException
		{
			// Arrange
			probe.entityTypeEntries = Collections.singletonList(probe.entityTypeDetails);

			// Act
			final List<EntityTypeInfo> actual = client.getRegisteredEntities();

			// Assert
			assertEquals(Collections.singletonList(probe.entityTypeDetails), actual,
					"Entity type metadata must survive a Thrift round trip");
		}

		@Test
		@DisplayName("returns game-rule update success over the Thrift wire")
		void gameRuleUpdateResultTravelsOverTheWire() throws TException
		{
			// Act
			final OperationResult result = client.setGameRule(NETHER_DIMENSION_ID, "doWeatherCycle", FALSE_RULE_VALUE,
					1000);

			// Assert
			assertEquals(probe.gameRuleResult, result.getPayload().getGameRule(),
					"The setter result must survive a Thrift round trip");
		}

		@Test
		@DisplayName("marks refused endpoints unavailable over the wire")
		void catalogMarksRefusedEndpointUnavailableOverTheWire() throws TException
		{
			// Act
			final EndpointInfo info = find(client.getEndpoints(), EndpointRegistry.IS_READY);

			// Assert
			assertFalse(info.isAvailable(), "isReady is client-only in this registry");
		}

		@Test
		@DisplayName("returns endpoint refusals over the wire")
		void refusalTravelsOverTheWire()
		{
			// Act
			final HarnessFailure refusal = refusalOf(client::isReady);

			// Assert
			assertEquals(EndpointRegistry.IS_READY, refusal.getEndpoint(), "The refusal must name isReady");
		}

		@Test
		@DisplayName("returns screen endpoint refusals over the wire")
		void screenEndpointRefusalTravelsOverTheWire()
		{
			// Act
			final HarnessFailure refusal = refusalOf(client::getScreen);

			// Assert
			assertEquals(EndpointRegistry.GET_SCREEN, refusal.getEndpoint(), "The refusal must name getScreen");
		}

		@Test
		@DisplayName("continues serving after a refused call")
		void availableCallsStillWorkAfterARefusal() throws TException
		{
			// Arrange
			isReadyWasRefused();

			// Act
			final String phase = client.getStatus().getPhase();

			// Assert
			assertNotNull(phase, "getStatus must still answer on the same connection");
		}

		private boolean isReadyWasRefused() throws TException
		{
			try
			{
				client.isReady();
				return false;
			} catch (HarnessFailure refusal)
			{
				return true;
			}
		}

		private EndpointRegistry wireRegistry()
		{
			return new EndpointRegistry(Arrays.asList(
					new EndpointDefinition(EndpointRegistry.IS_READY, "ready", CLIENT_ONLY),
					new EndpointDefinition(EndpointRegistry.GET_STATUS, "status", EVERYWHERE),
					new EndpointDefinition(EndpointRegistry.GET_CURRENT_PLAYER_WORLD, "player world", CLIENT_ONLY),
					new EndpointDefinition(EndpointRegistry.GET_WORLD_INFO, "world info", SERVER_WORLDS),
					new EndpointDefinition(EndpointRegistry.GET_WORLDS, "world list", SERVER_WORLDS),
					new EndpointDefinition(EndpointRegistry.SET_GAME_RULE, "set game rule", SERVER_WORLDS),
					new EndpointDefinition(EndpointRegistry.GET_REGISTERED_BLOCK, "block info", EVERYWHERE),
					new EndpointDefinition(EndpointRegistry.GET_REGISTERED_BLOCKS, "block list", EVERYWHERE),
					new EndpointDefinition(EndpointRegistry.GET_REGISTERED_ITEM, "item info", EVERYWHERE),
					new EndpointDefinition(EndpointRegistry.GET_REGISTERED_ITEMS, "item list", EVERYWHERE),
					new EndpointDefinition(EndpointRegistry.GET_REGISTERED_ENTITY, "entity type info", EVERYWHERE),
					new EndpointDefinition(EndpointRegistry.GET_REGISTERED_ENTITIES, "entity type list", EVERYWHERE),
					new EndpointDefinition(EndpointRegistry.GET_SCREEN, "screen", CLIENT_ONLY),
					new EndpointDefinition(EndpointRegistry.GET_ENDPOINTS, "list", EVERYWHERE)));
		}
	}
}
