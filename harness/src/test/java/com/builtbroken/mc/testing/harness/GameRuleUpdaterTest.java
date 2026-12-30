package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import net.minecraft.world.GameRules;
import org.junit.jupiter.api.Test;

class GameRuleUpdaterTest
{
	private static final String DAYLIGHT_CYCLE_RULE = "doDaylightCycle";
	private static final String KEEP_INVENTORY_RULE = "keepInventory";
	private static final String FALSE_VALUE = "false";
	private static final String INVALID_VALUE = "invalid";
	private static final String UNKNOWN_RULE = "testkit:missing";

	@Test
	void updatesARegisteredRuleWithoutChangingOtherRules()
	{
		// Arrange
		final GameRules rules = new GameRules();
		final String originalKeepInventory = rules.write().getString(KEEP_INVENTORY_RULE);

		// Act
		final boolean updated = GameRuleUpdater.set(rules, DAYLIGHT_CYCLE_RULE, FALSE_VALUE);

		// Assert
		assertEquals(Arrays.asList(true, FALSE_VALUE, originalKeepInventory),
				Arrays.asList(updated, rules.write().getString(DAYLIGHT_CYCLE_RULE),
						rules.write().getString(KEEP_INVENTORY_RULE)),
				"A valid update must store the requested value without changing other rules");
	}

	@Test
	void rejectsUnknownRulesAndInvalidValuesWithoutChangingRules()
	{
		// Arrange
		final GameRules rules = new GameRules();
		final String originalDaylightCycle = rules.write().getString(DAYLIGHT_CYCLE_RULE);

		// Act
		final boolean unknownRuleUpdated = GameRuleUpdater.set(rules, UNKNOWN_RULE, FALSE_VALUE);
		final boolean invalidValueUpdated = GameRuleUpdater.set(rules, DAYLIGHT_CYCLE_RULE, INVALID_VALUE);

		// Assert
		assertEquals(Arrays.asList(false, false, originalDaylightCycle),
				Arrays.asList(unknownRuleUpdated, invalidValueUpdated, rules.write().getString(DAYLIGHT_CYCLE_RULE)),
				"Unknown rules and rejected values must not mutate existing rules");
	}
}
