package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.builtbroken.mc.testing.harness.thrift.EntityInfo;
import com.builtbroken.mc.testing.harness.thrift.EntityScanRequest;
import com.builtbroken.mc.testing.harness.thrift.EntityScanResult;
import com.builtbroken.mc.testing.harness.thrift.Vec3d;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.entity.Entity;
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
 * The mock world only has chunk 0, 0 loaded, and holds a pig at x 2, a zombie
 * at x 7, a pig named Bacon at x 12 and a cow above the searched boxes.
 */
@DisplayName("Entity scanner")
@SuppressWarnings("PMD.CloseResource") // A mock world holds nothing to close
class EntityScannerTest
{
	private final Map<Entity, EntityInfo> entities = new LinkedHashMap<>();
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
		add("minecraft:pig", "Pig", 12, 4, "10.0").setName("Bacon");
		add("minecraft:zombie", "Zombie", 7, 4, "20.0");
		add("minecraft:pig", "Pig", 2, 4, "4.0");
		add("minecraft:cow", "Cow", 7, 30, "10.0");
		doReturn(new ArrayList<>(entities.keySet())).when(world).getEntitiesWithinAABB(eq(Entity.class), any(), any());
	}

	@Test
	@DisplayName("reports the entities inside the box, nearest to its center first")
	void ordersByDistance()
	{
		// Act
		final EntityScanResult result = scan(request(0, 12));

		// Assert
		assertEquals(Arrays.asList(Arrays.asList(7, 2, 12), 3), Arrays.asList(xOf(result), result.getScanned()),
				"The cow is above the box");
	}

	@Test
	@DisplayName("accepts the corners in any order")
	void acceptsReversedCorners()
	{
		// Act
		final EntityScanResult result = scan(new EntityScanRequest(new Vec3d(8, 5, 1), new Vec3d(2, 4, -1)));

		// Assert
		assertEquals(Arrays.asList(7, 2), xOf(result), "Both ends of the box are inclusive");
	}

	@Test
	@DisplayName("filters by type without a namespace")
	void filtersByKey()
	{
		// Act
		final EntityScanResult result = scan(request(0, 12).setKeys(Collections.singletonList("pig")));

		// Assert
		assertEquals(Arrays.asList(2, 12), xOf(result), "Only the pigs must be returned");
	}

	@Test
	@DisplayName("filters by name")
	void filtersByName()
	{
		// Act
		final EntityScanResult result = scan(request(0, 12).setNames(Collections.singletonList("Bacon")));

		// Assert
		assertEquals(Collections.singletonList(12), xOf(result), "Only Bacon must be returned");
	}

	@Test
	@DisplayName("requires every requested property")
	void filtersByProperty()
	{
		// Act
		final EntityScanResult result = scan(request(0, 12).setProperties(Collections.singletonMap("health", "20.0")));

		// Assert
		assertEquals(Collections.singletonList(7), xOf(result), "Only the zombie has that health");
	}

	@Test
	@DisplayName("keeps the nearest matches when the maximum cuts results off")
	void truncates()
	{
		// Act
		final EntityScanResult result = scan(request(0, 12).setMaxResults(1));

		// Assert
		assertEquals(Arrays.asList(Collections.singletonList(7), true),
				Arrays.asList(xOf(result), result.isTruncated()), "The nearest entity and the flag are expected");
	}

	@Test
	@DisplayName("counts the chunks of the box that are not loaded")
	void countsUnloadedChunks()
	{
		// Act: x 0 to 40 covers chunks 0, 1 and 2
		final EntityScanResult result = scan(request(0, 40));

		// Assert
		assertEquals(2, result.getUnloadedChunks(), "Only the first chunk is loaded");
	}

	private EntityScanResult scan(EntityScanRequest request)
	{
		return EntityScanner.scan(world, request, entities::get);
	}

	private EntityInfo add(String key, String name, int x, int y, String health)
	{
		final EntityInfo info = new EntityInfo().setEntityId(x).setKey(key).setName(name)
				.setPosition(new Vec3d(x, y, 0)).setProperties(Collections.singletonMap("health", health));
		entities.put(mock(Entity.class), info);
		return info;
	}

	private static EntityScanRequest request(int firstX, int lastX)
	{
		return new EntityScanRequest(new Vec3d(firstX, 0, 0), new Vec3d(lastX, 10, 0));
	}

	private static List<Integer> xOf(EntityScanResult result)
	{
		return result.getEntities().stream().map(entity -> (int) entity.getPosition().getX())
				.collect(Collectors.toList());
	}
}
