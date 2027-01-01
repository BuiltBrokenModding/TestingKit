package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.builtbroken.mc.testing.harness.thrift.BlockTypeInfo;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.util.registry.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@DisplayName("Block catalog inspector")
@Tag("integration")
class BlockCatalogInspectorTest
{
	@BeforeAll
	static void registerMinecraft()
	{
		Bootstrap.register();
	}

	@Test
	@DisplayName("describes registered blocks in registry key order")
	void describesRegisteredBlocksInRegistryKeyOrder()
	{
		// Arrange
		final Supplier<Iterable<Block>> entries = () -> Arrays.asList(Blocks.STONE, Blocks.DIRT);
		final BlockCatalogInspector inspector = new BlockCatalogInspector(entries);

		// Act
		final List<BlockTypeInfo> blocks = inspector.all();

		// Assert
		assertEquals(
				Arrays.asList("minecraft:dirt", "minecraft:stone", "block.minecraft.dirt", "block.minecraft.stone"),
				Arrays.asList(blocks.get(0).getKey(), blocks.get(1).getKey(), blocks.get(0).getTranslationKey(),
						blocks.get(1).getTranslationKey()),
				"Registry entries must be returned in stable key order with their block details");
	}

	@Test
	@DisplayName("reads the registered Forge block catalog")
	void readsRegisteredForgeBlocks()
	{
		// Act
		final List<BlockTypeInfo> blocks = new BlockCatalogInspector().all();

		// Assert
		assertTrue(blocks.stream().anyMatch(block -> "minecraft:stone".equals(block.getKey())),
				"The complete block catalog must include Minecraft's registered stone block");
	}
}
