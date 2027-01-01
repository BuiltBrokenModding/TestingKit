package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.builtbroken.mc.testing.harness.thrift.BlockTypeInfo;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.Arrays;
import net.minecraft.util.registry.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

@DisplayName("Block type info inspector")
@Tag("integration")
class BlockTypeInfoInspectorTest
{
	private final BlockTypeInfoInspector inspector = new BlockTypeInfoInspector();

	@BeforeAll
	static void registerMinecraft()
	{
		Bootstrap.register();
	}

	@Test
	@DisplayName("returns registry and localization properties")
	void describesARegisteredBlockType()
	{
		// Act
		final BlockTypeInfo block = inspector.lookup("minecraft:stone");

		// Assert
		assertEquals(Arrays.asList("minecraft:stone", "block.minecraft.stone", true),
				Arrays.asList(block.getKey(), block.getTranslationKey(),
						block.getName() != null && !block.getName().isEmpty()),
				"The registry name, localization key and localized name must be available");
	}

	@Test
	@DisplayName("rejects malformed registry names")
	void rejectsMalformedRegistryNames()
	{
		// Act and assert
		assertRefused(harnessConstants.ERROR_REQUEST_INVALID, "not a registry name",
				() -> inspector.lookup("not a registry name"), "The malformed name must be rejected");
	}

	@Test
	@DisplayName("reports an unknown registry name")
	void reportsUnknownRegistryNames()
	{
		// Act and assert
		assertRefused(harnessConstants.ERROR_BLOCK_UNKNOWN, "testkit:missing_block",
				() -> new BlockTypeInfoInspector(() -> ignoredRegistryName -> null).lookup("testkit:missing_block"),
				"The missing block must be reported");
	}

	private static void assertRefused(String errorKey, String blockKey, Executable call, String message)
	{
		final HarnessRefusal refusal = assertThrows(HarnessRefusal.class, call, message);
		assertEquals(Arrays.asList(errorKey, blockKey),
				Arrays.asList(refusal.getError().getKey(), refusal.getError().getDetails().get("block")), message);
	}
}
