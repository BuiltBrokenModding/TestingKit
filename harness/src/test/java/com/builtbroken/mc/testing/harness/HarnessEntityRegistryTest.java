package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.builtbroken.mc.testing.harness.thrift.EndpointCatalog;
import com.builtbroken.mc.testing.harness.thrift.EndpointInfo;
import com.builtbroken.mc.testing.harness.thrift.EntityTypeInfo;
import com.builtbroken.mc.testing.harness.thrift.HarnessFailure;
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

@DisplayName("Harness registered entity calls")
@Tag("unit")
class HarnessEntityRegistryTest
{
	private static final String KEY = "minecraft:zombie";

	private final FakeProbe probe = new FakeProbe();
	private final HarnessServiceHandler handler = new HarnessServiceHandler(new GameLoadState(), new GamePhaseTracker(),
			probe);

	@Test
	@DisplayName("a registry name returns entity type details")
	void registryNameReturnsEntityTypeDetails() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT);

		// Act
		final EntityTypeInfo entity = handler.getRegisteredEntity(KEY);

		// Assert
		assertEquals(Arrays.asList(probe.reply, KEY), Arrays.asList(entity, probe.key),
				"The registry name and entity type properties must be returned");
	}

	@Test
	@DisplayName("the registry listing returns all entity type details")
	void registryListingReturnsEntityTypeDetails() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT);

		// Act
		final List<EntityTypeInfo> entities = handler.getRegisteredEntities();

		// Assert
		assertEquals(Arrays.asList(probe.entities, probe.entities.get(0)), Arrays.asList(entities, entities.get(0)),
				"Every registered entity type must be returned with its properties");
	}

	@Test
	@DisplayName("entity type lookup is available in every environment")
	void entityTypeLookupIsAvailableEverywhere() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.allOf(HarnessEnvironment.class);

		// Act
		final EndpointInfo info = find(handler.getEndpoints(), EndpointRegistry.GET_REGISTERED_ENTITY);

		// Assert
		assertEquals(Arrays.asList(Arrays.asList("CLIENT", "LAN_SERVER", "DEDICATED_SERVER"), true),
				Arrays.asList(info.getSupportedEnvironments(), info.isAvailable()),
				"Entity type lookup must be listed and available in client and server environments");
	}

	@Test
	@DisplayName("entity type registry listing is available in every environment")
	void entityTypeRegistryListingIsAvailableEverywhere() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.allOf(HarnessEnvironment.class);

		// Act
		final EndpointInfo info = find(handler.getEndpoints(), EndpointRegistry.GET_REGISTERED_ENTITIES);

		// Assert
		assertEquals(Arrays.asList(Arrays.asList("CLIENT", "LAN_SERVER", "DEDICATED_SERVER"), true),
				Arrays.asList(info.getSupportedEnvironments(), info.isAvailable()),
				"Entity type registry listing must be available in client and server environments");
	}

	@Test
	@DisplayName("an empty registry name is rejected")
	void rejectsEmptyRegistryNames()
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT);

		// Act and assert
		assertRefused(harnessConstants.ERROR_REQUEST_INVALID, () -> handler.getRegisteredEntity(""),
				"A registry name is required");
	}

	private static void assertRefused(String key, Executable call, String message)
	{
		final HarnessFailure failure = assertThrows(HarnessFailure.class, call, message);
		assertEquals(Arrays.asList("getRegisteredEntity", key),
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
		private final EntityTypeInfo reply = new EntityTypeInfo(KEY, "Zombie")
				.setTranslationKey("entity.minecraft.zombie");
		private final List<EntityTypeInfo> entities = Collections.singletonList(reply);
		private Set<HarnessEnvironment> environments;
		private String key;

		@Override
		public Set<HarnessEnvironment> activeEnvironments()
		{
			return environments;
		}

		@Override
		public EntityTypeInfo entityTypeInfo(String requestedKey)
		{
			key = requestedKey;
			return reply;
		}

		@Override
		public List<EntityTypeInfo> registeredEntityTypes()
		{
			return entities;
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
