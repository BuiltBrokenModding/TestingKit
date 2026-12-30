package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.builtbroken.mc.testing.harness.thrift.BlockInfo;
import com.builtbroken.mc.testing.harness.thrift.BlockPosition;
import com.builtbroken.mc.testing.harness.thrift.BlockScanRequest;
import com.builtbroken.mc.testing.harness.thrift.BlockScanResult;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.registry.Bootstrap;
import net.minecraft.world.World;
import net.minecraft.world.chunk.AbstractChunkProvider;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.IChunk;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The mock world is air apart from stone at x 1 and 2, and only has chunk 0, 0.
 */
@DisplayName("Block scanner")
@SuppressWarnings("PMD.CloseResource") // A mock world holds nothing to close
class BlockScannerTest
{
	private World world;

	@BeforeAll
	static void registerMinecraft()
	{
		Bootstrap.register();
	}

	@BeforeEach
	void createWorld()
	{
		world = mock(World.class);
		final AbstractChunkProvider chunks = mock(AbstractChunkProvider.class);
		when(chunks.getChunk(0, 0, ChunkStatus.FULL, false)).thenReturn(mock(IChunk.class));
		when(world.getChunkProvider()).thenReturn(chunks);
		when(world.getBlockState(any())).thenAnswer(invocation ->
		{
			final int x = invocation.<BlockPos>getArgument(0).getX();
			return x == 1 || x == 2 ? Blocks.STONE.getDefaultState() : Blocks.AIR.getDefaultState();
		});
	}

	@Test
	@DisplayName("skips air and reports the matches in order")
	void skipsAir()
	{
		// Act
		final BlockScanResult result = BlockScanner.scan(world, request(3, 0));

		// Assert
		assertEquals(Arrays.asList(1, 2), xOf(result), "Only the stone must be returned");
	}

	@Test
	@DisplayName("includes air when asked")
	void includesAir()
	{
		// Act
		final BlockScanResult result = BlockScanner.scan(world, request(3, 0).setIncludeAir(true));

		// Assert
		assertEquals(Arrays.asList(0, 1, 2, 3), xOf(result), "Every position must be returned");
	}

	@Test
	@DisplayName("matches keys without a namespace")
	void matchesShortKeys()
	{
		// Act
		final BlockScanResult result = BlockScanner.scan(world,
				request(3, 0).setKeys(Collections.singletonList("air")));

		// Assert
		assertEquals(Arrays.asList(0, 3), xOf(result), "Asking for air must return air");
	}

	@Test
	@DisplayName("requires every requested property")
	void filtersByProperty()
	{
		// Act
		final BlockScanResult result = BlockScanner.scan(world,
				request(3, 0).setProperties(Collections.singletonMap("facing", "north")));

		// Assert
		assertEquals(Collections.emptyList(), result.getBlocks(), "Stone has no facing property");
	}

	@Test
	@DisplayName("flags results cut off by the maximum")
	void truncates()
	{
		// Act
		final BlockScanResult result = BlockScanner.scan(world, request(3, 0).setMaxResults(1));

		// Assert
		assertEquals(Arrays.asList(1, true), Arrays.asList(result.getBlocksSize(), result.isTruncated()),
				"One block and the truncation flag are expected");
	}

	@Test
	@DisplayName("counts unloaded positions instead of reading them")
	void countsUnloaded()
	{
		// Act: x 16 to 17 is in the next chunk
		final BlockScanResult result = BlockScanner.scan(world, request(17, 0));

		// Assert
		assertEquals(Arrays.asList(16, 2), Arrays.asList(result.getScanned(), result.getUnloaded()),
				"The second chunk is not loaded");
	}

	private static BlockScanRequest request(int firstX, int lastX)
	{
		return new BlockScanRequest(new BlockPosition(firstX, 4, 0), new BlockPosition(lastX, 4, 0));
	}

	private static List<Integer> xOf(BlockScanResult result)
	{
		return result.getBlocks().stream().map(BlockInfo::getPosition).map(BlockPosition::getX)
				.collect(Collectors.toList());
	}
}
