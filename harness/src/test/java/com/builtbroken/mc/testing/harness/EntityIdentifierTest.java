package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("unit")
@DisplayName("EntityIdentifier")
class EntityIdentifierTest
{
	private static final UUID EXPECTED = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings =
	{"069a79f4-44e9-4726-a5be-fca90e38aaf5", "069a79f444e94726a5befca90e38aaf5",
			"069A79F4-44E9-4726-A5BE-FCA90E38AAF5"})
	@DisplayName("reads a UUID with or without dashes")
	void readsUuid(String identifier)
	{
		assertEquals(Optional.of(EXPECTED), EntityIdentifier.uuid(identifier), "The UUID must be recognised");
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings =
	{"Dev", "Player_123", "1-2-3-4-5", "069a79f444e94726a5befca90e38aazz"})
	@DisplayName("treats anything else as a name")
	void leavesNamesAlone(String identifier)
	{
		assertEquals(Optional.empty(), EntityIdentifier.uuid(identifier), "A name must not be read as a UUID");
	}
}
