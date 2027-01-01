package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.builtbroken.mc.testing.harness.thrift.EndpointCatalog;
import com.builtbroken.mc.testing.harness.thrift.EndpointInfo;
import com.builtbroken.mc.testing.harness.thrift.HarnessFailure;
import com.builtbroken.mc.testing.harness.thrift.Item;
import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

@DisplayName("Harness item calls")
@Tag("unit")
class HarnessItemTest
{
	private static final String KEY = "minecraft:stone";

	private final FakeProbe probe = new FakeProbe();
	private final HarnessServiceHandler handler = new HarnessServiceHandler(new GameLoadState(), new GamePhaseTracker(),
			probe);

	@Test
	@DisplayName("a registry name returns item details")
	void registryNameReturnsItemDetails() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT);

		// Act
		final Item item = handler.getRegisteredItem(KEY);

		// Assert
		assertEquals(Arrays.asList(probe.reply, KEY, "item.minecraft.stone", 64),
				Arrays.asList(item, probe.key, item.getTranslationKey(), item.getMaxStackSize()),
				"The registry name and item properties must be returned");
	}

	@Test
	@DisplayName("the registry listing returns all item details")
	void registryListingReturnsItemDetails() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT);

		// Act
		final List<Item> items = handler.getRegisteredItems();

		// Assert
		assertEquals(Arrays.asList(probe.items, probe.items.get(0)), Arrays.asList(items, items.get(0)),
				"Every registered item must be returned with its properties");
	}

	@Test
	@DisplayName("item lookup is available in every environment")
	void itemLookupIsAvailableEverywhere() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.allOf(HarnessEnvironment.class);

		// Act
		final EndpointInfo info = find(handler.getEndpoints(), EndpointRegistry.GET_REGISTERED_ITEM);

		// Assert
		assertEquals(Arrays.asList(Arrays.asList("CLIENT", "LAN_SERVER", "DEDICATED_SERVER"), true),
				Arrays.asList(info.getSupportedEnvironments(), info.isAvailable()),
				"Item lookup must be listed and available in client and server environments");
	}

	@Test
	@DisplayName("item registry listing is available in every environment")
	void itemRegistryListingIsAvailableEverywhere() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.allOf(HarnessEnvironment.class);

		// Act
		final EndpointInfo info = find(handler.getEndpoints(), EndpointRegistry.GET_REGISTERED_ITEMS);

		// Assert
		assertEquals(Arrays.asList(Arrays.asList("CLIENT", "LAN_SERVER", "DEDICATED_SERVER"), true),
				Arrays.asList(info.getSupportedEnvironments(), info.isAvailable()),
				"Item registry listing must be available in client and server environments");
	}

	@Test
	@DisplayName("an empty registry name is rejected")
	void rejectsEmptyRegistryNames()
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT);

		// Act and assert
		assertRefused(harnessConstants.ERROR_REQUEST_INVALID, () -> handler.getRegisteredItem(""),
				"A registry name is required");
	}

	private static void assertRefused(String key, Executable call, String message)
	{
		final HarnessFailure failure = assertThrows(HarnessFailure.class, call, message);
		assertEquals(Arrays.asList("getRegisteredItem", key),
				Arrays.asList(failure.getEndpoint(), failure.getError().getKey()), message);
	}

	private static EndpointInfo find(EndpointCatalog catalog, String name)
	{
		for (EndpointInfo info : catalog.getEndpoints())
		{
			if (info.getName().equals(name))
			{
				return info;
			}
		}
		throw new AssertionError("Catalog does not list " + name);
	}

	private static class FakeProbe implements EnvironmentProbe
	{
		private final Item reply = new Item(KEY, "Stone").setTranslationKey("item.minecraft.stone").setMaxStackSize(64);
		private final List<Item> items = Collections.singletonList(reply);
		private Set<HarnessEnvironment> environments;
		private String key;

		@Override
		public Set<HarnessEnvironment> activeEnvironments()
		{
			return environments;
		}

		@Override
		public Item itemInfo(String requestedKey)
		{
			key = requestedKey;
			return reply;
		}

		@Override
		public List<Item> registeredItems()
		{
			return items;
		}

		@Override
		public String side()
		{
			return "CLIENT";
		}

		@Override
		public String currentScreen()
		{
			return "";
		}

		@Override
		public boolean loadingFailed()
		{
			return false;
		}

		@Override
		public int loadingWarnings()
		{
			return 0;
		}

		@Override
		public List<StartupMessage> startupMessages()
		{
			return Collections.emptyList();
		}
	}
}
