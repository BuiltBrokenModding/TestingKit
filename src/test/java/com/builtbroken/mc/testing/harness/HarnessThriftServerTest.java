package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.builtbroken.mc.testing.harness.thrift.HarnessService;
import java.net.InetAddress;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.thrift.protocol.TBinaryProtocol;
import org.apache.thrift.transport.TSocket;
import org.apache.thrift.transport.TTransport;
import org.apache.thrift.transport.TTransportException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HarnessThriftServerTest
{
	private static final int TIMEOUT_MS = 5000;

	private GameLoadState loadState;
	private HarnessThriftServer server;

	@BeforeEach
	void setUp() throws TTransportException
	{
		loadState = new GameLoadState();
		server = new HarnessThriftServer(0, new HarnessServiceHandler(loadState));
		server.start();
	}

	@AfterEach
	void tearDown()
	{
		server.stop();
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
		try (TTransport transport = openTransport(server.getPort()))
		{
			return new HarnessService.Client(new TBinaryProtocol(transport)).isReady();
		}
	}

	private static TTransport openTransport(int port) throws TTransportException
	{
		final TTransport transport = new TSocket(InetAddress.getLoopbackAddress().getHostAddress(), port, TIMEOUT_MS);
		transport.open();
		return transport;
	}
}
