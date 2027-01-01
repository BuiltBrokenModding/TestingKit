package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.builtbroken.mc.testing.harness.thrift.EntityTypeInfo;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.Arrays;
import net.minecraft.util.registry.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

@DisplayName("Entity type info inspector")
@Tag("integration")
class EntityTypeInfoInspectorTest
{
	private final EntityTypeInfoInspector inspector = new EntityTypeInfoInspector();

	@BeforeAll
	static void registerMinecraft()
	{
		Bootstrap.register();
	}

	@Test
	@DisplayName("returns registry and localization properties")
	void describesARegisteredEntityType()
	{
		// Act
		final EntityTypeInfo entity = inspector.lookup("minecraft:zombie");

		// Assert
		assertEquals(Arrays.asList("minecraft:zombie", "entity.minecraft.zombie", true),
				Arrays.asList(entity.getKey(), entity.getTranslationKey(),
						entity.getName() != null && !entity.getName().isEmpty()),
				"The registry name, localization key and localized name must be available");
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
		assertRefused(harnessConstants.ERROR_ENTITY_TYPE_UNKNOWN, "testkit:missing_entity",
				() -> new EntityTypeInfoInspector(() -> ignoredRegistryName -> null).lookup("testkit:missing_entity"),
				"The missing entity type must be reported");
	}

	private static void assertRefused(String errorKey, String entityTypeKey, Executable call, String message)
	{
		final HarnessRefusal refusal = assertThrows(HarnessRefusal.class, call, message);
		assertEquals(Arrays.asList(errorKey, entityTypeKey),
				Arrays.asList(refusal.getError().getKey(), refusal.getError().getDetails().get("entityType")), message);
	}
}
