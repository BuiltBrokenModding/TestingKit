package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.builtbroken.mc.testing.harness.thrift.ScreenBounds;
import com.builtbroken.mc.testing.harness.thrift.CreativeTabInfo;
import com.builtbroken.mc.testing.harness.thrift.CreativeTabsInfo;
import com.builtbroken.mc.testing.harness.thrift.ScreenElement;
import com.builtbroken.mc.testing.harness.thrift.ScreenElementContent;
import com.builtbroken.mc.testing.harness.thrift.ScreenElementEntry;
import com.builtbroken.mc.testing.harness.thrift.ScreenElementType;
import com.builtbroken.mc.testing.harness.thrift.ScreenInfo;
import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import java.net.InetAddress;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.thrift.transport.TSocket;
import org.apache.thrift.transport.TTransport;
import org.apache.thrift.transport.TTransportException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

@DisplayName("Harness screen endpoint")
class HarnessScreenTest
{
	private FakeProbe probe;
	private HarnessServiceHandler handler;

	@Test
	void screenElementTypeIsAnEnum() throws Exception
	{
		assertEquals(ScreenElementType.class, ScreenElement.class.getMethod("getType").getReturnType(),
				"Screen element types must use the ScreenElementType Thrift enum");
	}

	@Test
	void screenElementsFieldIsNamedElements() throws Exception
	{
		assertEquals(List.class, ScreenInfo.class.getMethod("getElements").getReturnType(),
				"Screen elements must be exposed through the elements field");
	}

	@Test
	void screenElementsFieldRetainsItsThriftId()
	{
		assertEquals((short) 2, ScreenInfo._Fields.findByName("elements").getThriftFieldId(),
				"Renaming the field must preserve its Thrift field ID");
	}

	@Test
	@DisplayName("adds element content as field 8 without renumbering existing fields")
	void screenElementContentUsesTheNextThriftId()
	{
		// Act
		final List<String> fields = Arrays.stream(ScreenElement._Fields.values())
				.map(field -> field.getThriftFieldId() + ":" + field.getFieldName()).collect(Collectors.toList());

		// Assert
		assertEquals(Arrays.asList("1:className", "2:type", "3:enabled", "4:visible", "5:clickable", "6:bounds",
				"7:properties", "8:content"), fields, "Existing Thrift field IDs must remain stable");
	}

	@BeforeEach
	void setUp()
	{
		probe = new FakeProbe();
		handler = new HarnessServiceHandler(new GameLoadState(), new GamePhaseTracker(), probe);
	}

	@Test
	void screenReportsNameAndOrderedElements() throws Exception
	{
		// Arrange
		probe.screen = "OptionsScreen";
		probe.uiItems = Arrays.asList(
				new ScreenElement().setClassName("example.ui.Label").setType(ScreenElementType.COMPONENT)
						.setProperties(Collections.emptyMap()),
				new ScreenElement().setClassName("example.ui.ConfirmButton").setType(ScreenElementType.WIDGET)
						.setEnabled(true).setVisible(true).setClickable(true)
						.setBounds(new ScreenBounds().setStartX(12).setStartY(24).setEndX(92).setEndY(44))
						.setProperties(Collections.singletonMap("role", "confirm")));

		// Act
		final ScreenInfo screen = handler.getScreen();

		// Assert
		assertEquals(new ScreenInfo().setScreen(probe.screen).setElements(probe.uiItems), screen,
				"Screen name and child elements must be grouped in the screen endpoint result");
	}

	@Test
	void absentScreenReportsEmptyNameAndElements() throws Exception
	{
		// Act
		final ScreenInfo screen = handler.getScreen();

		// Assert
		assertEquals(new ScreenInfo().setScreen("").setElements(Collections.emptyList()), screen,
				"No active screen must be represented by an empty name and element list");
	}

	@Test
	void creativeTabsEndpointReturnsTheProbeSnapshot() throws Exception
	{
		// Arrange
		probe.creativeTabs = creativeTabsSnapshot();

		// Act
		final CreativeTabsInfo tabs = handler.getCreativeTabs();

		// Assert
		assertEquals(creativeTabsSnapshot(), tabs,
				"The creative tabs endpoint must expose stable IDs, selected state and optional bounds");
	}

