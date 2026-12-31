package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.builtbroken.mc.testing.harness.thrift.ContainerSlot;
import com.builtbroken.mc.testing.harness.thrift.ContainerSlots;
import com.builtbroken.mc.testing.harness.thrift.HarnessService;
import com.builtbroken.mc.testing.harness.thrift.ScreenBounds;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.gui.screen.inventory.ContainerScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.container.Container;
import net.minecraft.inventory.container.DispenserContainer;
import net.minecraft.inventory.container.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

@DisplayName("Harness container slots endpoint")
@Tag("unit")
class HarnessContainerSlotsTest
{
	private static final int DISPENSER_SLOT_COUNT = 9;
	private static final int PLAYER_MAIN_INVENTORY_SLOT_COUNT = 27;
	private static final int PLAYER_HOTBAR_SLOT_COUNT = 9;
	private static final int PLAYER_INVENTORY_SLOT_COUNT = PLAYER_MAIN_INVENTORY_SLOT_COUNT + PLAYER_HOTBAR_SLOT_COUNT;
	private static final int PLAYER_HOTBAR_MENU_SLOT_INDEX = DISPENSER_SLOT_COUNT + PLAYER_MAIN_INVENTORY_SLOT_COUNT;
	private static final int GUI_LEFT = 19;
	private static final int GUI_TOP = 23;
	private static final int COAL_STACK_COUNT = 4;
	private static final int PICKAXE_STACK_COUNT = 2;
	private static final int PICKAXE_DAMAGE = 7;
	private static final int PICKAXE_MAX_DAMAGE = 250;

	@BeforeAll
	static void registerMinecraft()
	{
		Bootstrap.register();
	}

	@Test
	@DisplayName("includes slot bounds in the response model")
	void containerSlotResponseIncludesBounds()
	{
		assertNotNull(ContainerSlot._Fields.findByName("bounds"),
				"Each slot needs a bounds field for its current location and size");
	}

	@Test
	@DisplayName("returns the active screen's slots as a snapshot list")
	void exposesAContainerSlotsSnapshotEndpoint() throws Exception
	{
		// Arrange
		final Method endpoint = HarnessService.Iface.class.getMethod("getContainerSlots");

		// Assert
		assertEquals("ContainerSlots/0", endpoint.getReturnType().getSimpleName() + "/" + endpoint.getParameterCount(),
				"The active client screen must be the target of the list snapshot endpoint");
	}

	@Test
	@DisplayName("uses global menu indexes across machine and player inventories")
	void returnsAllSlotsFromTheScreenContainer() throws Exception
	{
		// Arrange
		final Item coal = registeredItem("minecraft:coal", new Item.Properties());
		final Item pickaxeItem = registeredItem("minecraft:iron_pickaxe",
				new Item.Properties().maxDamage(PICKAXE_MAX_DAMAGE));
		final Inventory dispenserInventory = new Inventory(DISPENSER_SLOT_COUNT);
		dispenserInventory.setInventorySlotContents(0, new ItemStack(coal, COAL_STACK_COUNT));
		final PlayerInventory playerInventory = mock(PlayerInventory.class);
		when(playerInventory.getStackInSlot(anyInt())).thenReturn(ItemStack.EMPTY);
		final ItemStack pickaxe = new ItemStack(pickaxeItem, PICKAXE_STACK_COUNT);
		pickaxe.setDamage(PICKAXE_DAMAGE);
		when(playerInventory.getStackInSlot(0)).thenReturn(pickaxe);
		final Container container = new DispenserContainer(0, playerInventory, dispenserInventory);
		final ContainerScreen<?> screen = mock(ContainerScreen.class);
		when(screen.getContainer()).thenReturn(container);
		when(screen.getGuiLeft()).thenReturn(GUI_LEFT);
		when(screen.getGuiTop()).thenReturn(GUI_TOP);

		// Act
		final ContainerSlots result = ClientContainerSlotCheck.containerSlots(screen);

		// Assert
		final List<ContainerSlot> expectedSlots = new ArrayList<>();
		for (int index = 0; index < DISPENSER_SLOT_COUNT + PLAYER_INVENTORY_SLOT_COUNT; index++)
		{
			final Slot menuSlot = container.inventorySlots.get(index);
			expectedSlots.add(new ContainerSlot().setIndex(index).setBounds(slotBounds(menuSlot)));
		}
		final com.builtbroken.mc.testing.harness.thrift.ItemStack expectedCoal = expectedStack("minecraft:coal", coal,
				COAL_STACK_COUNT);
		expectedSlots.get(0).setStack(expectedCoal);
		final com.builtbroken.mc.testing.harness.thrift.ItemStack expectedPickaxe = expectedStack(
				"minecraft:iron_pickaxe", pickaxeItem, PICKAXE_STACK_COUNT).setDamage(PICKAXE_DAMAGE)
						.setMaxDamage(PICKAXE_MAX_DAMAGE);
		expectedSlots.get(PLAYER_HOTBAR_MENU_SLOT_INDEX).setStack(expectedPickaxe);
		final ContainerSlots expected = new ContainerSlots().setScreen(screen.getClass().getSimpleName())
				.setSlots(expectedSlots);

		assertEquals(expected, result,
				"The response must include every global menu slot with screen bounds and preserve stacks from both inventories");
	}

	@Test
	@DisplayName("rejects screens without a container")
	void rejectsRequestsWithoutAnActiveContainerScreen()
	{
		final HarnessRefusal refusal = refusalOf(() -> ClientContainerSlotCheck.containerSlots(null));
		assertEquals(Arrays.asList(harnessConstants.ERROR_SCREEN_NO_CONTAINER, Collections.singletonMap("screen", "")),
				Arrays.asList(refusal.getError().getKey(), refusal.getError().getDetails()),
				"The refusal must say there is no container screen, and report no screen name as none is open");
	}

	private static HarnessRefusal refusalOf(Executable call)
	{
		return assertThrows(HarnessRefusal.class, call, "A missing active container screen must be rejected");
	}

	private static Item registeredItem(String name, Item.Properties properties)
	{
		final Item item = new Item(properties);
		item.setRegistryName(new ResourceLocation(name));
		return item;
	}

	private static com.builtbroken.mc.testing.harness.thrift.ItemStack expectedStack(String key, Item item, int count)
	{
		return new com.builtbroken.mc.testing.harness.thrift.ItemStack()
				.setItem(new com.builtbroken.mc.testing.harness.thrift.Item().setKey(key)
						.setName(item.getDefaultInstance().getDisplayName().getString()))
				.setCount(count);
	}

	private static ScreenBounds slotBounds(Slot slot)
	{
		final int startX = GUI_LEFT + slot.xPos;
		final int startY = GUI_TOP + slot.yPos;
		return new ScreenBounds().setStartX(startX).setStartY(startY).setEndX(startX + 16).setEndY(startY + 16);
	}

}
