package com.builtbroken.mc.testing.gameview;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Picks the run configuration the game view launches by default.
 */
final class RunProfileChoice
{

	private static final String CLIENT_TASK = "runClient";
	private static final String CLIENT = "client";

	private RunProfileChoice()
	{
	}

	/**
	 * The remembered profile, else one that looks like it starts the client, else
	 * the one selected in the IDE, else the first. Null if there are no profiles.
	 */
	static <T> T choose(List<T> profiles, Function<T, String> id, Function<T, String> name, String rememberedId,
			String selectedId)
	{
		return first(profiles, profile -> id.apply(profile).equals(rememberedId))
				.or(() -> first(profiles, profile -> name.apply(profile).equalsIgnoreCase(CLIENT_TASK)))
				.or(() -> first(profiles, profile -> name.apply(profile).toLowerCase(Locale.ROOT).contains(CLIENT)))
				.or(() -> first(profiles, profile -> id.apply(profile).equals(selectedId)))
				.or(() -> profiles.stream().findFirst()).orElse(null);
	}

	private static <T> Optional<T> first(List<T> profiles, Predicate<T> matches)
	{
		return profiles.stream().filter(matches).findFirst();
	}
}
