package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.WorldSnapshot;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraft.world.dimension.DimensionType;
import net.minecraft.world.storage.WorldInfo;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class WorldSnapshotFactory
{
	@SuppressWarnings("PMD.CloseResource") // Minecraft owns the world; the snapshot only reads its state.
	static WorldSnapshot fromWorld(World world)
	{
		final WorldInfo info = world.getWorldInfo();
		final CompoundNBT rules = world.getGameRules().write();
		final Map<String, String> gameRules = new LinkedHashMap<>();
		for (String name : rules.keySet())
		{
			gameRules.put(name, rules.getString(name));
		}
		final WorldSnapshot snapshot = new WorldSnapshot().setLoaded(true).setWorldName(info.getWorldName())
				.setGameMode(info.getGameType().getName()).setDifficulty(info.getDifficulty().name())
				.setHardcore(info.isHardcore()).setCommandsAllowed(info.areCommandsAllowed())
				.setGenerateStructures(info.isMapFeaturesEnabled()).setDifficultyLocked(info.isDifficultyLocked())
				.setWorldType(info.getGenerator().getName()).setGeneratorOptions(info.getGeneratorOptions().toString())
				.setSeed(info.getSeed()).setGameRules(gameRules);
		final String dimensionId = dimensionId(world.dimension.getType());
		if (dimensionId != null)
		{
			snapshot.setDimensionId(dimensionId);
		}
		return snapshot;
	}

	static String dimensionId(World world)
	{
		return dimensionId(world.dimension.getType());
	}

	static String dimensionId(DimensionType dimensionType)
	{
		final ResourceLocation registryName = dimensionType.getRegistryName();
		return registryName == null ? null : registryName.toString();
	}

	static WorldSnapshot unloaded(String dimensionId)
	{
		final WorldSnapshot snapshot = new WorldSnapshot().setLoaded(false).setGameRules(Collections.emptyMap());
		if (dimensionId != null)
		{
			snapshot.setDimensionId(dimensionId);
		}
		return snapshot;
	}
}
