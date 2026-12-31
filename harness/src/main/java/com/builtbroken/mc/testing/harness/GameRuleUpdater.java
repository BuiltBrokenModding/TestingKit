package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.GameRuleResult;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.world.GameRules;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class GameRuleUpdater
{
	/**
	 * @return the rule's value before and after
	 * @throws HarnessRefusal
	 *             if the rule is not registered or does not accept the value;
	 *             nothing was changed
	 */
	static GameRuleResult set(GameRules rules, String ruleName, String value)
	{
		if (ruleName == null || value == null)
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_REQUEST_INVALID, "A rule name and a value are required");
		}
		final CompoundNBT current = rules.write();
		if (!current.keySet().contains(ruleName))
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_GAMERULE_UNKNOWN, ruleName, "ruleName", ruleName);
		}

		final CompoundNBT update = new CompoundNBT();
		update.putString(ruleName, value);
		final GameRules candidate = new GameRules();
		candidate.read(current);
		candidate.read(update);
		if (!value.equals(candidate.write().getString(ruleName)))
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_GAMERULE_INVALID_VALUE, ruleName + "=" + value,
					"ruleName", ruleName, "value", value);
		}

		final String previous = current.getString(ruleName);
		rules.read(update);
		final String stored = rules.write().getString(ruleName);
		return new GameRuleResult(ruleName, previous, stored, !previous.equals(stored));
	}
}
