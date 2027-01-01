package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.builtbroken.mc.testing.harness.thrift.EntityTypeInfo;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.entity.EntityType;
import net.minecraft.util.registry.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@DisplayName("Entity type catalog inspector")
@Tag("integration")
class EntityTypeCatalogInspectorTest
{
	@BeforeAll
	static void registerMinecraft()
	{
		Bootstrap.register();
	}

	@Test
	@DisplayName("describes registered entity types in registry key order")
	void describesRegisteredEntityTypesInRegistryKeyOrder()
	{
		// Arrange
		final Supplier<Iterable<EntityType<?>>> entries = () -> Arrays.asList(EntityType.ZOMBIE, EntityType.COW);
		final EntityTypeCatalogInspector inspector = new EntityTypeCatalogInspector(entries);

		// Act
		final List<EntityTypeInfo> entityTypes = inspector.all();

		// Assert
		assertEquals(
				Arrays.asList("minecraft:cow", "minecraft:zombie", "entity.minecraft.cow", "entity.minecraft.zombie"),
				Arrays.asList(entityTypes.get(0).getKey(), entityTypes.get(1).getKey(),
						entityTypes.get(0).getTranslationKey(), entityTypes.get(1).getTranslationKey()),
				"Registry entries must be returned in stable key order with their entity type details");
	}

	@Test
	@DisplayName("reads the registered Forge entity type catalog")
	void readsRegisteredForgeEntityTypes()
	{
		// Act
		final List<EntityTypeInfo> entityTypes = new EntityTypeCatalogInspector().all();

		// Assert
		assertTrue(entityTypes.stream().anyMatch(entity -> "minecraft:zombie".equals(entity.getKey())),
				"The complete entity type catalog must include Minecraft's registered zombie type");
	}
}
