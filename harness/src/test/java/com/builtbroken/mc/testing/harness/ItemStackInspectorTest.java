package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.builtbroken.mc.testing.harness.thrift.HarnessError;
import com.builtbroken.mc.testing.harness.thrift.ItemStack;
import com.builtbroken.mc.testing.harness.thrift.NbtTag;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.Arrays;
import java.util.Map;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.container.Container;
import net.minecraft.inventory.container.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.util.registry.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Item stack inspector")
// assertThrows and the check of what it threw count as two asserts
@SuppressWarnings(
{"PMD.DataflowAnomalyAnalysis", "PMD.JUnitTestContainsTooManyAsserts"})
class ItemStackInspectorTest
{
	private static final int DIAMONDS = 3;

	@BeforeAll
	static void registerMinecraft()
	{
		Bootstrap.register();
	}

	@Test
	@DisplayName("a stack is described with the NBT it saves")
	void returnsSavedNbt()
	{
		// Arrange
		final net.minecraft.item.ItemStack stack = new net.minecraft.item.ItemStack(Items.DIAMOND, DIAMONDS);
		stack.getOrCreateTag().putString("owner", "Dev");

		// Act
		final ItemStack read = ItemStackInspector.read(menuWith(stack), 0);

		// Assert
		final Map<String, NbtTag> saved = read.getNbt();
		assertEquals(Arrays.asList("minecraft:diamond", DIAMONDS, "minecraft:diamond", DIAMONDS, "Dev"),
				Arrays.asList(read.getItem().getKey(), read.getCount(), saved.get("id").getStringValue(),
						(int) saved.get("Count").getByteValue(),
						saved.get("tag").getCompoundValue().get("owner").getStringValue()),
				"The stack and its saved NBT must be returned");
	}

	@Test
	@DisplayName("an empty slot is refused")
	void refusesEmptySlot()
	{
		// Arrange
		final Container menu = menuWith(net.minecraft.item.ItemStack.EMPTY);

		// Act
		final HarnessRefusal refusal = assertThrows(HarnessRefusal.class, () -> ItemStackInspector.read(menu, 0),
				"The slot is empty");

		// Assert
		assertEquals(Arrays.asList(harnessConstants.ERROR_ITEM_NOT_FOUND, "0"),
				Arrays.asList(refusal.getError().getKey(), refusal.getError().getDetails().get("slot")),
				"The refusal must say which slot");
	}

	@ParameterizedTest(name = "slot {0}")
	@ValueSource(ints =
	{-1, 1})
	@DisplayName("a slot the menu does not have is refused")
	void refusesUnknownSlot(int slot)
	{
		// Arrange
		final Container menu = menuWith(net.minecraft.item.ItemStack.EMPTY);

		// Act
		final HarnessRefusal refusal = assertThrows(HarnessRefusal.class, () -> ItemStackInspector.read(menu, slot),
				"The menu has one slot");

		// Assert
		assertEquals(Arrays.asList(harnessConstants.ERROR_REQUEST_INVALID, "1"),
				Arrays.asList(refusal.getError().getKey(), refusal.getError().getDetails().get("slotCount")),
				"The refusal must say how many slots there are");
	}

	@Test
	@DisplayName("a stack that fails to save is refused with its details")
	void refusesWhenSavingThrows()
	{
		// Arrange
		final net.minecraft.item.ItemStack stack = mock(net.minecraft.item.ItemStack.class);
		final Item item = Items.DIAMOND;
		when(stack.getItem()).thenReturn(item);
		when(stack.write(new CompoundNBT())).thenThrow(new IllegalStateException("broken"));
		final Container menu = menuWith(stack);

		// Act
		final HarnessRefusal refusal = assertThrows(HarnessRefusal.class, () -> ItemStackInspector.read(menu, 0),
				"Saving failed");

		// Assert
		final HarnessError error = refusal.getError();
		assertEquals(Arrays.asList(harnessConstants.ERROR_ITEM_SAVE_FAILED, "minecraft:diamond", "0"),
				Arrays.asList(error.getKey(), error.getDetails().get("item"), error.getDetails().get("slot")),
				"The refusal must say which stack failed");
	}

	private static Container menuWith(net.minecraft.item.ItemStack stack)
	{
		final Inventory inventory = new Inventory(1);
		inventory.setInventorySlotContents(0, stack);
		return new Menu(inventory);
	}

	private static final class Menu extends Container
	{
		private Menu(Inventory inventory)
		{
			super(null, 0);
			addSlot(new Slot(inventory, 0, 0, 0));
		}

		@Override
		public boolean canInteractWith(PlayerEntity player)
		{
			return true;
		}
	}
}
