package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.ContainerSlot;
import com.builtbroken.mc.testing.harness.thrift.ContainerSlots;
import com.builtbroken.mc.testing.harness.thrift.InvalidContainerRequest;
import com.builtbroken.mc.testing.harness.thrift.Item;
import com.builtbroken.mc.testing.harness.thrift.ItemStack;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.inventory.ContainerScreen;
import net.minecraft.inventory.container.Slot;
import net.minecraft.util.ResourceLocation;

/** Reads the active container screen's menu on the Minecraft client thread. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ClientContainerSlotCheck
{
	static Optional<ContainerSlots> currentContainerSlots()
	{
		return ClientMouseCheck.callOnClientThread(() ->
		{
			final Screen screen = Minecraft.getInstance().currentScreen;
			return screen instanceof ContainerScreen
					? Optional.of(containerSlots((ContainerScreen<?>) screen))
					: Optional.empty();
		});
	}

	static ContainerSlots containerSlots(Screen screen) throws InvalidContainerRequest
	{
		if (!(screen instanceof ContainerScreen))
		{
			final String screenName = screen == null ? "no screen is open" : screen.getClass().getSimpleName();
			throw new InvalidContainerRequest("The active screen is not a container screen: " + screenName);
		}
		return containerSlots((ContainerScreen<?>) screen);
	}

	private static ContainerSlots containerSlots(ContainerScreen<?> screen)
	{
		final List<Slot> menuSlots = screen.getContainer().inventorySlots;
		final List<ContainerSlot> slots = new ArrayList<>(menuSlots.size());
		for (int index = 0; index < menuSlots.size(); index++)
		{
			final net.minecraft.item.ItemStack stack = menuSlots.get(index).getStack();
			final ContainerSlot slot = new ContainerSlot().setIndex(index);
			if (!stack.isEmpty())
			{
				slot.setStack(itemStack(stack));
			}
			slots.add(slot);
		}
		return new ContainerSlots().setScreen(screen.getClass().getSimpleName()).setSlots(slots);
	}

	private static ItemStack itemStack(net.minecraft.item.ItemStack stack)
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
}
