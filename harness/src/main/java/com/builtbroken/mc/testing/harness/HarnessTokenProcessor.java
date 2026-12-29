package com.builtbroken.mc.testing.harness;

import org.apache.thrift.TException;
import org.apache.thrift.TProcessor;
import org.apache.thrift.protocol.TProtocol;

final class HarnessTokenProcessor implements TProcessor
{
	private final TProcessor delegate;
	private final HarnessLaunchToken token;
	private boolean authenticated;

	HarnessTokenProcessor(TProcessor delegate, HarnessLaunchToken token)
	{
		this.delegate = delegate;
		this.token = token;
	}

	@Override
	public void process(TProtocol input, TProtocol output) throws TException
	{
		if (!authenticated)
		{
			final String candidate = input.readString();
			if (!token.matches(candidate))
			{
				throw authenticationFailed();
			}
			authenticated = true;
		}
		delegate.process(input, output);
	}

	private static TException authenticationFailed()
	{
		return new TException("Harness connection authentication failed");
	}
}
