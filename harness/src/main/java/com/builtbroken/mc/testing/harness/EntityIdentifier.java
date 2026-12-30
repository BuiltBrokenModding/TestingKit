package com.builtbroken.mc.testing.harness;

import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Tells apart the two ways a harness caller can name an entity: by UUID or by
 * player name.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class EntityIdentifier
{
	private static final Pattern DASHED = Pattern
			.compile("\\p{XDigit}{8}-\\p{XDigit}{4}-\\p{XDigit}{4}-\\p{XDigit}{4}-\\p{XDigit}{12}");
	private static final Pattern UNDASHED = Pattern
			.compile("(\\p{XDigit}{8})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{12})");
	/**
	 * @param identifier
	 *            a UUID with or without dashes, or a player name
	 * @return the UUID, or empty when the identifier is not one
	 */
	static Optional<UUID> uuid(String identifier)
	{
		if (DASHED.matcher(identifier).matches())
		{
			return Optional.of(UUID.fromString(identifier));
		}
		if (UNDASHED.matcher(identifier).matches())
		{
			return Optional.of(UUID.fromString(UNDASHED.matcher(identifier).replaceFirst("$1-$2-$3-$4-$5")));
		}
		return Optional.empty();
	}
}
