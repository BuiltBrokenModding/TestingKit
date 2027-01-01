package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.builtbroken.mc.testing.harness.thrift.BlockInfo;
import com.builtbroken.mc.testing.harness.thrift.BlockPosition;
import com.builtbroken.mc.testing.harness.thrift.BlockQuery;
import com.builtbroken.mc.testing.harness.thrift.BlockScanRequest;
import com.builtbroken.mc.testing.harness.thrift.BlockScanResult;
import com.builtbroken.mc.testing.harness.thrift.HarnessFailure;
import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import com.builtbroken.mc.testing.harness.thrift.TileEntityInfo;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("Harness block calls")
class HarnessBlockTest
{
	private static final String PLAYER_NAME = "Dev";
	private static final String OVERWORLD = "minecraft:overworld";
	private static final BlockPosition POSITION = new BlockPosition(1, 2, 3);

	private final FakeProbe probe = new FakeProbe();
	private final HarnessServiceHandler handler = new HarnessServiceHandler(new GameLoadState(), new GamePhaseTracker(),
			probe);

	@Test
	@DisplayName("a query without a target reads the local client's world")
	void noTargetReadsTheLocalWorld() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT);

		// Act
		final BlockInfo block = handler.getBlock(new BlockQuery(POSITION));

		// Assert
		assertEquals(Arrays.asList(probe.reply, new WorldTarget(null, null)), Arrays.asList(block, probe.target),
				"The local world must be read");
	}

	@Test
	@DisplayName("a dimension is read from the server")
	void dimensionReadsTheServerWorld() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.DEDICATED_SERVER);

		// Act
		handler.getBlock(new BlockQuery(POSITION).setDimensionId(OVERWORLD));

		// Assert
		assertEquals(new WorldTarget(null, OVERWORLD), probe.target, "The dimension must reach the probe");
	}

	@Test
	@DisplayName("getTileEntity reads the tile entity of the target world")
	void tileEntityReadsTheTargetWorld() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.DEDICATED_SERVER);

		// Act
		final TileEntityInfo tileEntity = handler.getTileEntity(new BlockQuery(POSITION).setDimensionId(OVERWORLD));

		// Assert
		assertEquals(Arrays.asList(probe.tileReply, new WorldTarget(null, OVERWORLD)),
				Arrays.asList(tileEntity, probe.target), "The dimension must be read");
	}

	@Test
	@DisplayName("getTileEntity rejects a player together with a dimension")
	@SuppressWarnings("PMD.DataflowAnomalyAnalysis")
	void tileEntityRejectsTwoTargets()
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.DEDICATED_SERVER);
		final BlockQuery query = new BlockQuery(POSITION).setPlayer(PLAYER_NAME).setDimensionId(OVERWORLD);

		// Act and assert
		assertRefused(EndpointRegistry.GET_TILE_ENTITY, harnessConstants.ERROR_REQUEST_INVALID,
				() -> handler.getTileEntity(query), "Only one target is allowed");
	}

	@Test
	@DisplayName("getTileEntity rejects a position outside the world")
	void tileEntityRejectsPositionsOutsideTheWorld()
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT);

		// Act and assert
		assertRefused(EndpointRegistry.GET_TILE_ENTITY, harnessConstants.ERROR_REQUEST_INVALID,
				() -> handler.getTileEntity(new BlockQuery(new BlockPosition(30_000_001, 0, 0))),
				"The position must be rejected");
	}

	@Test
	@DisplayName("a player and a dimension cannot both be given")
	@SuppressWarnings("PMD.DataflowAnomalyAnalysis")
	void rejectsTwoTargets()
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.DEDICATED_SERVER);
		final BlockQuery query = new BlockQuery(POSITION).setPlayer(PLAYER_NAME).setDimensionId(OVERWORLD);

		// Act and assert
		assertRefused(EndpointRegistry.GET_BLOCK, harnessConstants.ERROR_REQUEST_INVALID, () -> handler.getBlock(query),
				"Only one target is allowed");
	}

	@Test
	@DisplayName("a dimension needs a server")
	void dimensionNeedsAServer()
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT);

		// Act and assert
		assertRefused(EndpointRegistry.GET_BLOCK, harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT,
				() -> handler.getBlock(new BlockQuery(POSITION).setDimensionId(OVERWORLD)),
				"Dimensions are read from a server");
	}

	@Test
	@DisplayName("a position outside the world is rejected")
	void rejectsPositionsOutsideTheWorld()
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT);

		// Act and assert
		assertRefused(EndpointRegistry.GET_BLOCK, harnessConstants.ERROR_REQUEST_INVALID,
				() -> handler.getBlock(new BlockQuery(new BlockPosition(30_000_001, 0, 0))),
				"The position must be rejected");
	}

	@Test
	@DisplayName("scanBlocks passes the request and target to the probe")
	void scanPassesTheRequest() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.DEDICATED_SERVER);
		final BlockScanRequest request = new BlockScanRequest(POSITION, POSITION).setDimensionId(OVERWORLD);

		// Act
		handler.scanBlocks(request);

		// Assert
		assertEquals(Arrays.asList(request, new WorldTarget(null, OVERWORLD)),
				Arrays.asList(probe.scanned, probe.target), "The request must reach the probe");
	}

	@ParameterizedTest(name = "end x {0}, maxResults {1}")
	@CsvSource(
	{"32769, 1", "2147483647, 1", "1, 0", "1, 32769"})
	@DisplayName("scanBlocks rejects oversized areas and result limits")
	@SuppressWarnings("PMD.DataflowAnomalyAnalysis")
	void scanRejectsOversizedRequests(int endX, int maxResults)
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT);
		final BlockScanRequest request = new BlockScanRequest(POSITION,
				new BlockPosition(endX, POSITION.getY(), POSITION.getZ())).setMaxResults(maxResults);

		// Act and assert
		assertRefused(EndpointRegistry.SCAN_BLOCKS, harnessConstants.ERROR_REQUEST_INVALID,
				() -> handler.scanBlocks(request), "The request must be rejected");
	}

	private static void assertRefused(String endpoint, String key, Executable call, String message)
	{
		final HarnessFailure failure = assertThrows(HarnessFailure.class, call, message);
		assertEquals(Arrays.asList(endpoint, key), Arrays.asList(failure.getEndpoint(), failure.getError().getKey()),
				message);
	}

	private static class FakeProbe implements EnvironmentProbe
	{
		private BlockScanRequest scanned;
		private final BlockInfo reply = new BlockInfo(POSITION, true, Collections.emptyMap(), Collections.emptyList())
				.setKey("minecraft:stone");
		private final TileEntityInfo tileReply = new TileEntityInfo("ExampleTileEntity", false);
		private Set<HarnessEnvironment> environments;
		private WorldTarget target;

		@Override
		public Set<HarnessEnvironment> activeEnvironments()
		{
			return environments;
		}

		@Override
		public BlockInfo block(BlockPosition position, WorldTarget worldTarget)
		{
			target = worldTarget;
			return reply;
		}

		@Override
		public TileEntityInfo tileEntity(BlockPosition position, WorldTarget worldTarget)
		{
			target = worldTarget;
			return tileReply;
		}

		@Override
		public BlockScanResult scanBlocks(BlockScanRequest request, WorldTarget worldTarget)
		{
			scanned = request;
			target = worldTarget;
			return new BlockScanResult(Collections.emptyList(), 1, 0, false);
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
