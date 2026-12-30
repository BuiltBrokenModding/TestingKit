package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.EntityInfo;
import com.builtbroken.mc.testing.harness.thrift.PlayerInfo;
import com.builtbroken.mc.testing.harness.thrift.Vec3d;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.GameType;

/**
 * Copies entity state into the harness wire types. Must be called on the thread
 * that owns the entity.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class EntityInfoFactory
{
	static EntityInfo fromEntity(Entity entity)
	{
		final EntityInfo info = new EntityInfo().setUuid(entity.getUniqueID().toString())
				.setEntityId(entity.getEntityId()).setType(String.valueOf(entity.getType().getRegistryName()))
				.setDisplayName(entity.getDisplayName().getString())
				.setPosition(new Vec3d(entity.posX, entity.posY, entity.posZ)).setYaw(entity.rotationYaw)
				.setPitch(entity.rotationPitch).setDimensionId(WorldSnapshotFactory.dimensionId(entity.world))
				.setAlive(entity.isAlive()).setOnGround(entity.onGround);
		if (entity instanceof LivingEntity)
		{
			final LivingEntity living = (LivingEntity) entity;
			info.setHealth(living.getHealth()).setMaxHealth(living.getMaxHealth());
		}
		return info;
	}

	/**
	 * @param gameMode
	 *            passed in because the client and server track it in different
	 *            places
	 */
	static PlayerInfo fromPlayer(PlayerEntity player, GameType gameMode)
	{
		return new PlayerInfo().setEntity(fromEntity(player)).setName(player.getGameProfile().getName())
				.setGameMode(gameMode.getName()).setFoodLevel(player.getFoodStats().getFoodLevel())
				.setSaturation(player.getFoodStats().getSaturationLevel()).setExperienceLevel(player.experienceLevel)
				.setSelectedSlot(player.inventory.currentItem).setFlying(player.abilities.isFlying);
	}
}
