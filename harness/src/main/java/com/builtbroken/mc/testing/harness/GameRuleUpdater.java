package com.builtbroken.mc.testing.harness;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.world.GameRules;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class GameRuleUpdater
{
	static boolean set(GameRules rules, String ruleName, String value)
	{
		if (rules == null || ruleName == null || value == null)
		{
			return false;
		}
		final CompoundNBT current = rules.write();
		if (!current.keySet().contains(ruleName))
		{
			return false;
		}

		final CompoundNBT update = new CompoundNBT();
		update.putString(ruleName, value);
		final GameRules candidate = new GameRules();
		candidate.read(current);
		candidate.read(update);
		if (!value.equals(candidate.write().getString(ruleName)))
		{
			return false;
		}

		rules.read(update);
		return value.equals(rules.write().getString(ruleName));
	}
}
