package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.EntityTypeInfo;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.function.Function;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import net.minecraft.entity.EntityType;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;

/** Reads the registered entity type's stable and localized properties. */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class EntityTypeInfoInspector
{
	private final Supplier<Function<ResourceLocation, EntityType<?>>> entityTypeLookupProvider;

	EntityTypeInfoInspector()
	{
		this(() -> ForgeRegistries.ENTITIES::getValue);
	}

	EntityTypeInfo lookup(String key)
	{
		if (!RegistryNameValidator.isValid(key))
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_REQUEST_INVALID, "Invalid entity type registry name",
					"entityType", key);
		}
		final ResourceLocation registryName = new ResourceLocation(key);
		final EntityType<?> entityType = entityTypeLookupProvider.get().apply(registryName);
		if (entityType == null || !registryName.equals(entityType.getRegistryName()))
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_ENTITY_TYPE_UNKNOWN, registryName.toString(),
					"entityType", registryName.toString());
		}
		return describe(entityType);
	}

	static EntityTypeInfo describe(EntityType<?> entityType)
	{
		final ResourceLocation registryName = entityType.getRegistryName();
		if (registryName == null)
		{
			throw new IllegalStateException("An entity type has no registry name");
		}
		return new EntityTypeInfo().setKey(registryName.toString()).setName(entityType.getName().getString())
				.setTranslationKey(entityType.getTranslationKey());
	}
}
