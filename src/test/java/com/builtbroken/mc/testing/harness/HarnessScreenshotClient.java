package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.HarnessService;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import javax.imageio.ImageIO;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.thrift.TException;
import org.apache.thrift.protocol.TBinaryProtocol;
import org.apache.thrift.transport.TSocket;
import org.apache.thrift.transport.TTransport;

/**
 * Small command-line client for downloading a screenshot from a running
 * harness.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class HarnessScreenshotClient
{
	private static final int ARGUMENT_COUNT = 3;
	private static final int SOCKET_TIMEOUT_MILLISECONDS = 30_000;
	private static final Logger LOGGER = LogManager.getLogger(HarnessScreenshotClient.class);

	public static void main(String[] args) throws Exception
	{
		if (args.length != ARGUMENT_COUNT)
		{
			throw new IllegalArgumentException("Usage: HarnessScreenshotClient <host> <port> <output-file>");
		}
		final String token = System.getenv(HarnessThriftServer.TOKEN_ENVIRONMENT_VARIABLE);
		if (token == null || token.trim().isEmpty())
		{
			throw new IllegalStateException("Harness launch token is missing from the environment");
		}
		final Path screenshot = download(args[0], Integer.parseInt(args[1]), token, Paths.get(args[2]));
		LOGGER.info("Saved PNG screenshot to {}", screenshot);
	}

	static Path download(String host, int port, String token, Path outputFile) throws IOException, TException
	{
		if (host == null || host.trim().isEmpty())
		{
			throw new IllegalArgumentException("Harness host must not be empty");
		}
		if (port < 1 || port > 65535)
		{
			throw new IllegalArgumentException("Harness port must be between 1 and 65535");
		}
		if (token == null || token.trim().isEmpty())
		{
			throw new IllegalArgumentException("Harness launch token must not be empty");
		}
		if (outputFile == null)
		{
			throw new IllegalArgumentException("Screenshot output path must not be null");
		}

		try (TTransport transport = new TSocket(host, port, SOCKET_TIMEOUT_MILLISECONDS))
		{
			transport.open();
			final TBinaryProtocol protocol = new TBinaryProtocol(transport);
			protocol.writeString(token);
			transport.flush();
			final HarnessService.Client client = new HarnessService.Client(protocol);
			final ByteBuffer response = client.takeScreenshot();
			if (response == null || !response.hasRemaining())
			{
				throw new IOException("Harness returned an empty screenshot");
			}
			final ByteBuffer copy = response.duplicate();
			final byte[] png = new byte[copy.remaining()];
			copy.get(png);
			final BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
			if (image == null)
			{
				throw new IOException("Harness response is not a readable PNG image");
			}

			final Path absoluteOutput = outputFile.toAbsolutePath().normalize();
			final Path parent = absoluteOutput.getParent();
			if (parent != null)
			{
				Files.createDirectories(parent);
			}
			Files.write(absoluteOutput, png);
			return absoluteOutput;
		}
	}
}
