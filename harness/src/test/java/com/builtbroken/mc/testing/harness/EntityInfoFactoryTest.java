package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.builtbroken.mc.testing.harness.thrift.BoundingBox;
import com.builtbroken.mc.testing.harness.thrift.EntityInfo;
import com.builtbroken.mc.testing.harness.thrift.Vec3d;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.monster.GhastEntity;
import net.minecraft.entity.passive.BatEntity;
import net.minecraft.util.math.AxisAlignedBB;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Entity info")
class EntityInfoFactoryTest
{
	@Test
	@DisplayName("names properties in lowercase snake case")
	void namesPropertiesInSnakeCase()
	{
		// Arrange
		final LivingEntity living = mock(LivingEntity.class);
		when(living.getHealth()).thenReturn(8F);
		when(living.getMaxHealth()).thenReturn(10F);
		final Map<String, String> expected = new HashMap<>();
		expected.put("health", "8.0");
		expected.put("max_health", "10.0");

		// Act
		final Map<String, String> properties = EntityInfoFactory.properties(living);

		// Assert
		assertEquals(expected, properties, "Property keys must be lowercase snake case");
	}

	@Test
	@DisplayName("reports elytra gliding as flying")
	void reportsGlidingAsFlying()
	{
		// Arrange
		final LivingEntity living = mock(LivingEntity.class);
		when(living.isElytraFlying()).thenReturn(true);

		// Act
		final boolean flying = EntityInfoFactory.isFlying(living);

		// Assert
		assertTrue(flying, "A gliding entity is flying");
	}

	@Test
	@DisplayName("reports an airborne flying mob as flying")
	void reportsAirborneFlyingMob()
	{
		// Arrange
		final GhastEntity ghast = mock(GhastEntity.class);

		// Act
		final boolean flying = EntityInfoFactory.isFlying(ghast);

		// Assert
		assertTrue(flying, "A ghast off the ground is flying");
	}

	@Test
	@DisplayName("does not report a hanging bat as flying")
	void ignoresHangingBat()
	{
		// Arrange
		final BatEntity bat = mock(BatEntity.class);
		when(bat.getIsBatHanging()).thenReturn(true);

		// Act
		final boolean flying = EntityInfoFactory.isFlying(bat);

		// Assert
		assertFalse(flying, "A hanging bat is not flying");
	}

	@Test
	@DisplayName("does not report a falling walking entity as flying")
	void ignoresFallingEntity()
	{
		// Arrange
		final LivingEntity living = mock(LivingEntity.class);

		// Act
		final boolean flying = EntityInfoFactory.isFlying(living);

		// Assert
		assertFalse(flying, "Being off the ground alone is not flying");
	}

	@Test
	@DisplayName("reports the physical box in world coordinates")
	void reportsBoundingBox()
	{
		// Arrange
		final Entity entity = entity();

		// Act
		final EntityInfo info = EntityInfoFactory.describeBody(entity, new EntityInfo());

		// Assert
		assertEquals(box(1, 2, 3, 2, 4, 4), info.getBoundingBox(), "The box must be the entity's own");
	}

	@Test
	@DisplayName("grows the click box by the collision border")
	void reportsClickBox()
	{
		// Arrange
		final Entity entity = entity();
		when(entity.canBeCollidedWith()).thenReturn(true);
		when(entity.getCollisionBorderSize()).thenReturn(0.5F);

		// Act
		final EntityInfo info = EntityInfoFactory.describeBody(entity, new EntityInfo());

		// Assert
		assertEquals(box(0.5, 1.5, 2.5, 2.5, 4.5, 4.5), info.getClickBox(), "Every side must grow by the border");
	}

	@Test
	@DisplayName("aims at the middle of the click box")
	void reportsAimPoint()
	{
		// Arrange
		final Entity entity = entity();
		when(entity.canBeCollidedWith()).thenReturn(true);

		// Act
		final EntityInfo info = EntityInfoFactory.describeBody(entity, new EntityInfo());

		// Assert
		assertEquals(new Vec3d(1.5, 3, 3.5), info.getAimPoint(), "The aim point must be inside the box");
	}

