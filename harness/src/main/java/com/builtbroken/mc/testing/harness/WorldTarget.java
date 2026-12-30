package com.builtbroken.mc.testing.harness;

import lombok.Value;

/**
 * Which world to read: the one a server player is in, a server dimension, or,
 * with neither set, the local client's.
 */
@Value
class WorldTarget
{
	String player;
	String dimensionId;
}
