package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.EntityTypeInfo;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import net.minecraft.entity.EntityType;
import net.minecraftforge.registries.ForgeRegistries;

/** Reads every registered entity type's stable and localized properties. */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class EntityTypeCatalogInspector
{
	private final Supplier<Iterable<EntityType<?>>> entityTypesProvider;

	EntityTypeCatalogInspector()
	{
		this(() -> ForgeRegistries.ENTITIES.getValues());
	}

	List<EntityTypeInfo> all()
	{
		final List<EntityTypeInfo> entities = new ArrayList<>();
		for (EntityType<?> entityType : entityTypesProvider.get())
		{
			entities.add(EntityTypeInfoInspector.describe(entityType));
		}
		entities.sort(Comparator.comparing(EntityTypeInfo::getKey));
		return entities;
	}
}
