package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.EntityInfo;
import com.builtbroken.mc.testing.harness.thrift.PlayerAim;
import com.builtbroken.mc.testing.harness.thrift.PlayerInfo;
import com.builtbroken.mc.testing.harness.thrift.Vec3d;
import java.util.HashMap;
import java.util.Map;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.entity.Entity;
import net.minecraft.entity.FlyingEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.monster.VexEntity;
import net.minecraft.entity.passive.BatEntity;
import net.minecraft.entity.passive.ParrotEntity;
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
				.setEntityId(entity.getEntityId()).setKey(String.valueOf(entity.getType().getRegistryName()))
				.setName(entity.getDisplayName().getString())
				.setPosition(new Vec3d(entity.posX, entity.posY, entity.posZ)).setYaw(entity.rotationYaw)
				.setPitch(entity.rotationPitch).setDimensionId(WorldSnapshotFactory.dimensionId(entity.world))
				.setIsAlive(entity.isAlive()).setIsGrounded(entity.onGround).setIsFlying(isFlying(entity));
		return info.setProperties(properties(entity));
	}

	/**
	 * @param creative
	 *            whether the player is in creative mode, which reaches half a block
	 *            further than the other modes
	 */
	static PlayerAim aim(PlayerEntity player, boolean creative)
	{
		final double reach = player.getAttribute(PlayerEntity.REACH_DISTANCE).getValue();
		return new PlayerAim().setYaw(player.rotationYaw).setPitch(player.rotationPitch)
				.setEyePosition(new Vec3d(player.posX, player.posY + player.getEyeHeight(), player.posZ))
				.setReach(creative ? reach : reach - 0.5);
	}

	/**
	 * Minecraft has no flag shared by all entities, so each way of flying is
	 * checked.
	 */
	static boolean isFlying(Entity entity)
	{
		if (entity instanceof PlayerEntity && ((PlayerEntity) entity).abilities.isFlying)
		{
			return true;
		}
		if (entity instanceof LivingEntity && ((LivingEntity) entity).isElytraFlying())
		{
			return true;
		}
		return !entity.onGround && isFlyingMob(entity);
	}

	private static boolean isFlyingMob(Entity entity)
	{
		if (entity instanceof BatEntity)
		{
			return !((BatEntity) entity).getIsBatHanging();
		}
		return entity instanceof FlyingEntity || entity instanceof ParrotEntity || entity instanceof VexEntity
				|| entity instanceof WitherEntity || entity instanceof EnderDragonEntity;
	}

	static Map<String, String> properties(Entity entity)
	{
		final Map<String, String> properties = new HashMap<>();
		if (entity instanceof LivingEntity)
		{
			final LivingEntity living = (LivingEntity) entity;
			properties.put("health", String.valueOf(living.getHealth()));
			properties.put("max_health", String.valueOf(living.getMaxHealth()));
		}
		return properties;
	}

	/**
	 * @param gameMode
	 *            passed in because the client and server track it in different
	 *            places
	 */
	static PlayerInfo fromPlayer(PlayerEntity player, GameType gameMode)
	{
		final EntityInfo entity = fromEntity(player);
		return new PlayerInfo().setEntity(entity).setName(player.getGameProfile().getName())
				.setGameMode(gameMode.getName()).setFoodLevel(player.getFoodStats().getFoodLevel())
				.setSaturation(player.getFoodStats().getSaturationLevel()).setExperienceLevel(player.experienceLevel)
				.setSelectedSlot(player.inventory.currentItem).setIsFlying(entity.isFlying)
				.setHealth(player.getHealth()).setMaxHealth(player.getMaxHealth());
	}
}
