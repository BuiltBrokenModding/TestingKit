package com.builtbroken.mc.testing.harness;

import org.apache.thrift.TProcessor;
import org.apache.thrift.TProcessorFactory;
import org.apache.thrift.transport.TTransport;

final class HarnessTokenProcessorFactory extends TProcessorFactory
{
	private final HarnessLaunchToken token;

	HarnessTokenProcessorFactory(TProcessor processor, HarnessLaunchToken token)
	{
		super(processor);
		this.token = token;
	}

	@Override
	public TProcessor getProcessor(TTransport transport)
	{
		return new HarnessTokenProcessor(super.getProcessor(transport), token);
	}
}
