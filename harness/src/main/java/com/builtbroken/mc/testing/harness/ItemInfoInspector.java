package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.Item;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.function.Function;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;

/** Reads the registered item type's stable and localized properties. */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class ItemInfoInspector
{
	private final Supplier<Function<ResourceLocation, net.minecraft.item.Item>> itemLookupProvider;

	ItemInfoInspector()
	{
		this(() -> ForgeRegistries.ITEMS::getValue);
	}

	Item lookup(String key)
	{
		if (!isValidRegistryName(key))
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_REQUEST_INVALID, "Invalid item registry name", "item",
					key);
		}
		final ResourceLocation registryName = new ResourceLocation(key);
		final net.minecraft.item.Item item = itemLookupProvider.get().apply(registryName);
		if (item == null || !registryName.equals(item.getRegistryName()))
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_ITEM_UNKNOWN, registryName.toString(), "item",
					registryName.toString());
		}
		return describe(item);
	}

	private static boolean isValidRegistryName(String key)
	{
		if (key == null || key.isEmpty())
		{
			return false;
		}
		final int separator = key.indexOf(':');
		if (separator != key.lastIndexOf(':') || separator == 0 || separator == key.length() - 1)
		{
			return false;
		}
		for (int index = 0; index < separator; index++)
		{
			if (!isNamespaceCharacter(key.charAt(index)))
			{
				return false;
			}
		}
		for (int index = separator + 1; index < key.length(); index++)
		{
			final char character = key.charAt(index);
			if (!isNamespaceCharacter(character) && character != '/')
			{
				return false;
			}
		}
		return true;
	}

	private static boolean isNamespaceCharacter(char character)
	{
		return (character >= 'a' && character <= 'z') || (character >= '0' && character <= '9') || character == '_'
				|| character == '-' || character == '.';
	}

	static Item describe(net.minecraft.item.Item item)
	{
		final ResourceLocation registryName = item.getRegistryName();
		if (registryName == null)
		{
			throw new IllegalStateException("An item has no registry name");
		}
		final net.minecraft.item.ItemStack defaultStack = item.getDefaultInstance();
		final Item info = new Item().setKey(registryName.toString()).setName(defaultStack.getDisplayName().getString())
				.setTranslationKey(item.getTranslationKey()).setMaxStackSize(item.getItemStackLimit(defaultStack));
		final int maxDamage = item.getMaxDamage();
		if (maxDamage > 0)
		{
			info.setMaxDamage(maxDamage);
		}
		return info;
	}
}
