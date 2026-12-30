package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Checks the built harness jar. ForgeGradle's {@code fg.deobf} drops transitive
 * dependencies, so the jar has to carry Thrift itself, relocated to avoid
 * clashing with other mods.
 */
@DisplayName("Harness jar")
class HarnessJarTest
{
	private static final String JAR_PROPERTY = "testkit.harness.jar";

	@Test
	@DisplayName("bundles a relocated copy of Thrift")
	void bundlesRelocatedThrift() throws IOException
	{
		try (JarFile jar = openJar())
		{
			assertNotNull(
					jar.getEntry("com/builtbroken/mc/testing/harness/shaded/thrift/server/TThreadPoolServer.class"),
					"The jar must contain the relocated Thrift server");
		}
	}

	@Test
	@DisplayName("has no classes that are in or point to the original Thrift package")
	void doesNotUseTheOriginalThriftPackage() throws IOException
	{
		final List<String> offenders = new ArrayList<>();
		try (JarFile jar = openJar())
		{
			for (final JarEntry entry : Collections.list(jar.entries()))
			{
				final String name = entry.getName();
				if (name.endsWith(".class")
						&& (name.startsWith("org/apache/thrift/") || read(jar, entry).contains("org/apache/thrift/")))
				{
					offenders.add(name);
				}
			}
		}
		assertEquals(Collections.emptyList(), offenders, "These classes would need Thrift from the classpath");
	}

	@Test
	@DisplayName("packages the harness access transformers for Forge")
	void packagesAccessTransformer() throws IOException
	{
		try (JarFile jar = openJar())
		{
			final JarEntry entry = jar.getJarEntry("META-INF/accesstransformer.cfg");
			final String transformer = entry == null ? "" : read(jar, entry);
			assertTrue(
					entry != null
							&& transformer.contains("public net.minecraft.client.KeyboardListener func_197963_a(JII)V")
							&& transformer.contains("public net.minecraft.client.MouseHelper func_198023_a(JIII)V")
							&& transformer.contains("public net.minecraft.client.MouseHelper func_198022_b(JDD)V"),
					"The harness jar must contain the Forge access transformers for the keyboard and mouse callbacks");
		}
	}

	private static JarFile openJar() throws IOException
	{
		final String path = System.getProperty(JAR_PROPERTY);
		assertNotNull(path, "Run through Gradle, which sets " + JAR_PROPERTY);
		return new JarFile(new File(path));
	}

	private static String read(final JarFile jar, final JarEntry entry) throws IOException
	{
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final byte[] buffer = new byte[4096];
		try (InputStream input = jar.getInputStream(entry))
		{
			for (int read = input.read(buffer); read != -1; read = input.read(buffer))
			{
				bytes.write(buffer, 0, read);
			}
		}
		return new String(bytes.toByteArray(), StandardCharsets.ISO_8859_1);
	}
}
