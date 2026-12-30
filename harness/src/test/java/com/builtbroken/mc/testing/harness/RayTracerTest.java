package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import net.minecraft.util.math.Vec3d;
import net.minecraft.util.registry.Bootstrap;
import net.minecraft.world.World;
import net.minecraft.world.chunk.AbstractChunkProvider;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.IChunk;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("Ray tracer")
class RayTracerTest
{
	@BeforeAll
	static void registerMinecraft()
	{
		Bootstrap.register();
	}

	@ParameterizedTest(name = "yaw {0}, pitch {1} points to ({2}, {3}, {4})")
	@CsvSource(
	{"0, 0, 0, 0, 1", "90, 0, -1, 0, 0", "-90, 0, 1, 0, 0", "180, 0, 0, 0, -1", "0, 90, 0, -1, 0"})
	@DisplayName("turns look angles into a direction")
	void directionFollowsMinecraftAngles(double yaw, double pitch, double x, double y, double z)
	{
		// Act
		final Vec3d direction = RayTracer.direction(yaw, pitch);

		// Assert
		assertArrayEquals(new double[]
		{x, y, z}, new double[]
		{direction.x, direction.y, direction.z}, 1.0E-6, "The direction must follow the angles");
	}

	@Test
	@DisplayName("stops the line before a chunk that is not loaded")
	@SuppressWarnings("PMD.CloseResource") // A mock world holds nothing to close
	void stopsAtUnloadedChunks()
	{
		// Arrange: only chunk 0, 0 is loaded
		final World world = mock(World.class);
		final AbstractChunkProvider chunks = mock(AbstractChunkProvider.class);
		when(world.getChunkProvider()).thenReturn(chunks);
		when(chunks.getChunk(anyInt(), anyInt(), any(ChunkStatus.class), any(Boolean.class))).thenReturn(null);
		when(chunks.getChunk(0, 0, ChunkStatus.FULL, false)).thenReturn(mock(IChunk.class));

		// Act: east from the middle of the chunk, 8 blocks from its edge
		final double distance = RayTracer.loadedDistance(world, new Vec3d(8, 5, 8), new Vec3d(1, 0, 0), 40);

		// Assert
		assertEquals(8, distance, 0.5, "The line must end at the chunk edge");
	}
}
