package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.builtbroken.mc.testing.harness.thrift.BlockInfo;
import com.builtbroken.mc.testing.harness.thrift.HarnessError;
import com.builtbroken.mc.testing.harness.thrift.NbtTag;
import com.builtbroken.mc.testing.harness.thrift.TileEntityInfo;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.Arrays;
import java.util.Map;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.tileentity.ChestTileEntity;
import net.minecraft.tileentity.SignTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.registry.Bootstrap;
import net.minecraft.world.World;
import net.minecraft.world.chunk.AbstractChunkProvider;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkStatus;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Tile entity inspector")
// Mock worlds hold nothing to close; assertThrows and the check of what it
// threw count as two asserts
@SuppressWarnings(
{"PMD.CloseResource", "PMD.DataflowAnomalyAnalysis", "PMD.JUnitTestContainsTooManyAsserts"})
class TileEntityInspectorTest
{
	private static final BlockPos POSITION = new BlockPos(1, 2, 3);
	private static final int DIAMONDS = 3;

	private final BlockInfo info = new BlockInfo().setLoaded(true);

	@BeforeAll
	static void registerMinecraft()
	{
		Bootstrap.register();
	}

	@Test
	@DisplayName("a block's tile entity is described without NBT")
	void describesWithoutNbt()
	{
		// Arrange
		final World world = worldWith(new ChestTileEntity());

		// Act
		TileEntityInspector.addTileEntity(info, world, POSITION);

		// Assert
		assertEquals(new TileEntityInfo(ChestTileEntity.class.getName(), true).setKey("minecraft:chest"),
				info.getTileEntity(), "Type, class and ticking must be reported");
	}

	@Test
	@DisplayName("a tile entity that does not tick is reported as such")
	void reportsTilesThatDoNotTick()
	{
		// Arrange
		final World world = worldWith(new SignTileEntity());

		// Act
		TileEntityInspector.addTileEntity(info, world, POSITION);

		// Assert
		assertEquals(new TileEntityInfo(SignTileEntity.class.getName(), false).setKey("minecraft:sign"),
				info.getTileEntity(), "A sign is not updated every tick");
	}

	@Test
	@DisplayName("the NBT holds what the tile entity saves")
	void returnsSavedNbt()
	{
		// Arrange
		final ChestTileEntity chest = new ChestTileEntity();
		chest.setPos(POSITION);
		chest.setInventorySlotContents(0, new ItemStack(Items.DIAMOND, DIAMONDS));
		final World world = worldWith(chest);

		// Act
		final TileEntityInfo tileEntity = TileEntityInspector.read(world, POSITION);

		// Assert
		final Map<String, NbtTag> saved = tileEntity.getNbt();
		final Map<String, NbtTag> item = saved.get("Items").getListValue().get(0).getCompoundValue();
		assertEquals(Arrays.asList("minecraft:chest", 1, "minecraft:diamond", DIAMONDS),
				Arrays.asList(saved.get("id").getStringValue(), saved.get("x").getIntValue(),
						item.get("id").getStringValue(), (int) item.get("Count").getByteValue()),
				"The saved contents must be returned");
	}

	@Test
	@DisplayName("a tile entity that fails to save is refused with its details")
	void refusesWhenSavingThrows()
	{
		// Arrange
		final World world = worldWith(chestThatCannotSave());

		// Act
		final HarnessRefusal refusal = assertThrows(HarnessRefusal.class,
				() -> TileEntityInspector.read(world, POSITION), "Saving failed");

		// Assert
		final HarnessError error = refusal.getError();
		assertEquals(Arrays.asList(harnessConstants.ERROR_TILE_ENTITY_SAVE_FAILED, "minecraft:chest", "1, 2, 3"),
				Arrays.asList(error.getKey(), error.getDetails().get("tileEntity"), error.getDetails().get("position")),
				"The refusal must say which tile entity failed");
	}

	@Test
	@DisplayName("a position without a tile entity has no tile entity details")
	void leavesBlocksWithoutTileEntity()
	{
		// Arrange
		final World world = worldWith(null);

		// Act
		TileEntityInspector.addTileEntity(info, world, POSITION);

		// Assert
		assertNull(info.getTileEntity(), "There is nothing to describe");
	}

	@Test
	@DisplayName("reading a position without a tile entity is refused")
	void refusesMissingTileEntity()
	{
		// Arrange
		final World world = worldWith(null);

		// Act
		final HarnessRefusal refusal = assertThrows(HarnessRefusal.class,
				() -> TileEntityInspector.read(world, POSITION), "There is no tile entity");

		// Assert
		assertEquals(Arrays.asList(harnessConstants.ERROR_TILE_ENTITY_NOT_FOUND, "1, 2, 3"),
				Arrays.asList(refusal.getError().getKey(), refusal.getError().getDetails().get("position")),
				"The refusal must say where");
	}

	@Test
	@DisplayName("reading an unloaded position is refused without loading it")
	void refusesUnloadedChunk()
	{
		// Arrange
		final World world = mock(World.class);
		final AbstractChunkProvider chunks = mock(AbstractChunkProvider.class);
		when(world.getChunkProvider()).thenReturn(chunks);

		// Act
		final HarnessRefusal refusal = assertThrows(HarnessRefusal.class,
				() -> TileEntityInspector.read(world, POSITION), "The chunk is not loaded");

		// Assert
		assertEquals(harnessConstants.ERROR_CHUNK_NOT_LOADED, refusal.getError().getKey(), "The refusal must say why");
		verify(world, never()).getChunkAt(POSITION);
	}

	@Test
	@DisplayName("an unloaded position is not touched")
	void doesNotLoadChunks()
	{
		// Arrange
		final World world = mock(World.class);

		// Act
		TileEntityInspector.addTileEntity(info.setLoaded(false), world, POSITION);

		// Assert
		verifyNoMoreInteractions(world);
	}

	private static TileEntity chestThatCannotSave()
	{
		return new ChestTileEntity()
		{
			@Override
			public CompoundNBT write(CompoundNBT compound)
			{
				throw new IllegalStateException("broken save");
			}
		};
	}

	/** Only answers the lookup that never creates a tile entity. */
	private static World worldWith(TileEntity tileEntity)
	{
		final World world = mock(World.class);
		final Chunk chunk = mock(Chunk.class);
		final AbstractChunkProvider chunks = mock(AbstractChunkProvider.class);
		when(world.getChunkProvider()).thenReturn(chunks);
		when(chunks.getChunk(0, 0, ChunkStatus.FULL, false)).thenReturn(chunk);
		when(world.getChunkAt(POSITION)).thenReturn(chunk);
		when(chunk.getTileEntity(POSITION, Chunk.CreateEntityType.CHECK)).thenReturn(tileEntity);
		return world;
	}
}
