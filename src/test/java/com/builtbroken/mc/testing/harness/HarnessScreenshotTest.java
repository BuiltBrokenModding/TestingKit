package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.builtbroken.mc.testing.harness.thrift.EndpointUnavailable;
import com.builtbroken.mc.testing.harness.thrift.HarnessService;
import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.apache.thrift.transport.TSocket;
import org.apache.thrift.transport.TTransport;
import org.apache.thrift.transport.TTransportException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("Harness screenshot endpoint")
class HarnessScreenshotTest
{
	@TempDir
	Path tempDirectory;

	private FakeProbe probe;
	private HarnessServiceHandler handler;

	@BeforeEach
	void setUp()
	{
		probe = new FakeProbe();
		handler = new HarnessServiceHandler(new GameLoadState(), new GamePhaseTracker(), probe);
	}

	@Test
	@DisplayName("returns PNG bytes from the environment probe")
	void returnsProbeScreenshot() throws Exception
	{
		// Arrange
		probe.screenshot = ScreenshotPngEncoder.encode(1, 1, new int[]
		{0xFF336699});

		// Act
		final ByteBuffer screenshot = handler.takeScreenshot();

		// Assert
		assertArrayEquals(probe.screenshot, bytes(screenshot),
				"The endpoint must expose the screenshot bytes returned by the probe");
	}

	@Test
	@DisplayName("refuses screenshot capture on a dedicated server")
	void refusesDedicatedServerScreenshot()
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.DEDICATED_SERVER);
		probe.screenshot = new byte[]
		{1};

		// Act and assert
		assertThrows(EndpointUnavailable.class, () -> handler.takeScreenshot(),
				"A dedicated server must not capture a client window");
	}

	@Test
	@Tag("integration")
	@DisplayName("preserves PNG bytes over the authenticated Thrift wire")
	void screenshotSurvivesAThriftRoundTrip() throws Exception
	{
		// Arrange
		probe.screenshot = ScreenshotPngEncoder.encode(1, 1, new int[]
		{0xFF336699});
		final HarnessThriftServer server = new HarnessThriftServer(0, handler, HarnessThriftTestClient.TEST_TOKEN);
		server.start();

		// Act
		final byte[] screenshot;
		try (TTransport transport = openTransport(server.getPort()))
		{
			final HarnessService.Client client = HarnessThriftTestClient.authenticated(transport,
					HarnessThriftTestClient.TEST_TOKEN);
			screenshot = bytes(client.takeScreenshot());
		} finally
		{
			server.stop();
		}

		// Assert
		assertArrayEquals(probe.screenshot, screenshot, "PNG bytes must be preserved across the Thrift wire");
	}

	@Test
	@Tag("integration")
	@DisplayName("downloads a decodable PNG to a local file")
	void screenshotCanBeDownloadedToLocalFile() throws Exception
	{
		// Arrange
		probe.screenshot = ScreenshotPngEncoder.encode(2, 1, new int[]
		{0xFF336699, 0xFFFFCC00});
		final HarnessThriftServer server = new HarnessThriftServer(0, handler, HarnessThriftTestClient.TEST_TOKEN);
		server.start();
		final Path outputFile = tempDirectory.resolve("screenshots").resolve("capture.png");

		// Act
		final Path savedFile;
		try
		{
			savedFile = HarnessScreenshotClient.download(InetAddress.getLoopbackAddress().getHostAddress(),
					server.getPort(), HarnessThriftTestClient.TEST_TOKEN, outputFile);
		} finally
		{
			server.stop();
		}

		// Assert
		assertArrayEquals(probe.screenshot, Files.readAllBytes(savedFile),
				"The local file must contain the PNG returned by the endpoint");
	}

	private static byte[] bytes(ByteBuffer buffer)
	{
		final ByteBuffer copy = buffer.duplicate();
		final byte[] bytes = new byte[copy.remaining()];
		copy.get(bytes);
		return bytes;
	}

	private static TTransport openTransport(int port) throws TTransportException
	{
		final TTransport transport = new TSocket(InetAddress.getLoopbackAddress().getHostAddress(), port, 5000);
		transport.open();
		return transport;
	}

	private static class FakeProbe implements EnvironmentProbe
	{
		private Set<HarnessEnvironment> environments = EnumSet.of(HarnessEnvironment.CLIENT);
		private byte[] screenshot = new byte[0];

		@Override
		public Set<HarnessEnvironment> activeEnvironments()
		{
			return environments;
		}

		@Override
		public String side()
		{
			return "CLIENT";
		}

		@Override
		public String currentScreen()
		{
			return "";
		}

		@Override
		public byte[] takeScreenshot()
		{
			return screenshot.clone();
		}

		@Override
		public boolean loadingFailed()
		{
			return false;
		}

		@Override
		public int loadingWarnings()
		{
			return 0;
		}

		@Override
		public List<StartupMessage> startupMessages()
		{
			return Collections.emptyList();
		}
	}
}
