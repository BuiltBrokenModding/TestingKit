package com.builtbroken.mc.testing.harness;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import lombok.Getter;

/**
 * Describes one harness endpoint and the environments it can work in.
 */
public final class EndpointDefinition
{
	@Getter
	private final String name;
	@Getter
	private final String description;
	private final Set<HarnessEnvironment> supportedEnvironments;

	public EndpointDefinition(String name, String description, Set<HarnessEnvironment> supportedEnvironments)
	{
		this.name = name;
		this.description = description;
		this.supportedEnvironments = Collections.unmodifiableSet(EnumSet.copyOf(supportedEnvironments));
	}

	/**
	 * @return environments the endpoint works in, in declaration order
	 */
	public Set<HarnessEnvironment> getSupportedEnvironments()
	{
		return supportedEnvironments;
	}

	/**
	 * @param active
	 *            environments the game is running in right now
	 * @return true if at least one of them is supported by this endpoint
	 */
	public boolean isUsableIn(Set<HarnessEnvironment> active)
	{
		for (HarnessEnvironment environment : active)
		{
			if (supportedEnvironments.contains(environment))
			{
				return true;
			}
		}
		return false;
	}
}