	@Test
	@DisplayName("has no click box or aim point for an entity the crosshair passes through")
	void omitsClickBoxWhenNotTargetable()
	{
		// Arrange
		final Entity entity = entity();

		// Act
		final EntityInfo info = EntityInfoFactory.describeBody(entity, new EntityInfo());

		// Assert
		assertEquals(Arrays.asList(null, null), Arrays.asList(info.getClickBox(), info.getAimPoint()),
				"There is nothing to click or aim at");
	}

	@Test
	@DisplayName("has no click box for a spectator")
	void omitsClickBoxOfSpectator()
	{
		// Arrange
		final Entity entity = entity();
		when(entity.canBeCollidedWith()).thenReturn(true);
		when(entity.isSpectator()).thenReturn(true);

		// Act
		final EntityInfo info = EntityInfoFactory.describeBody(entity, new EntityInfo());

		// Assert
		assertNull(info.getClickBox(), "A spectator cannot be clicked");
	}

	@Test
	@DisplayName("reports the solid box of an entity others cannot move into")
	void reportsCollisionBox()
	{
		// Arrange
		final Entity entity = entity();
		when(entity.getCollisionBoundingBox()).thenReturn(new AxisAlignedBB(1, 2, 3, 2, 3, 4));

		// Act
		final EntityInfo info = EntityInfoFactory.describeBody(entity, new EntityInfo());

		// Assert
		assertEquals(box(1, 2, 3, 2, 3, 4), info.getCollisionBox(), "The solid box must be reported");
	}

	@Test
	@DisplayName("has no collision box for an entity others can overlap")
	void omitsCollisionBox()
	{
		// Arrange
		final Entity entity = entity();

		// Act
		final EntityInfo info = EntityInfoFactory.describeBody(entity, new EntityInfo());

		// Assert
		assertNull(info.getCollisionBox(), "The entity is not solid");
	}

	@Test
	@DisplayName("reports motion")
	void reportsVelocity()
	{
		// Arrange
		final Entity entity = entity();
		when(entity.getMotion()).thenReturn(new net.minecraft.util.math.Vec3d(0.1, -0.2, 0.3));

		// Act
		final EntityInfo info = EntityInfoFactory.describeBody(entity, new EntityInfo());

		// Assert
		assertEquals(new Vec3d(0.1, -0.2, 0.3), info.getVelocity(), "The velocity must be the entity's motion");
	}

	@Test
	@DisplayName("identifies the ridden entity by UUID")
	void reportsVehicle()
	{
		// Arrange
		final Entity entity = entity();
		final Entity vehicle = mock(Entity.class);
		when(vehicle.getUniqueID()).thenReturn(new UUID(0, 1));
		when(entity.getRidingEntity()).thenReturn(vehicle);

		// Act
		final EntityInfo info = EntityInfoFactory.describeBody(entity, new EntityInfo());

		// Assert
		assertEquals(new UUID(0, 1).toString(), info.getVehicleUuid(), "The vehicle must be identified");
	}

	@Test
	@DisplayName("identifies the riders by UUID")
	void reportsPassengers()
	{
		// Arrange
		final Entity entity = entity();
		final Entity rider = mock(Entity.class);
		when(rider.getUniqueID()).thenReturn(new UUID(0, 2));
		when(entity.getPassengers()).thenReturn(Arrays.asList(rider));

		// Act
		final EntityInfo info = EntityInfoFactory.describeBody(entity, new EntityInfo());

		// Assert
		assertEquals(Collections.singletonList(new UUID(0, 2).toString()), info.getPassengerUuids(),
				"Each rider must be identified");
	}

	/** A still entity with a one by two by one box, which nothing can target. */
	private static Entity entity()
	{
		final Entity entity = mock(Entity.class);
		when(entity.getBoundingBox()).thenReturn(new AxisAlignedBB(1, 2, 3, 2, 4, 4));
		when(entity.getMotion()).thenReturn(net.minecraft.util.math.Vec3d.ZERO);
		return entity;
	}

	private static BoundingBox box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ)
	{
		return new BoundingBox(new Vec3d(minX, minY, minZ), new Vec3d(maxX, maxY, maxZ));
	}
}
