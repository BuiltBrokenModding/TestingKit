package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.builtbroken.mc.testing.harness.thrift.EntityInfo;
import com.builtbroken.mc.testing.harness.thrift.HarnessFailure;
import com.builtbroken.mc.testing.harness.thrift.HarnessService;
import com.builtbroken.mc.testing.harness.thrift.OperationResult;
import com.builtbroken.mc.testing.harness.thrift.OperationState;
import com.builtbroken.mc.testing.harness.thrift.PlayerInfo;
import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import com.builtbroken.mc.testing.harness.thrift.Vec3d;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.net.InetAddress;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import org.apache.thrift.TException;
import org.apache.thrift.transport.TSocket;
import org.apache.thrift.transport.TTransport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Harness entity and player calls")
class HarnessPlayerTest
{
	private static final String PLAYER_NAME = "Dev";
	private static final Set<HarnessEnvironment> CLIENT = EnumSet.of(HarnessEnvironment.CLIENT);
	private static final Set<HarnessEnvironment> HOSTING_CLIENT = EnumSet.of(HarnessEnvironment.CLIENT,
			HarnessEnvironment.LAN_SERVER);
	private static final Set<HarnessEnvironment> DEDICATED = EnumSet.of(HarnessEnvironment.DEDICATED_SERVER);
	private static final Vec3d TARGET = new Vec3d(10.5, 64, -3.5);
	private static final List<String> ALL_CALLS = Arrays.asList(EndpointRegistry.GET_ENTITY,
			EndpointRegistry.GET_PLAYER, EndpointRegistry.TELEPORT_PLAYER);

	private final FakeProbe probe = new FakeProbe();
	private final HarnessServiceHandler handler = new HarnessServiceHandler(loadedState(), new GamePhaseTracker(),
			probe);

	@ParameterizedTest(name = "\"{0}\"")
	@NullSource
	@ValueSource(strings =
	{"", "  "})
	@DisplayName("a blank identifier reads the local client player")
	void blankIdentifierMeansTheLocalPlayer(String blank) throws Exception
	{
		// Arrange
		probe.environments = CLIENT;

		// Act
		handler.getPlayer(blank);

		// Assert
		assertNull(probe.requested, "The probe must be asked for the local player");
	}

	@Test
	@DisplayName("getEntity returns what the probe read for the identifier")
	void getEntityReturnsTheProbeEntity() throws Exception
	{
		// Arrange
		probe.environments = DEDICATED;

		// Act and assert
		assertEquals(Arrays.asList(probe.entityReply, PLAYER_NAME),
				Arrays.asList(handler.getEntity(PLAYER_NAME), probe.requested),
				"The probe entity for the identifier must be returned");
	}

	@Test
	@DisplayName("getPlayer returns what the probe read for the identifier")
	void getPlayerReturnsTheProbePlayer() throws Exception
	{
		// Arrange
		probe.environments = DEDICATED;

		// Act and assert
		assertEquals(Arrays.asList(probe.playerReply, PLAYER_NAME),
				Arrays.asList(handler.getPlayer(PLAYER_NAME), probe.requested),
				"The probe player for the identifier must be returned");
	}

	@Test
	@DisplayName("teleportPlayer passes the position and player to the probe and returns the moved player")
	void teleportPassesPositionAndPlayer() throws Exception
	{
		// Arrange
		probe.environments = DEDICATED;

		// Act
		final OperationResult result = handler.teleportPlayer(TARGET, PLAYER_NAME, 0);

		// Assert
		assertEquals(Arrays.asList(TARGET, PLAYER_NAME, OperationState.SUCCEEDED, probe.playerReply),
				Arrays.asList(probe.teleportedTo, probe.requested, result.getState(), result.getPayload().getPlayer()),
				"The probe must move the named player to the position and the moved player must be returned");
	}

	@Test
	@DisplayName("reading the local player is refused on a dedicated server")
	void localPlayerNeedsAClient()
	{
		// Arrange
		probe.environments = DEDICATED;

		// Act
		final List<String> refused = Arrays.asList(refusedCall(() -> handler.getEntity("")),
				refusedCall(() -> handler.getPlayer("")), refusedCall(() -> handler.teleportPlayer(TARGET, "", 0)));

		// Assert
		assertEquals(ALL_CALLS, refused, "Each call needs a client for the local player");
	}

	@Test
	@DisplayName("named targets and teleports are refused without a server")
	void serverTargetsNeedAServer()
	{
		// Arrange
		probe.environments = CLIENT;

		// Act
		final List<String> refused = Arrays.asList(refusedCall(() -> handler.getEntity(PLAYER_NAME)),
				refusedCall(() -> handler.getPlayer(PLAYER_NAME)),
				refusedCall(() -> handler.teleportPlayer(TARGET, "", 0)));

		// Assert
		assertEquals(ALL_CALLS, refused, "Each call needs a server");
	}