	@Test
	@Tag("integration")
	@DisplayName("preserves screen information over the Thrift wire")
	void screenInfoSurvivesARoundTripOverTheWire() throws Exception
	{
		// Arrange
		probe.screen = "MainMenuScreen";
		probe.uiItems = Collections.singletonList(new ScreenElement().setClassName("example.ui.ButtonWidget")
				.setType(ScreenElementType.WIDGET).setEnabled(true).setVisible(true).setClickable(true)
				.setBounds(new ScreenBounds().setStartX(1).setStartY(2).setEndX(31).setEndY(22))
				.setProperties(Collections.singletonMap("role", "confirm")));
		final HarnessThriftServer server = new HarnessThriftServer(0, handler, HarnessThriftTestClient.TEST_TOKEN);
		server.start();

		// Act
		final ScreenInfo screen;
		try (TTransport transport = openTransport(server.getPort()))
		{
			screen = HarnessThriftTestClient.authenticated(transport, HarnessThriftTestClient.TEST_TOKEN).getScreen();
		} finally
		{
			server.stop();
		}

		// Assert
		assertEquals(handler.getScreen(), screen, "Screen information received over the wire must match the handler");
	}

	@Test
	@Tag("integration")
	@DisplayName("preserves creative tab identities and bounds over the Thrift wire")
	void creativeTabsSurviveARoundTripOverTheWire() throws Exception
	{
		// Arrange
		probe.creativeTabs = creativeTabsSnapshot();
		final HarnessThriftServer server = new HarnessThriftServer(0, handler, HarnessThriftTestClient.TEST_TOKEN);
		server.start();

		// Act
		final CreativeTabsInfo tabs;
		try (TTransport transport = openTransport(server.getPort()))
		{
			tabs = HarnessThriftTestClient.authenticated(transport, HarnessThriftTestClient.TEST_TOKEN)
					.getCreativeTabs();
		} finally
		{
			server.stop();
		}

		// Assert
		assertEquals(creativeTabsSnapshot(), tabs, "Creative tab names and clickable bounds must survive the wire");
	}

	@ParameterizedTest
	@MethodSource("elementContents")
	@Tag("integration")
	@DisplayName("keeps absent, empty and filled element content distinct over the Thrift wire")
	void elementContentSurvivesARoundTripOverTheWire(ScreenElementContent content) throws Exception
	{
		// Arrange
		final ScreenElement element = new ScreenElement().setClassName("example.ui.List")
				.setType(ScreenElementType.COMPONENT).setProperties(Collections.emptyMap()).setContent(content);
		probe.screen = "WorldSelectionScreen";
		probe.uiItems = Collections.singletonList(element);
		final HarnessThriftServer server = new HarnessThriftServer(0, handler, HarnessThriftTestClient.TEST_TOKEN);
		server.start();

		// Act
		final ScreenInfo screen;
		try (TTransport transport = openTransport(server.getPort()))
		{
			screen = HarnessThriftTestClient.authenticated(transport, HarnessThriftTestClient.TEST_TOKEN).getScreen();
		} finally
		{
			server.stop();
		}

		// Assert
		assertEquals(content, screen.getElements().get(0).getContent(), "Element content must survive the wire");
	}

	static Stream<ScreenElementContent> elementContents()
	{
		return Stream.of(null, new ScreenElementContent().setText(""),
				new ScreenElementContent().setEntries(Collections.emptyList()),
				new ScreenElementContent().setText("Master volume: 75%").setSliderValue(0.75D),
				new ScreenElementContent().setEntries(
						Arrays.asList(new ScreenElementEntry().setId("first").setLabel("First").setSelected(true),
								new ScreenElementEntry().setId("second").setLabel("Second").setSelected(false))));
	}

	private static CreativeTabsInfo creativeTabsSnapshot()
	{
		return new CreativeTabsInfo().setScreen("CreativeScreen")
				.setTabs(
						Arrays.asList(
								new CreativeTabInfo().setId("itemGroup.buildingBlocks").setName("Building Blocks")
										.setPage(0)
										.setBounds(new ScreenBounds().setStartX(100).setStartY(20).setEndX(128)
												.setEndY(52)),
								new CreativeTabInfo().setId("example:mod_tab").setName("Mod Tab").setPage(3)))
				.setSelectedTabId("example:mod_tab").setCurrentPage(3).setPageCount(4);
	}

	private static TTransport openTransport(int port) throws TTransportException
	{
		final TTransport transport = new TSocket(InetAddress.getLoopbackAddress().getHostAddress(), port, 5000);
		transport.open();
		return transport;
	}

	private static class FakeProbe implements EnvironmentProbe
	{
		private String screen = "";
		private List<ScreenElement> uiItems = Collections.emptyList();
		private CreativeTabsInfo creativeTabs;

		@Override
		public Set<HarnessEnvironment> activeEnvironments()
		{
			return EnumSet.of(HarnessEnvironment.CLIENT);
		}

		@Override
		public String side()
		{
			return "CLIENT";
		}

		@Override
		public String currentScreen()
		{
			return screen;
		}

		@Override
		public List<ScreenElement> currentScreenUIItems()
		{
			return uiItems;
		}

		@Override
		public CreativeTabsInfo currentCreativeTabs()
		{
			return creativeTabs;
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
