package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.builtbroken.mc.testing.harness.thrift.Item;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.Arrays;
import net.minecraft.util.registry.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

@DisplayName("Item info inspector")
@Tag("integration")
class ItemInfoInspectorTest
{
	private final ItemInfoInspector inspector = new ItemInfoInspector();

	@BeforeAll
	static void registerMinecraft()
	{
		Bootstrap.register();
	}

	@Test
	@DisplayName("returns registry, localization and stack limit properties")
	void describesAnItemType()
	{
		// Act
		final Item item = inspector.lookup("minecraft:diamond");

		// Assert
		assertEquals(Arrays.asList("minecraft:diamond", "item.minecraft.diamond", 64, true),
				Arrays.asList(item.getKey(), item.getTranslationKey(), item.getMaxStackSize(),
						item.getName() != null && !item.getName().isEmpty()),
				"The registry name, localization key, stack size and localized display name must be available");
	}

	@Test
	@DisplayName("reports maximum durability for damageable items")
	void describesItemDurability()
	{
		// Act
		final Item item = inspector.lookup("minecraft:diamond_pickaxe");

		// Assert
		assertEquals(Arrays.asList(1, 1561), Arrays.asList(item.getMaxStackSize(), item.getMaxDamage()),
				"The pickaxe's stack limit and maximum durability must be returned");
	}

	@Test
	@DisplayName("rejects malformed registry names")
	void rejectsMalformedRegistryNames()
	{
		// Act and assert
		assertRefused(harnessConstants.ERROR_REQUEST_INVALID, "not a registry name",
				() -> inspector.lookup("not a registry name"), "The malformed name must be rejected");
	}

	@Test
	@DisplayName("reports an unknown registry name")
	void reportsUnknownRegistryNames()
	{
		// Act and assert
		assertRefused(harnessConstants.ERROR_ITEM_UNKNOWN, "testkit:missing_item",
				() -> new ItemInfoInspector(() -> ignoredRegistryName -> null).lookup("testkit:missing_item"),
				"The missing item must be reported");
	}

	private static void assertRefused(String errorKey, String itemKey, Executable call, String message)
	{
		final HarnessRefusal refusal = assertThrows(HarnessRefusal.class, call, message);
		assertEquals(Arrays.asList(errorKey, itemKey),
				Arrays.asList(refusal.getError().getKey(), refusal.getError().getDetails().get("item")), message);
	}
}
