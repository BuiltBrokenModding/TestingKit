package com.builtbroken.mc.testing.harness;

/**
 * Kinds of running game an endpoint can work in. The constant names are part of
 * the wire API, as they are returned by {@code getEndpoints}.
 */
public enum HarnessEnvironment
{
	/** A physical Minecraft client. */
	CLIENT,
	/**
	 * The integrated server a client hosts, for a single-player world or a world
	 * opened to LAN. Only active on a client, and only while a world is loaded.
	 */
	LAN_SERVER,
	/** A dedicated server process. */
	DEDICATED_SERVER
}
