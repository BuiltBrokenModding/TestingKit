package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.BlockTypeInfo;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import net.minecraft.block.Block;
import net.minecraftforge.registries.ForgeRegistries;

/** Reads every registered block type's stable and localized properties. */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class BlockCatalogInspector
{
	private final Supplier<Iterable<Block>> blocksProvider;

	BlockCatalogInspector()
	{
		this(() -> ForgeRegistries.BLOCKS.getValues());
	}

	List<BlockTypeInfo> all()
	{
		final List<BlockTypeInfo> blocks = new ArrayList<>();
		for (Block block : blocksProvider.get())
		{
			blocks.add(BlockTypeInfoInspector.describe(block));
		}
		blocks.sort(Comparator.comparing(BlockTypeInfo::getKey));
		return blocks;
	}
}
