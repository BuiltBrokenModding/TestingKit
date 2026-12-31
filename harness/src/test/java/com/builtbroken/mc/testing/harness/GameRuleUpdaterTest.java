package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.builtbroken.mc.testing.harness.thrift.GameRuleResult;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.GameRules;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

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
		GameRuleUpdater.set(rules, DAYLIGHT_CYCLE_RULE, FALSE_VALUE);

		// Assert
		assertEquals(Arrays.asList(FALSE_VALUE, originalKeepInventory),
				Arrays.asList(rules.write().getString(DAYLIGHT_CYCLE_RULE),
						rules.write().getString(KEEP_INVENTORY_RULE)),
				"A valid update must store the requested value without changing other rules");
	}

	@Test
	void reportsTheValuesOfEachConsecutiveUpdate()
	{
		// Arrange
		final GameRules rules = new GameRules();

		// Act
		final GameRuleResult first = GameRuleUpdater.set(rules, DAYLIGHT_CYCLE_RULE, FALSE_VALUE);
		final GameRuleResult repeated = GameRuleUpdater.set(rules, DAYLIGHT_CYCLE_RULE, FALSE_VALUE);
		final GameRuleResult restored = GameRuleUpdater.set(rules, DAYLIGHT_CYCLE_RULE, "true");

		// Assert
		assertEquals(
				Arrays.asList(new GameRuleResult(DAYLIGHT_CYCLE_RULE, "true", FALSE_VALUE, true),
						new GameRuleResult(DAYLIGHT_CYCLE_RULE, FALSE_VALUE, FALSE_VALUE, false),
						new GameRuleResult(DAYLIGHT_CYCLE_RULE, FALSE_VALUE, "true", true)),
				Arrays.asList(first, repeated, restored), "Each call must report its own values");
	}

	@Test
	void rejectsUnknownRulesAndInvalidValuesWithoutChangingRules()
	{
		// Arrange
		final GameRules rules = new GameRules();
		final String originalDaylightCycle = rules.write().getString(DAYLIGHT_CYCLE_RULE);

		// Act
		final HarnessRefusal unknownRule = refusalOf(() -> GameRuleUpdater.set(rules, UNKNOWN_RULE, FALSE_VALUE));
		final HarnessRefusal invalidValue = refusalOf(
				() -> GameRuleUpdater.set(rules, DAYLIGHT_CYCLE_RULE, INVALID_VALUE));

		// Assert
		final Map<String, String> invalidDetails = new HashMap<>();
		invalidDetails.put("ruleName", DAYLIGHT_CYCLE_RULE);
		invalidDetails.put("value", INVALID_VALUE);
		assertEquals(
				Arrays.asList(harnessConstants.ERROR_GAMERULE_UNKNOWN,
						Collections.singletonMap("ruleName", UNKNOWN_RULE),
						harnessConstants.ERROR_GAMERULE_INVALID_VALUE, invalidDetails, originalDaylightCycle),
				Arrays.asList(unknownRule.getError().getKey(), unknownRule.getError().getDetails(),
						invalidValue.getError().getKey(), invalidValue.getError().getDetails(),
						rules.write().getString(DAYLIGHT_CYCLE_RULE)),
				"Unknown rules and rejected values must not mutate existing rules");
	}

	private static HarnessRefusal refusalOf(Executable call)
	{
		return assertThrows(HarnessRefusal.class, call, "The update must be refused");
	}
}
