package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.builtbroken.mc.testing.harness.thrift.AimAtRequest;
import com.builtbroken.mc.testing.harness.thrift.AimRequest;
import com.builtbroken.mc.testing.harness.thrift.HarnessFailure;
import com.builtbroken.mc.testing.harness.thrift.HitType;
import com.builtbroken.mc.testing.harness.thrift.OperationResult;
import com.builtbroken.mc.testing.harness.thrift.OperationState;
import com.builtbroken.mc.testing.harness.thrift.RaytraceRequest;
import com.builtbroken.mc.testing.harness.thrift.RaytraceResult;
import com.builtbroken.mc.testing.harness.thrift.PlayerAim;
import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import com.builtbroken.mc.testing.harness.thrift.Vec3d;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("Harness aim calls")
class HarnessAimTest
{
	private static final String PLAYER_NAME = "Dev";

	private final FakeProbe probe = new FakeProbe();
	private final HarnessServiceHandler handler = new HarnessServiceHandler(loadedState(), new GamePhaseTracker(),
			probe);

	@Test
	@DisplayName("getPlayerAim returns what the probe read for the player")
	void getPlayerAimReturnsTheProbeAim() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.DEDICATED_SERVER);

		// Act and assert
		assertEquals(Arrays.asList(probe.aimReply, PLAYER_NAME),
				Arrays.asList(handler.getPlayerAim(PLAYER_NAME), probe.requested),
				"The probe aim for the player must be returned");
	}

	@Test
	@DisplayName("a blank player reads the local client player")
	void blankPlayerMeansTheLocalPlayer() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT);

		// Act
		handler.getPlayerAim("");

		// Assert
		assertNull(probe.requested, "The probe must be asked for the local player");
	}

	@Test
	@DisplayName("reading the local aim is refused on a dedicated server")
	void localAimNeedsAClient()
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.DEDICATED_SERVER);

		// Act and assert
		assertRefused(EndpointRegistry.GET_PLAYER_AIM, harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT,
				() -> handler.getPlayerAim(""), "The local player needs a client");
	}

	@Test
	@DisplayName("setPlayerAim passes the angles, duration and player to the probe")
	void setPlayerAimPassesTheRequest() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.DEDICATED_SERVER);

		// Act
		final OperationResult result = handler
				.setPlayerAim(new AimRequest(45, -30).setPlayer(PLAYER_NAME).setDurationTicks(10), 0);

		// Assert
		assertEquals(Arrays.asList(new AimAngles(45, -30), 10, PLAYER_NAME, OperationState.SUCCEEDED, probe.aimReply),
				Arrays.asList(probe.angles, probe.durationTicks, probe.requested, result.getState(),
						result.getPayload().getAim()),
				"The request must reach the probe and the new aim must be returned");
	}

	@ParameterizedTest(name = "yaw {0}, pitch {1}, {2} ticks")
	@CsvSource(
	{"NaN, 0, 0", "Infinity, 0, 0", "0, NaN, 0", "0, 90.5, 0", "0, -91, 0", "0, 0, -1", "0, 0, 201"})
	@DisplayName("setPlayerAim rejects invalid angles and durations")
	void setPlayerAimRejectsInvalidRequests(double yaw, double pitch, int durationTicks)
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT);

		// Act and assert
		assertRefused(EndpointRegistry.SET_PLAYER_AIM, harnessConstants.ERROR_REQUEST_INVALID,
				() -> handler.setPlayerAim(new AimRequest(yaw, pitch).setDurationTicks(durationTicks), 0),
				"The request must be rejected");
	}

	@Test
	@DisplayName("aimAt turns the player from their eyes towards the target")
	void aimAtTurnsTowardsTheTarget() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.DEDICATED_SERVER);
		final Vec3d eye = probe.aimReply.getEyePosition();

		// Act
		final OperationResult result = handler
				.aimAt(new AimAtRequest(new Vec3d(eye.getX(), eye.getY(), eye.getZ() + 3)).setPlayer(PLAYER_NAME), 0);

		// Assert
		assertEquals(Arrays.asList(new AimAngles(0, 0), PLAYER_NAME, OperationState.SUCCEEDED, probe.aimReply),
				Arrays.asList(probe.angles, probe.requested, result.getState(), result.getPayload().getAim()),
				"The player must look south at eye height and the new aim must be returned");
	}

	@Test
	@DisplayName("aimAt rejects a target that is not finite")
	void aimAtRejectsInvalidTargets()
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT);

		// Act and assert
		assertRefused(EndpointRegistry.AIM_AT, harnessConstants.ERROR_REQUEST_INVALID,
				() -> handler.aimAt(new AimAtRequest(new Vec3d(Double.NaN, 0, 0)), 0), "The target must be rejected");
	}

	@Test
	@DisplayName("raytrace passes the request and player to the probe")
	void raytracePassesTheRequest() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.DEDICATED_SERVER);
		final RaytraceRequest request = new RaytraceRequest().setPlayer(PLAYER_NAME).setPitch(30);

		// Act
		handler.raytrace(request);

		// Assert
		assertEquals(Arrays.asList(request, PLAYER_NAME), Arrays.asList(probe.traced, probe.requested),
				"The request must reach the probe");
	}

	@ParameterizedTest(name = "yaw {0}, pitch {1}, distance {2}")
	@CsvSource(
	{"NaN, 0, 5", "0, 91, 5", "0, NaN, 5", "0, 0, 0", "0, 0, 128.5", "0, 0, NaN"})
	@DisplayName("raytrace rejects invalid angles and distances")
	@SuppressWarnings("PMD.DataflowAnomalyAnalysis")
	void raytraceRejectsInvalidRequests(double yaw, double pitch, double distance)
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT);
		final RaytraceRequest request = new RaytraceRequest().setYaw(yaw).setPitch(pitch).setDistance(distance);

		// Act and assert
		assertRefused(EndpointRegistry.RAYTRACE, harnessConstants.ERROR_REQUEST_INVALID,
				() -> handler.raytrace(request), "The request must be rejected");
	}

	private static void assertRefused(String endpoint, String key, Executable call, String message)
	{
		final HarnessFailure failure = assertThrows(HarnessFailure.class, call, message);
		assertEquals(Arrays.asList(endpoint, key), Arrays.asList(failure.getEndpoint(), failure.getError().getKey()),
				message);
	}

	private static GameLoadState loadedState()
	{
		final GameLoadState state = new GameLoadState();
		state.markLoaded();
		return state;
	}

	private static class FakeProbe implements EnvironmentProbe
	{
		private RaytraceRequest traced;
		private AimAngles angles;
		private int durationTicks;
		private final PlayerAim aimReply = new PlayerAim().setYaw(90).setPitch(15)
				.setEyePosition(new Vec3d(0.5, 65.62, 0.5)).setReach(5);
		private Set<HarnessEnvironment> environments;
		private String requested;

		@Override
		public Set<HarnessEnvironment> activeEnvironments()
		{
			return environments;
		}

		@Override
		public PlayerAim playerAim(String player)
		{
			requested = player;
			return aimReply;
		}

		@Override
		public CompletableFuture<PlayerAim> turnPlayer(Function<Vec3d, AimAngles> target, int ticks, String player)
		{
			angles = target.apply(aimReply.getEyePosition());
			durationTicks = ticks;
			requested = player;
			return CompletableFuture.completedFuture(aimReply);
		}

		@Override
		public RaytraceResult raytrace(RaytraceRequest request, String player)
		{
			traced = request;
			requested = player;
			return new RaytraceResult(HitType.MISS, new Vec3d(0, 0, 0), 0);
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
