package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.builtbroken.mc.testing.harness.thrift.BlockTypeInfo;
import com.builtbroken.mc.testing.harness.thrift.EndpointCatalog;
import com.builtbroken.mc.testing.harness.thrift.EndpointInfo;
import com.builtbroken.mc.testing.harness.thrift.HarnessFailure;
import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

@DisplayName("Harness block info call")
@Tag("unit")
class HarnessBlockInfoTest
{
	private static final String KEY = "minecraft:stone";

	private final FakeProbe probe = new FakeProbe();
	private final HarnessServiceHandler handler = new HarnessServiceHandler(new GameLoadState(), new GamePhaseTracker(),
			probe);

	@Test
	@DisplayName("a registry name returns block details")
	void registryNameReturnsBlockDetails() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT);

		// Act
		final BlockTypeInfo block = handler.getRegisteredBlock(KEY);

		// Assert
		assertEquals(Arrays.asList(probe.reply, KEY), Arrays.asList(block, probe.key),
				"The registry name and block properties must be returned");
	}

	@Test
	@DisplayName("block info lookup is available in every environment")
	void blockInfoLookupIsAvailableEverywhere() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.allOf(HarnessEnvironment.class);

		// Act
		final EndpointInfo info = find(handler.getEndpoints(), EndpointRegistry.GET_REGISTERED_BLOCK);

		// Assert
		assertEquals(Arrays.asList(Arrays.asList("CLIENT", "LAN_SERVER", "DEDICATED_SERVER"), true),
				Arrays.asList(info.getSupportedEnvironments(), info.isAvailable()),
				"Block registry lookup must be available in client and server environments");
	}

	@Test
	@DisplayName("the registry listing returns all block details")
	void registryListingReturnsBlockDetails() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT);

		// Act
		final List<BlockTypeInfo> blocks = handler.getRegisteredBlocks();

		// Assert
		assertEquals(probe.blocks, blocks, "Every registered block must be returned with its properties");
	}

	@Test
	@DisplayName("block registry listing is available in every environment")
	void blockRegistryListingIsAvailableEverywhere() throws Exception
	{
		// Arrange
		probe.environments = EnumSet.allOf(HarnessEnvironment.class);

		// Act
		final EndpointInfo info = find(handler.getEndpoints(), EndpointRegistry.GET_REGISTERED_BLOCKS);

		// Assert
		assertEquals(Arrays.asList(Arrays.asList("CLIENT", "LAN_SERVER", "DEDICATED_SERVER"), true),
				Arrays.asList(info.getSupportedEnvironments(), info.isAvailable()),
				"Block registry listing must be available in client and server environments");
	}

	@Test
	@DisplayName("an empty registry name is rejected")
	void rejectsEmptyRegistryNames()
	{
		// Arrange
		probe.environments = EnumSet.of(HarnessEnvironment.CLIENT);

		// Act and assert
		assertRefused(harnessConstants.ERROR_REQUEST_INVALID, () -> handler.getRegisteredBlock(""),
				"A registry name is required");
	}

	private static void assertRefused(String key, Executable call, String message)
	{
		final HarnessFailure failure = assertThrows(HarnessFailure.class, call, message);
		assertEquals(Arrays.asList("getRegisteredBlock", key),
				Arrays.asList(failure.getEndpoint(), failure.getError().getKey()), message);
	}

	private static EndpointInfo find(EndpointCatalog catalog, String name)
	{
		for (EndpointInfo info : catalog.getEndpoints())
		{
			if (info.getName().equals(name))
			{
				return info;
			}
		}
		throw new AssertionError("Catalog does not list " + name);
	}

	private static class FakeProbe implements EnvironmentProbe
	{
		private final BlockTypeInfo reply = new BlockTypeInfo(KEY, "Stone").setTranslationKey("block.minecraft.stone");
		private final List<BlockTypeInfo> blocks = Collections.singletonList(reply);
		private Set<HarnessEnvironment> environments;
		private String key;

		@Override
		public Set<HarnessEnvironment> activeEnvironments()
		{
			return environments;
		}

		@Override
		public BlockTypeInfo blockInfo(String requestedKey)
		{
			key = requestedKey;
			return reply;
		}

		@Override
		public List<BlockTypeInfo> registeredBlocks()
		{
			return blocks;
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
