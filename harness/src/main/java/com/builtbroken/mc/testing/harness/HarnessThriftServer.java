package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.HarnessService;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import org.apache.thrift.server.TServer;
import org.apache.thrift.server.TThreadPoolServer;
import org.apache.thrift.transport.TServerSocket;
import org.apache.thrift.transport.TTransportException;

/**
 * Apache Thrift server exposing the {@link HarnessService} API. It listens on
 * the loopback interface by default; set {@value #BIND_ADDRESS_PROPERTY} to
 * select another bind address. The launcher must provide
 * {@value #TOKEN_ENVIRONMENT_VARIABLE}; the server will not start without it.
 */
public class HarnessThriftServer
{
	public static final String BIND_ADDRESS_PROPERTY = "testkit.harness.thrift.bind";
	public static final String TOKEN_ENVIRONMENT_VARIABLE = "TESTKIT_HARNESS_TOKEN";

	private final int requestedPort;
	private final HarnessService.Iface handler;
	private final String tokenValue;

	private TServerSocket serverSocket;
	private TServer server;
	private Thread serverThread;
	private boolean running;

	/**
	 * @param port
	 *            TCP port to listen on; use 0 to pick any free port (see
	 *            {@link #getPort()})
	 * @param handler
	 *            implementation of the Thrift service
	 */
	public HarnessThriftServer(int port, HarnessService.Iface handler)
	{
		this(port, handler, System.getenv(TOKEN_ENVIRONMENT_VARIABLE));
	}

	/**
	 * @param port
	 *            TCP port to listen on; use 0 to pick any free port (see
	 *            {@link #getPort()})
	 * @param handler
	 *            implementation of the Thrift service
	 * @param token
	 *            launch token supplied by the process that starts the game
	 */
	public HarnessThriftServer(int port, HarnessService.Iface handler, String token)
	{
		this.requestedPort = port;
		this.handler = handler;
		this.tokenValue = token;
	}

	/**
	 * Binds the port and starts serving requests on a daemon thread.
	 */
	public synchronized void start() throws TTransportException
	{
		if (running)
		{
			throw new IllegalStateException("Harness Thrift server is already started");
		}
		final HarnessLaunchToken launchToken = HarnessLaunchToken.from(tokenValue);
		final InetSocketAddress address = new InetSocketAddress(resolveBindAddress(), requestedPort);
		serverSocket = new TServerSocket(address);
		try
		{
			final HarnessService.Processor<HarnessService.Iface> processor = new HarnessService.Processor<>(handler);
			server = new TThreadPoolServer(new TThreadPoolServer.Args(serverSocket)
					.processorFactory(new HarnessTokenProcessorFactory(processor, launchToken)));
			serverThread = new Thread(server::serve, "testkit-harness-thrift");
			serverThread.setDaemon(true);
			serverThread.start();
			running = true;
		} catch (RuntimeException e)
		{
			serverSocket.close();
			throw e;
		}
	}

	private static InetAddress resolveBindAddress() throws TTransportException
	{
		final String configuredAddress = System.getProperty(BIND_ADDRESS_PROPERTY);
		if (configuredAddress == null || configuredAddress.trim().isEmpty())
		{
			return InetAddress.getLoopbackAddress();
		}
		try
		{
			return InetAddress.getByName(configuredAddress.trim());
		} catch (UnknownHostException e)
		{
			throw new TTransportException("Unable to resolve harness bind address '" + configuredAddress + "'", e);
		}
	}

	/**
	 * Stops the server and releases its port. Safe to call when not started.
	 */
	public synchronized void stop()
	{
		if (!running)
		{
			return;
		}
		running = false;
		server.stop();
		serverSocket.close();
		try
		{
			serverThread.join(5000);
		} catch (InterruptedException e)
		{
			Thread.currentThread().interrupt();
		}
	}

	/**
	 * @return the port actually bound, or the requested port if the server is not
	 *         running
	 */
	public synchronized int getPort()
	{
		return running ? serverSocket.getServerSocket().getLocalPort() : requestedPort;
	}
}
