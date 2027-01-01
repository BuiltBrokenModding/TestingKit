package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.builtbroken.mc.testing.harness.thrift.Item;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.item.Items;
import net.minecraft.util.registry.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@DisplayName("Item catalog inspector")
@Tag("integration")
class ItemCatalogInspectorTest
{
	@BeforeAll
	static void registerMinecraft()
	{
		Bootstrap.register();
	}

	@Test
	@DisplayName("describes registered items in registry key order")
	void describesRegisteredItemsInRegistryKeyOrder()
	{
		// Arrange
		final Supplier<Iterable<net.minecraft.item.Item>> entries = () -> Arrays.asList(Items.STONE, Items.DIAMOND);
		final ItemCatalogInspector inspector = new ItemCatalogInspector(entries);

		// Act
		final List<Item> items = inspector.all();

		// Assert
		assertEquals(
				Arrays.asList("minecraft:diamond", "minecraft:stone", "item.minecraft.diamond",
						"block.minecraft.stone"),
				Arrays.asList(items.get(0).getKey(), items.get(1).getKey(), items.get(0).getTranslationKey(),
						items.get(1).getTranslationKey()),
				"Registry entries must be returned in stable key order with their item details");
	}

	@Test
	@DisplayName("reads the registered Forge item catalog")
	void readsRegisteredForgeItems()
	{
		// Act
		final List<Item> items = new ItemCatalogInspector().all();

		// Assert
		assertTrue(items.stream().anyMatch(item -> "minecraft:stone".equals(item.getKey())),
				"The complete item catalog must include Minecraft's registered stone item");
	}
}
