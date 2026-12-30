package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.builtbroken.mc.testing.harness.thrift.BlockInfo;
import com.builtbroken.mc.testing.harness.thrift.BlockPosition;
import com.builtbroken.mc.testing.harness.thrift.Vec3d;
import java.util.Arrays;
import java.util.Collections;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.registry.Bootstrap;
import net.minecraft.world.World;
import net.minecraft.world.chunk.AbstractChunkProvider;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Block inspector")
class BlockInspectorTest
{
	@BeforeAll
	static void registerMinecraft()
	{
		// ChunkStatus needs the vanilla registries
		Bootstrap.register();
	}

	@Test
	@DisplayName("an unloaded position is reported without block details")
	@SuppressWarnings("PMD.CloseResource") // A mock world holds nothing to close
	void unloadedPositionHasNoDetails()
	{
		// Arrange: like a client world, claims to be loaded but has no chunk
		final World world = mock(World.class);
		final AbstractChunkProvider chunks = mock(AbstractChunkProvider.class);
		when(world.getChunkProvider()).thenReturn(chunks);
		when(world.isBlockLoaded(new BlockPos(1, 2, 3))).thenReturn(true);

		// Act
		final BlockInfo block = BlockInspector.describe(world, new BlockPos(1, 2, 3));

		// Assert
		assertEquals(new BlockInfo(new BlockPosition(1, 2, 3), false, Collections.emptyMap(), Collections.emptyList()),
				block, "Only the position is known");
	}

	@Test
	@DisplayName("the aim point is the middle of the largest box of the shape")
	void aimPointIsInTheLargestBox()
	{
		// Act
		final Vec3d point = BlockInspector.aimPoint(new BlockPos(10, 20, 30),
				Arrays.asList(new AxisAlignedBB(0, 0.5, 0, 0.5, 1, 1), new AxisAlignedBB(0, 0, 0, 1, 0.5, 1)));

		// Assert
		assertEquals(new Vec3d(10.5, 20.25, 30.5), point, "The point must be inside a solid part of the shape");
	}
}
