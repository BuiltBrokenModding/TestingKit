package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.BlockInfo;
import com.builtbroken.mc.testing.harness.thrift.BlockScanRequest;
import com.builtbroken.mc.testing.harness.thrift.BlockScanResult;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Searches an area of a world for blocks. Must be called on the thread that
 * owns the world. The request must already be within the size limits.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
@SuppressWarnings("PMD.DataflowAnomalyAnalysis") // Reports the running counts of the search
final class BlockScanner
{
	static final int DEFAULT_MAX_RESULTS = 1024;

	static BlockScanResult scan(World world, BlockScanRequest request)
	{
		final Set<String> keys = request.isSetKeys() ? registryNames(request.getKeys()) : Collections.emptySet();
		final Map<String, String> properties = request.isSetProperties()
				? request.getProperties()
				: Collections.emptyMap();
		final int maxResults = request.isSetMaxResults() ? request.getMaxResults() : DEFAULT_MAX_RESULTS;
		final List<BlockInfo> blocks = new ArrayList<>();
		final BlockScanResult result = new BlockScanResult().setBlocks(blocks);
		int scanned = 0;
		int unloaded = 0;
		boolean truncated = false;
		for (BlockPos position : positions(request))
		{
			if (!BlockInspector.isLoaded(world, position))
			{
				unloaded++;
				continue;
			}
			scanned++;
			final BlockState state = world.getBlockState(position);
			if (matches(state, world, position, keys, request.isIncludeAir())
					&& BlockInspector.properties(state).entrySet().containsAll(properties.entrySet()))
			{
				if (blocks.size() < maxResults)
				{
					blocks.add(BlockInspector.describe(world, position));
				} else
				{
					truncated = true;
				}
			}
		}
		return result.setScanned(scanned).setUnloaded(unloaded).setTruncated(truncated);
	}

	/** @return every position between the corners, ordered by y, then z, then x */
	private static List<BlockPos> positions(BlockScanRequest request)
	{
		final List<BlockPos> positions = new ArrayList<>();
		for (int y : range(request.getStart().getY(), request.getEnd().getY()))
		{
			for (int z : range(request.getStart().getZ(), request.getEnd().getZ()))
			{
				for (int x : range(request.getStart().getX(), request.getEnd().getX()))
				{
					positions.add(new BlockPos(x, y, z));
				}
			}
		}
		return positions;
	}

	private static int[] range(int first, int second)
	{
		return IntStream.rangeClosed(Math.min(first, second), Math.max(first, second)).toArray();
	}

	/** @return the keys with the minecraft namespace added where it was left out */
	static Set<String> registryNames(List<String> keys)
	{
		return keys.stream().map(key -> key.indexOf(':') < 0 ? "minecraft:" + key : key).collect(Collectors.toSet());
	}

	private static boolean matches(BlockState state, World world, BlockPos position, Set<String> keys,
			boolean includeAir)
	{
		if (keys.isEmpty())
		{
			return includeAir || !state.isAir(world, position);
		}
		return keys.contains(BlockInspector.key(state));
	}
}
