package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.builtbroken.mc.testing.harness.thrift.EntityScanRequest;
import com.builtbroken.mc.testing.harness.thrift.EntityScanResult;
import com.builtbroken.mc.testing.harness.thrift.HarnessFailure;
import com.builtbroken.mc.testing.harness.thrift.Vec3d;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.Arrays;
import java.util.EnumSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("Harness scanEntities call")
class HarnessEntityScanTest
{
	private static final String OVERWORLD = "minecraft:overworld";
	private static final Vec3d ORIGIN = new Vec3d(0, 0, 0);

	private final EnvironmentProbe probe = mock(EnvironmentProbe.class);
	private final HarnessServiceHandler handler = new HarnessServiceHandler(new GameLoadState(), new GamePhaseTracker(),
			probe);

	@Test
	@DisplayName("passes the request and target to the probe")
	void passesTheRequest() throws Exception
	{
		// Arrange
		when(probe.activeEnvironments()).thenReturn(EnumSet.of(HarnessEnvironment.DEDICATED_SERVER));
		final EntityScanRequest request = new EntityScanRequest(ORIGIN, new Vec3d(512, 256, -512))
				.setDimensionId(OVERWORLD);
		final EntityScanResult reply = new EntityScanResult().setScanned(3);
		when(probe.scanEntities(request, new WorldTarget(null, OVERWORLD))).thenReturn(reply);

		// Act
		final EntityScanResult result = handler.scanEntities(request);

		// Assert
		verify(probe).scanEntities(request, new WorldTarget(null, OVERWORLD));
		assertEquals(reply, result, "The probe's result must be returned");
	}

	@ParameterizedTest(name = "end {0}, {1}, {2}, maxResults {3}")
	@CsvSource(
	{"513, 0, 0, 1", "0, 0, -513, 1", "NaN, 0, 0, 1", "0, Infinity, 0, 1", "0, -1e300, 0, 1", "1, 1, 1, 0",
			"1, 1, 1, 32769"})
	@DisplayName("rejects oversized boxes, coordinates outside the world and result limits")
	void rejectsInvalidRequests(double x, double y, double z, int maxResults)
	{
		// Arrange
		when(probe.activeEnvironments()).thenReturn(EnumSet.of(HarnessEnvironment.CLIENT));
		final EntityScanRequest request = new EntityScanRequest(ORIGIN, new Vec3d(x, y, z)).setMaxResults(maxResults);

		// Act and assert
		assertRefused(request);
	}

	@Test
	@DisplayName("requires both corners")
	void requiresCorners()
	{
		// Arrange
		when(probe.activeEnvironments()).thenReturn(EnumSet.of(HarnessEnvironment.CLIENT));

		// Act and assert
		assertRefused(new EntityScanRequest().setStart(ORIGIN));
	}

	private void assertRefused(EntityScanRequest request)
	{
		final HarnessFailure failure = assertThrows(HarnessFailure.class, () -> handler.scanEntities(request),
				"The request must be rejected");
		assertEquals(Arrays.asList(EndpointRegistry.SCAN_ENTITIES, harnessConstants.ERROR_REQUEST_INVALID),
				Arrays.asList(failure.getEndpoint(), failure.getError().getKey()), "Wrong refusal");
	}
}
