package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.builtbroken.mc.testing.harness.thrift.HarnessService;
import java.net.InetAddress;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.thrift.TException;
import org.apache.thrift.transport.TSocket;
import org.apache.thrift.transport.TTransport;
import org.apache.thrift.transport.TTransportException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@DisplayName("Harness Thrift server")
class HarnessThriftServerTest
{
	private static final int TIMEOUT_MS = 5000;
	private static final String INTEGRATION_TAG = "integration";

	private GameLoadState loadState;
	private HarnessThriftServer server;

	@BeforeEach
	void setUp() throws TTransportException
	{
		loadState = new GameLoadState();
		server = new HarnessThriftServer(0, new HarnessServiceHandler(loadState), HarnessThriftTestClient.TEST_TOKEN);
		server.start();
	}

	@AfterEach
	void tearDown()
	{
		server.stop();
	}

	@Test
	@Tag(INTEGRATION_TAG)
	@DisplayName("requires an externally supplied launch token")
	void doesNotStartWithoutAnExternallySuppliedToken()
	{
		final HarnessThriftServer tokenlessServer = new HarnessThriftServer(0,
				new HarnessServiceHandler(new GameLoadState()), null);
		try
		{
			assertThrows(TTransportException.class, tokenlessServer::start,
					"The server must fail closed when no launch token is supplied");
		} finally
		{
			tokenlessServer.stop();
		}
	}

	@Test
	@Tag(INTEGRATION_TAG)
	@DisplayName("authenticates a connection and allows later endpoint calls")
	void validTokenAuthenticatesConnectionAndAllowsEndpoints() throws Exception
	{
		try (TTransport transport = openTransport(server.getPort()))
		{
			final HarnessService.Client client = HarnessThriftTestClient.authenticated(transport,
					HarnessThriftTestClient.TEST_TOKEN);
			client.isReady();
			assertTrue(client.getEndpoints().getEndpointsSize() > 0, "One authentication must cover later calls");
		}
	}

	@Test
	@Tag(INTEGRATION_TAG)
	@DisplayName("rejects a missing token before endpoint dispatch")
	void missingTokenIsRejectedBeforeEndpointsAreDispatched() throws Exception
	{
		try (TTransport transport = openTransport(server.getPort()))
		{
			final HarnessService.Client client = HarnessThriftTestClient.unauthenticated(transport);
			assertThrows(TException.class, client::getEndpoints, "getEndpoints must require authentication");
		}
	}

	@Test
	@Tag(INTEGRATION_TAG)
	@DisplayName("rejects an incorrect token before endpoint dispatch")
	void incorrectTokenIsRejectedBeforeEndpointsAreDispatched() throws Exception
	{
		try (TTransport transport = openTransport(server.getPort()))
		{
			final HarnessService.Client client = HarnessThriftTestClient.authenticated(transport, "incorrect-token");
			assertThrows(TException.class, client::getEndpoints, "An incorrect token must not reach the handler");
		}
	}

	@Test
	@Tag(INTEGRATION_TAG)
	@DisplayName("keeps authentication scoped to its connection")
	void authenticationIsScopedToItsConnection() throws Exception
	{
		try (TTransport authenticatedTransport = openTransport(server.getPort());
				TTransport unauthenticatedTransport = openTransport(server.getPort()))
		{
			final HarnessService.Client authenticatedClient = HarnessThriftTestClient
					.authenticated(authenticatedTransport, HarnessThriftTestClient.TEST_TOKEN);
			final HarnessService.Client unauthenticatedClient = HarnessThriftTestClient
					.unauthenticated(unauthenticatedTransport);

			authenticatedClient.getEndpoints();
			assertThrows(TException.class, unauthenticatedClient::getEndpoints,
					"A different connection must present the token independently");
		}
	}

	@Test
	void isReadyIsFalseBeforeGameIsFullyLoaded() throws Exception
	{
		assertFalse(isReadyOverTheWire(), "isReady must be false until loading completes");
	}

	@Test
	void isReadyIsTrueOnceGameIsFullyLoaded() throws Exception
	{
		loadState.markLoaded();

		assertTrue(isReadyOverTheWire(), "isReady must be true after loading completes");
	}

	@Test
	void serverBindsToAnEphemeralPortWhenPortZeroIsRequested()
	{
		assertNotEquals(0, server.getPort(), "Server should report the port it actually bound");
	}

	@Test
	void configuredBindAddressAllowsConnectionsThroughNetworkInterface() throws Exception
	{
		final InetAddress hostAddress = InetAddress.getLocalHost();
		Assumptions.assumeFalse(hostAddress.isAnyLocalAddress() || hostAddress.isLoopbackAddress(),
				"A non-loopback interface is required to verify external binding");

		final String previousBindAddress = System.getProperty(HarnessThriftServer.BIND_ADDRESS_PROPERTY);
		System.setProperty(HarnessThriftServer.BIND_ADDRESS_PROPERTY, hostAddress.getHostAddress());
		final HarnessThriftServer configuredServer = new HarnessThriftServer(0,
				new HarnessServiceHandler(new GameLoadState()), HarnessThriftTestClient.TEST_TOKEN);
		try
		{
			configuredServer.start();
			assertFalse(isReadyOverTheWire(hostAddress.getHostAddress(), configuredServer.getPort()),
					"A newly started game should report not ready");
		} finally
		{
			configuredServer.stop();
			if (previousBindAddress == null)
			{
				System.clearProperty(HarnessThriftServer.BIND_ADDRESS_PROPERTY);
			} else
			{
				System.setProperty(HarnessThriftServer.BIND_ADDRESS_PROPERTY, previousBindAddress);
			}
		}
	}

	@Test
	void isReadyIsFalseWhileAdditionalLoadCheckFails() throws Exception
	{
		final GameLoadState clientState = new GameLoadState(() -> false);
		clientState.markLoaded();

		assertFalse(new HarnessServiceHandler(clientState).isReady(),
				"Loading overlay still showing must report not ready");
	}

	@Test
	void isReadyIsTrueOnceAdditionalLoadCheckPasses() throws Exception
	{
		final AtomicBoolean overlayGone = new AtomicBoolean();
		final GameLoadState clientState = new GameLoadState(overlayGone::get);
		clientState.markLoaded();
		overlayGone.set(true);

		assertTrue(new HarnessServiceHandler(clientState).isReady(), "Loaded game with overlay gone must report ready");
	}

	@Test
	void stoppedServerRefusesConnections()
	{
		assertThrows(TTransportException.class, this::connectAfterStopping, "Stopped server must refuse connections");
	}

	private void connectAfterStopping() throws TTransportException
	{
		final int port = server.getPort();
		server.stop();
		openTransport(port).close();
	}

	private boolean isReadyOverTheWire() throws Exception
	{
		return isReadyOverTheWire(InetAddress.getLoopbackAddress().getHostAddress(), server.getPort());
	}

	private static boolean isReadyOverTheWire(String host, int port) throws Exception
	{
		try (TTransport transport = openTransport(host, port))
		{
			return HarnessThriftTestClient.authenticated(transport, HarnessThriftTestClient.TEST_TOKEN).isReady();
		}
	}

	private static TTransport openTransport(int port) throws TTransportException
	{
		return openTransport(InetAddress.getLoopbackAddress().getHostAddress(), port);
	}

	private static TTransport openTransport(String host, int port) throws TTransportException
	{
		final TTransport transport = new TSocket(host, port, TIMEOUT_MS);
		transport.open();
		return transport;
	}
}
