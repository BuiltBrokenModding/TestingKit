package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.Item;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import net.minecraftforge.registries.ForgeRegistries;

/** Reads every registered item type's stable and localized properties. */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class ItemCatalogInspector
{
	private final Supplier<Iterable<net.minecraft.item.Item>> itemsProvider;

	ItemCatalogInspector()
	{
		this(() -> ForgeRegistries.ITEMS.getValues());
	}

	List<Item> all()
	{
		final List<Item> items = new ArrayList<>();
		for (net.minecraft.item.Item item : itemsProvider.get())
		{
			items.add(ItemInfoInspector.describe(item));
		}
		items.sort(Comparator.comparing(Item::getKey));
		return items;
	}
}
