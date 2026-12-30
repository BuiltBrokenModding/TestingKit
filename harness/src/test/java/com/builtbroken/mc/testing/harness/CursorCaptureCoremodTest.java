package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import javax.script.Invocable;
import javax.script.ScriptEngine;
import javax.script.ScriptException;
import jdk.nashorn.api.scripting.NashornScriptEngineFactory;
import jdk.nashorn.api.scripting.ScriptObjectMirror;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

@DisplayName("Cursor capture coremod")
class CursorCaptureCoremodTest
{
	private static final String SCRIPT_LIST = "/META-INF/coremods.json";
	private static final String SCRIPT = "/coremods/cursor_capture.js";
	private static final String TRANSFORMER = "testkit_harness_cursor_capture";
	private static final String CURSOR_METHOD_DESCRIPTOR = "(JIDD)V";

	private final String originalSetting = System.getProperty(ClientInputBlock.BLOCK_PROPERTY);

	@AfterEach
	void restoreSetting()
	{
		if (originalSetting == null)
		{
			System.clearProperty(ClientInputBlock.BLOCK_PROPERTY);
		} else
		{
			System.setProperty(ClientInputBlock.BLOCK_PROPERTY, originalSetting);
		}
	}

	@Test
	@DisplayName("is listed for Forge to load")
	void isListed() throws IOException
	{
		// Act
		final String list = new String(bytes(SCRIPT_LIST), StandardCharsets.UTF_8);

		// Assert
		assertTrue(list.contains("\"" + SCRIPT.substring(1) + "\""), "coremods.json must list the script");
	}

	@Test
	@DisplayName("skips the OS cursor call while OS input is blocked")
	void skipsCursorCallWhenBlocked() throws Exception
	{
		// Arrange
		final Class<?> patched = patchedFixture();
		System.setProperty(ClientInputBlock.BLOCK_PROPERTY, "true");

		// Act
		call(patched);

		// Assert
		assertEquals(0, calls(patched), "A blocked client must never move or lock the OS cursor");
	}

	@Test
	@DisplayName("leaves the OS cursor call alone otherwise")
	void keepsCursorCallWhenNotBlocked() throws Exception
	{
		// Arrange
		final Class<?> patched = patchedFixture();
		System.clearProperty(ClientInputBlock.BLOCK_PROPERTY);

		// Act
		call(patched);

		// Assert
		assertEquals(1, calls(patched), "Manual runs must keep normal mouse capture");
	}

	@Test
	@DisplayName("patches exactly one method of the real InputMappings")
	void patchesRealInputMappings() throws Exception
	{
		// Arrange
		final ClassNode node = read("/net/minecraft/client/util/InputMappings.class");
		final int[] sizes = node.methods.stream().mapToInt(method -> method.instructions.size()).toArray();

		// Act
		transform(node);

		// Assert
		final List<String> changed = IntStream.range(0, sizes.length)
				.filter(index -> node.methods.get(index).instructions.size() != sizes[index])
				.mapToObj(index -> node.methods.get(index).desc).collect(Collectors.toList());
		assertEquals(Collections.singletonList(CURSOR_METHOD_DESCRIPTOR), changed,
				"Only the cursor position and mode method may be patched");
	}

	private static void call(Class<?> type) throws ReflectiveOperationException
	{
		final Method method = type.getMethod("setCursorPosAndMode", long.class, int.class, double.class, double.class);
		method.invoke(null, 1L, 0, 0.0D, 0.0D);
	}

	private static int calls(Class<?> type) throws ReflectiveOperationException
	{
		return (int) type.getMethod("calls").invoke(null);
	}

	private static Class<?> patchedFixture() throws IOException, ScriptException, NoSuchMethodException
	{
		final ClassNode node = read("/" + CursorCaptureFixture.class.getName().replace('.', '/') + ".class");
		transform(node);
		final ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
		node.accept(writer);
		return new DefiningLoader().define(CursorCaptureFixture.class.getName(), writer.toByteArray());
	}

	/** Runs the shipped script the way Forge's coremod engine does. */
	@SuppressWarnings("unchecked")
	private static void transform(ClassNode node) throws IOException, ScriptException, NoSuchMethodException
	{
		final ScriptEngine engine = new NashornScriptEngineFactory()
				.getScriptEngine(name -> name.startsWith("org.objectweb.asm."));
		try (InputStream stream = CursorCaptureCoremodTest.class.getResourceAsStream(SCRIPT))
		{
			assertNotNull(stream, "Missing coremod script " + SCRIPT);
			try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8))
			{
				engine.eval(reader);
			}
		}
		final Map<String, ScriptObjectMirror> transformers = (Map<String, ScriptObjectMirror>) ((Invocable) engine)
				.invokeFunction("initializeCoreMod");
		((ScriptObjectMirror) transformers.get(TRANSFORMER).getMember("transformer")).call(null, node);
	}

	private static ClassNode read(String resource) throws IOException
	{
		final ClassNode node = new ClassNode(Opcodes.ASM6);
		new ClassReader(bytes(resource)).accept(node, 0);
		return node;
	}

	private static byte[] bytes(String resource) throws IOException
	{
		try (InputStream stream = CursorCaptureCoremodTest.class.getResourceAsStream(resource))
		{
			assertNotNull(stream, "Missing resource " + resource);
			final java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
			final byte[] buffer = new byte[4096];
			for (int read = stream.read(buffer); read >= 0; read = stream.read(buffer))
			{
				output.write(buffer, 0, read);
			}
			return output.toByteArray();
		}
	}

	private static final class DefiningLoader extends ClassLoader
	{
		DefiningLoader()
		{
			super(Thread.currentThread().getContextClassLoader());
		}

		Class<?> define(String name, byte[] code)
		{
			return defineClass(name, code, 0, code.length);
		}
	}
}
