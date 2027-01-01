package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.BlockTypeInfo;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.function.Function;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;

/** Reads the registered block type's stable and localized properties. */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class BlockTypeInfoInspector
{
	private final Supplier<Function<ResourceLocation, net.minecraft.block.Block>> blockLookupProvider;

	BlockTypeInfoInspector()
	{
		this(() -> ForgeRegistries.BLOCKS::getValue);
	}

	BlockTypeInfo lookup(String key)
	{
		if (!RegistryNameValidator.isValid(key))
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_REQUEST_INVALID, "Invalid block registry name", "block",
					key);
		}
		final ResourceLocation registryName = new ResourceLocation(key);
		final net.minecraft.block.Block block = blockLookupProvider.get().apply(registryName);
		if (block == null || !registryName.equals(block.getRegistryName()))
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_BLOCK_UNKNOWN, registryName.toString(), "block",
					registryName.toString());
		}
		return describe(block);
	}

	private static BlockTypeInfo describe(net.minecraft.block.Block block)
	{
		final ResourceLocation registryName = block.getRegistryName();
		if (registryName == null)
		{
			throw new IllegalStateException("A block has no registry name");
		}
		return new BlockTypeInfo().setKey(registryName.toString()).setName(block.getNameTextComponent().getString())
				.setTranslationKey(block.getTranslationKey());
	}
}
