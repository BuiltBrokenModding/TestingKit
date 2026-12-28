package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.HarnessService;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.thrift.TException;
import org.apache.thrift.protocol.TBinaryProtocol;
import org.apache.thrift.transport.TTransport;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class HarnessThriftTestClient
{
	static final String TEST_TOKEN = "test-harness-launch-token";

	static HarnessService.Client authenticated(TTransport transport, String token) throws TException
	{
		final TBinaryProtocol protocol = new TBinaryProtocol(transport);
		protocol.writeString(token);
		transport.flush();
		return new HarnessService.Client(protocol);
	}

	static HarnessService.Client unauthenticated(TTransport transport)
	{
		return new HarnessService.Client(new TBinaryProtocol(transport));
	}
}
