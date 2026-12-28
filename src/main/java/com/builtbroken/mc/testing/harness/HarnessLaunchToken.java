package com.builtbroken.mc.testing.harness;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.apache.thrift.transport.TTransportException;

final class HarnessLaunchToken
{
	private final String value;

	private HarnessLaunchToken(String value)
	{
		this.value = value;
	}

	static HarnessLaunchToken from(String value) throws TTransportException
	{
		if (value == null || value.trim().isEmpty())
		{
			throw new TTransportException(
					"Missing required environment variable " + HarnessThriftServer.TOKEN_ENVIRONMENT_VARIABLE);
		}
		return new HarnessLaunchToken(value);
	}

	boolean matches(String candidate)
	{
		if (candidate == null || candidate.length() != value.length())
		{
			return false;
		}
		return MessageDigest.isEqual(value.getBytes(StandardCharsets.UTF_8),
				candidate.getBytes(StandardCharsets.UTF_8));
	}
}