	@Test
	@DisplayName("a client hosting a world can teleport its local player")
	void hostingClientTeleportsTheLocalPlayer() throws Exception
	{
		// Arrange
		probe.environments = HOSTING_CLIENT;

		// Act
		handler.teleportPlayer(TARGET, "", 0);

		// Assert
		assertEquals(Arrays.asList(TARGET, null), Arrays.asList(probe.teleportedTo, probe.requested),
				"The local player must be moved to the position");
	}

	@ParameterizedTest(name = "{0}, {1}, {2}")
	@CsvSource(
	{"NaN, 0, 0", "0, Infinity, 0", "0, 0, -Infinity", "30000001, 0, 0", "0, 0, -30000001"})
	@DisplayName("teleportPlayer rejects positions outside the world")
	void teleportRejectsInvalidPositions(double x, double y, double z)
	{
		// Arrange
		probe.environments = DEDICATED;

		// Act and assert
		assertInvalidTeleport(() -> handler.teleportPlayer(new Vec3d(x, y, z), PLAYER_NAME, 0),
				"The position must be rejected");
	}

	@Test
	@DisplayName("teleportPlayer rejects a missing position")
	void teleportRejectsMissingPosition()
	{
		// Arrange
		probe.environments = DEDICATED;

		// Act and assert
		assertInvalidTeleport(() -> handler.teleportPlayer(null, PLAYER_NAME, 0), "A position is required");
	}

	private static String refusedCall(Executable call)
	{
		final HarnessFailure failure = assertThrows(HarnessFailure.class, call, "The call must be refused");
		assertEquals(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT, failure.getError().getKey(),
				"The call must be refused for its environment");
		return failure.getEndpoint();
	}

	private static void assertInvalidTeleport(Executable call, String message)
	{
		final HarnessFailure failure = assertThrows(HarnessFailure.class, call, message);
		assertEquals(Arrays.asList(EndpointRegistry.TELEPORT_PLAYER, harnessConstants.ERROR_REQUEST_INVALID),
				Arrays.asList(failure.getEndpoint(), failure.getError().getKey()), message);
	}

	private static GameLoadState loadedState()
	{
		final GameLoadState state = new GameLoadState();
		state.markLoaded();
		return state;
	}

	@Nested
	@Tag("integration")
	@DisplayName("over the Thrift wire")
	class WireTest
	{
		private final HarnessThriftServer server;
		private final TTransport transport;
		private final HarnessService.Client client;

		WireTest() throws Exception
		{
			probe.environments = DEDICATED;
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
		@DisplayName("returns the whole player")
		void playerSurvivesARoundTrip() throws TException
		{
			// Act
			final PlayerInfo teleported = client.teleportPlayer(TARGET, PLAYER_NAME, 1000).getPayload().getPlayer();

			// Assert
			assertEquals(probe.playerReply, teleported, "The whole player must survive a round trip");
		}

		@Test
		@DisplayName("reports an invalid request")
		void invalidRequestTravelsOverTheWire()
		{
			assertInvalidTeleport(() -> client.teleportPlayer(new Vec3d(Double.NaN, 0, 0), PLAYER_NAME, 1000),
					"The refusal must reach the client as an invalid request");
		}
	}

	private static class FakeProbe implements EnvironmentProbe
	{
		private final EntityInfo entityReply = new EntityInfo().setUuid("069a79f4-44e9-4726-a5be-fca90e38aaf5")
				.setEntityId(7).setKey("minecraft:player").setName(PLAYER_NAME).setPosition(TARGET).setYaw(90)
				.setPitch(-10).setDimensionId("minecraft:overworld").setIsAlive(true).setIsGrounded(true)
				.setIsFlying(true).setProperties(Collections.singletonMap("health", "20.0"));
		private final PlayerInfo playerReply = new PlayerInfo().setEntity(entityReply).setName(PLAYER_NAME)
				.setGameMode("creative").setFoodLevel(20).setSaturation(5).setExperienceLevel(3).setSelectedSlot(2)
				.setIsFlying(true).setHealth(20).setMaxHealth(20);
		private Set<HarnessEnvironment> environments;
		private String requested;
		private Vec3d teleportedTo;

		@Override
		public Set<HarnessEnvironment> activeEnvironments()
		{
			return environments;
		}

		@Override
		public EntityInfo entity(String identifier)
		{
			requested = identifier;
			return entityReply;
		}

		@Override
		public PlayerInfo player(String identifier)
		{
			requested = identifier;
			return playerReply;
		}

		@Override
		public CompletableFuture<PlayerInfo> teleportPlayer(Vec3d position, String identifier)
		{
			teleportedTo = position;
			requested = identifier;
			return CompletableFuture.completedFuture(playerReply);
		}

		@Override
		public String side()
		{
			return "CLIENT";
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
	}
}
