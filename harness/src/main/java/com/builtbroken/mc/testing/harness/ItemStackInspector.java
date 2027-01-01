package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.Item;
import com.builtbroken.mc.testing.harness.thrift.ItemStack;
import com.builtbroken.mc.testing.harness.thrift.NbtTag;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.List;
import java.util.Map;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.inventory.container.Container;
import net.minecraft.inventory.container.Slot;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.util.ResourceLocation;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Copies item stacks into the harness wire types. Must be called on the thread
 * that owns the stack.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ItemStackInspector
{
	private static final Logger LOGGER = LogManager.getLogger(ItemStackInspector.class);

	/**
	 * @return the stack in the slot, with the NBT it saves
	 * @throws HarnessRefusal
	 *             if the menu has no such slot, the slot is empty or the stack
	 *             throws while saving
	 */
	static ItemStack read(Container menu, int slot)
	{
		final List<Slot> slots = menu.inventorySlots;
		if (slot < 0 || slot >= slots.size())
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_REQUEST_INVALID,
					"The open menu has no slot " + slot + ", it has " + slots.size(), "slot", String.valueOf(slot),
					"slotCount", String.valueOf(slots.size()));
		}
		final net.minecraft.item.ItemStack stack = slots.get(slot).getStack();
		if (stack.isEmpty())
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_ITEM_NOT_FOUND, "slot " + slot, "slot",
					String.valueOf(slot));
		}
		return describe(stack).setNbt(save(stack, slot));
	}

	/**
	 * @param stack
	 *            a stack that is not empty
	 * @return the stack without its NBT
	 */
	static ItemStack describe(net.minecraft.item.ItemStack stack)
	{
		final net.minecraft.item.Item item = stack.getItem();
		final ResourceLocation registryName = item.getRegistryName();
		if (registryName == null)
		{
			throw new IllegalStateException("A container item has no registry name");
		}
		final ItemStack itemStack = new ItemStack().setItem(new Item().setKey(registryName.toString())
				.setName(item.getDefaultInstance().getDisplayName().getString())).setCount(stack.getCount());
		final int maxDamage = stack.getMaxDamage();
		if (maxDamage > 0)
		{
			itemStack.setDamage(stack.getDamage()).setMaxDamage(maxDamage);
		}
		return itemStack;
	}

	@SuppressWarnings("PMD.AvoidCatchingGenericException") // A mod's save code can throw anything
	private static Map<String, NbtTag> save(net.minecraft.item.ItemStack stack, int slot)
	{
		try
		{
			return NbtConverter.convert(stack.write(new CompoundNBT()));
		} catch (RuntimeException e)
		{
			LOGGER.error("Item stack in slot {} failed to save", slot, e);
			final HarnessRefusal refusal = HarnessErrors.refusal(harnessConstants.ERROR_ITEM_SAVE_FAILED, e.toString(),
					"item", String.valueOf(stack.getItem().getRegistryName()), "slot", String.valueOf(slot));
			refusal.initCause(e);
			throw refusal;
		}
	}
}
