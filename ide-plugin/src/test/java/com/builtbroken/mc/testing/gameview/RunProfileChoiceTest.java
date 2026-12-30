package com.builtbroken.mc.testing.gameview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
@DisplayName("RunProfileChoice")
class RunProfileChoiceTest
{

	private static String choose(List<String> profiles, String remembered, String selected)
	{
		return RunProfileChoice.choose(profiles, Function.identity(), Function.identity(), remembered, selected);
	}

	@Test
	@DisplayName("keeps the remembered profile")
	void remembered()
	{
		assertEquals("Server", choose(List.of("runClient", "Server"), "Server", "runClient"));
	}

	@Test
	@DisplayName("prefers runClient over other client profiles")
	void runClient()
	{
		assertEquals("runClient", choose(List.of("Client tests", "runClient"), "deleted", "Client tests"));
	}

	@Test
	@DisplayName("falls back to a profile with client in its name")
	void client()
	{
		assertEquals("Minecraft Client", choose(List.of("Server", "Minecraft Client"), null, "Server"));
	}

	@Test
	@DisplayName("falls back to the profile selected in the IDE")
	void selected()
	{
		assertEquals("b", choose(List.of("a", "b"), null, "b"));
	}

	@Test
	@DisplayName("falls back to the first profile")
	void first()
	{
		assertEquals("a", choose(List.of("a", "b"), null, null));
	}

	@Test
	@DisplayName("chooses nothing when there are no profiles")
	void none()
	{
		assertNull(choose(List.of(), "runClient", null));
	}
}
