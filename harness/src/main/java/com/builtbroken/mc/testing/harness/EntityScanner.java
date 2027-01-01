package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.EntityInfo;
import com.builtbroken.mc.testing.harness.thrift.EntityScanRequest;
import com.builtbroken.mc.testing.harness.thrift.EntityScanResult;
import com.builtbroken.mc.testing.harness.thrift.Vec3d;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

/**
 * Searches a box of a world for entities. Must be called on the thread that
 * owns the world. The request must already be within the size limits.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
@SuppressWarnings("PMD.DataflowAnomalyAnalysis") // Reports the running counts of the search
final class EntityScanner
{
	private static final int CHUNK_SHIFT = 4;

	/**
	 * @param describe
	 *            copies an entity into the wire type
	 */
	static EntityScanResult scan(World world, EntityScanRequest request, Function<Entity, EntityInfo> describe)
	{
		final Vec3d start = request.getStart();
		final Vec3d end = request.getEnd();
		final AxisAlignedBB box = new AxisAlignedBB(start.getX(), start.getY(), start.getZ(), end.getX(), end.getY(),
				end.getZ());
		// Grown, as the world only finds bounding boxes that overlap and not ones that
		// merely touch
		final List<EntityInfo> inside = world.getEntitiesWithinAABB(Entity.class, box.grow(1), entity -> true).stream()
				.map(describe).filter(info -> contains(box, info.getPosition())).collect(Collectors.toList());
		final List<EntityInfo> matches = matches(inside, request);
		final int maxResults = request.isSetMaxResults() ? request.getMaxResults() : BlockScanner.DEFAULT_MAX_RESULTS;
		final boolean truncated = matches.size() > maxResults;
		return new EntityScanResult().setEntities(truncated ? matches.subList(0, maxResults) : matches)
				.setScanned(inside.size()).setUnloadedChunks(unloadedChunks(world, box)).setTruncated(truncated);
	}

	/** @return the entities passing every filter, nearest to the center first */
	private static List<EntityInfo> matches(List<EntityInfo> entities, EntityScanRequest request)
	{
		final Set<String> keys = request.isSetKeys()
				? BlockScanner.registryNames(request.getKeys())
				: Collections.emptySet();
		final List<String> names = request.isSetNames() ? request.getNames() : Collections.emptyList();
		final Map<String, String> properties = request.isSetProperties()
				? request.getProperties()
				: Collections.emptyMap();
		final Comparator<EntityInfo> nearest = Comparator
				.comparingDouble(info -> distanceSquared(info.getPosition(), request));
		return entities.stream().filter(info -> keys.isEmpty() || keys.contains(info.getKey()))
				.filter(info -> names.isEmpty() || names.contains(info.getName()))
				.filter(info -> properties.isEmpty()
						|| info.getProperties().entrySet().containsAll(properties.entrySet()))
				.sorted(nearest.thenComparingInt(EntityInfo::getEntityId)).collect(Collectors.toList());
	}

	/** Includes every face of the box, unlike {@link AxisAlignedBB#contains}. */
	private static boolean contains(AxisAlignedBB box, Vec3d position)
	{
		return position.getX() >= box.minX && position.getX() <= box.maxX && position.getY() >= box.minY
				&& position.getY() <= box.maxY && position.getZ() >= box.minZ && position.getZ() <= box.maxZ;
	}

	private static double distanceSquared(Vec3d position, EntityScanRequest request)
	{
		final double x = position.getX() - (request.getStart().getX() + request.getEnd().getX()) / 2;
		final double y = position.getY() - (request.getStart().getY() + request.getEnd().getY()) / 2;
		final double z = position.getZ() - (request.getStart().getZ() + request.getEnd().getZ()) / 2;
		return x * x + y * y + z * z;
	}

	private static int unloadedChunks(World world, AxisAlignedBB box)
	{
		int unloaded = 0;
		for (int x = chunk(box.minX); x <= chunk(box.maxX); x++)
		{
			for (int z = chunk(box.minZ); z <= chunk(box.maxZ); z++)
			{
				if (!BlockInspector.isLoaded(world, new BlockPos(x << CHUNK_SHIFT, 0, z << CHUNK_SHIFT)))
				{
					unloaded++;
				}
			}
		}
		return unloaded;
	}

	private static int chunk(double coordinate)
	{
		return MathHelper.floor(coordinate) >> CHUNK_SHIFT;
	}
}
