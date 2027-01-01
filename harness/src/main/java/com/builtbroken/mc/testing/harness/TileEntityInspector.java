package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.BlockInfo;
import com.builtbroken.mc.testing.harness.thrift.NbtTag;
import com.builtbroken.mc.testing.harness.thrift.TileEntityInfo;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.Map;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.tileentity.ITickableTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Copies the tile entity of a block into the harness wire types. Must be called
 * on the thread that owns the world. Never loads chunks or creates tile
 * entities.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class TileEntityInspector
{
	private static final Logger LOGGER = LogManager.getLogger(TileEntityInspector.class);

	/**
	 * @param info
	 *            the block at the position, left alone when it is not loaded or has
	 *            no tile entity
	 */
	static void addTileEntity(BlockInfo info, World world, BlockPos position)
	{
		if (!info.isLoaded())
		{
			return;
		}
		final TileEntity tileEntity = find(world, position);
		if (tileEntity != null)
		{
			info.setTileEntity(describe(tileEntity));
		}
	}

	/**
	 * @return the tile entity at the position, with the NBT it saves
	 * @throws HarnessRefusal
	 *             if the chunk is not loaded, there is no tile entity or it throws
	 *             while saving
	 */
	static TileEntityInfo read(World world, BlockPos position)
	{
		if (!BlockInspector.isLoaded(world, position))
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_CHUNK_NOT_LOADED, coordinates(position), "position",
					coordinates(position));
		}
		final TileEntity tileEntity = find(world, position);
		if (tileEntity == null)
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_TILE_ENTITY_NOT_FOUND, coordinates(position), "position",
					coordinates(position));
		}
		return describe(tileEntity).setNbt(save(tileEntity, position));
	}

	private static TileEntity find(World world, BlockPos position)
	{
		// World.getTileEntity would create a missing tile entity, changing the world
		return world.getChunkAt(position).getTileEntity(position, Chunk.CreateEntityType.CHECK);
	}

	private static TileEntityInfo describe(TileEntity tileEntity)
	{
		final TileEntityInfo details = new TileEntityInfo(tileEntity.getClass().getName(),
				tileEntity instanceof ITickableTileEntity);
		final ResourceLocation key = tileEntity.getType().getRegistryName();
		if (key != null)
		{
			details.setKey(key.toString());
		}
		return details;
	}

	@SuppressWarnings("PMD.AvoidCatchingGenericException") // A mod's save code can throw anything
	private static Map<String, NbtTag> save(TileEntity tileEntity, BlockPos position)
	{
		try
		{
			return NbtConverter.convert(tileEntity.write(new CompoundNBT()));
		} catch (RuntimeException e)
		{
			LOGGER.error("Tile entity at {} failed to save", position, e);
			final HarnessRefusal refusal = HarnessErrors.refusal(harnessConstants.ERROR_TILE_ENTITY_SAVE_FAILED,
					e.toString(), "tileEntity", String.valueOf(tileEntity.getType().getRegistryName()), "className",
					tileEntity.getClass().getName(), "position", coordinates(position));
			refusal.initCause(e);
			throw refusal;
		}
	}

	private static String coordinates(BlockPos position)
	{
		return position.getX() + ", " + position.getY() + ", " + position.getZ();
	}
}
