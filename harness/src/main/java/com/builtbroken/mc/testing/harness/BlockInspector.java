package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.BlockInfo;
import com.builtbroken.mc.testing.harness.thrift.BlockPosition;
import com.builtbroken.mc.testing.harness.thrift.Vec3d;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.block.BlockState;
import net.minecraft.state.IProperty;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.shapes.VoxelShape;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkStatus;

/**
 * Copies block state into the harness wire types, the same way for client and
 * server worlds. Must be called on the thread that owns the world. Never loads
 * chunks.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class BlockInspector
{
	static BlockInfo describe(World world, BlockPos position)
	{
		final BlockInfo info = new BlockInfo().setPosition(toWire(position)).setProperties(new TreeMap<>())
				.setTags(new java.util.ArrayList<>());
		if (!isLoaded(world, position))
		{
			return info.setLoaded(false);
		}
		final BlockState state = world.getBlockState(position);
		info.setLoaded(true).setKey(key(state)).setName(state.getBlock().getNameTextComponent().getString())
				.setProperties(properties(state))
				.setTags(state.getBlock().getTags().stream().map(String::valueOf).sorted().collect(Collectors.toList()))
				.setIsAir(state.isAir(world, position)).setIsReplaceable(state.getMaterial().isReplaceable())
				.setHasTileEntity(state.hasTileEntity()).setHardness(state.getBlockHardness(world, position));
		final VoxelShape shape = state.getShape(world, position);
		if (!shape.isEmpty())
		{
			info.setAimPoint(aimPoint(position, shape.toBoundingBoxList()));
		}
		return info;
	}

	/**
	 * Asks for the chunk itself, as {@code World.isBlockLoaded} is also true for
	 * chunks a client world does not have.
	 */
	static boolean isLoaded(World world, BlockPos position)
	{
		return world.getChunkProvider().getChunk(position.getX() >> 4, position.getZ() >> 4, ChunkStatus.FULL,
				false) != null;
	}

	static String key(BlockState state)
	{
		return String.valueOf(state.getBlock().getRegistryName());
	}

	static Map<String, String> properties(BlockState state)
	{
		final Map<String, String> properties = new TreeMap<>();
		for (IProperty<?> property : state.getProperties())
		{
			properties.put(property.getName(), value(state, property));
		}
		return properties;
	}

	/**
	 * The middle of the largest box, as the middle of the whole shape can be empty
	 * space, for example with stairs.
	 *
	 * @param boxes
	 *            non-empty boxes of the shape, relative to the block
	 */
	static Vec3d aimPoint(BlockPos position, List<AxisAlignedBB> boxes)
	{
		final AxisAlignedBB box = boxes.stream().max(Comparator.comparingDouble(BlockInspector::volume)).get();
		return new Vec3d(position.getX() + (box.minX + box.maxX) / 2, position.getY() + (box.minY + box.maxY) / 2,
				position.getZ() + (box.minZ + box.maxZ) / 2);
	}

	static BlockPosition toWire(BlockPos position)
	{
		return new BlockPosition(position.getX(), position.getY(), position.getZ());
	}

	private static double volume(AxisAlignedBB box)
	{
		return (box.maxX - box.minX) * (box.maxY - box.minY) * (box.maxZ - box.minZ);
	}

	private static <T extends Comparable<T>> String value(BlockState state, IProperty<T> property)
	{
		return property.getName(state.get(property));
	}
}
