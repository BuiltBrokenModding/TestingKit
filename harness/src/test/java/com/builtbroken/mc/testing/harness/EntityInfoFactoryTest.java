package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.monster.GhastEntity;
import net.minecraft.entity.passive.BatEntity;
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
}
