package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.builtbroken.mc.testing.harness.thrift.ContainerSlot;
import com.builtbroken.mc.testing.harness.thrift.ContainerSlots;
import com.builtbroken.mc.testing.harness.thrift.HarnessService;
import com.builtbroken.mc.testing.harness.thrift.Item;
import com.builtbroken.mc.testing.harness.thrift.ItemStack;
import com.builtbroken.mc.testing.harness.thrift.ScreenBounds;
import java.net.InetAddress;
import java.util.Arrays;
import java.util.EnumSet;
import org.apache.thrift.transport.TSocket;
import org.apache.thrift.transport.TTransport;
import org.apache.thrift.transport.TTransportException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@DisplayName("Harness container slots endpoint")
class HarnessContainerSlotsEndpointTest
{
	@Test
	@Tag("unit")
	@DisplayName("returns the probe's active-screen snapshot")
	void handlerReturnsContainerSlotsFromProbe() throws Exception
	{
		// Arrange
		final EnvironmentProbe probe = mock(EnvironmentProbe.class);
		final ContainerSlots expected = containerSlots();
		when(probe.activeEnvironments()).thenReturn(EnumSet.of(HarnessEnvironment.CLIENT));
		when(probe.currentContainerSlots()).thenReturn(expected);
		final HarnessServiceHandler handler = handler(probe);

		// Act
		final ContainerSlots actual = handler.getContainerSlots();

		// Assert
		assertSame(expected, actual, "The handler must return the active screen's slot snapshot");
	}

	@Test
	@Tag("integration")
	@DisplayName("preserves every slot over the Thrift wire")
	void containerSlotsSurviveARoundTripOverTheWire() throws Exception
	{
		// Arrange
		final EnvironmentProbe probe = mock(EnvironmentProbe.class);
		final ContainerSlots expected = containerSlots();
		when(probe.activeEnvironments()).thenReturn(EnumSet.of(HarnessEnvironment.CLIENT));
		when(probe.currentContainerSlots()).thenReturn(expected);
		final HarnessThriftServer server = new HarnessThriftServer(0, handler(probe),
				HarnessThriftTestClient.TEST_TOKEN);
		server.start();

		// Act
		final ContainerSlots actual;
		try (TTransport transport = openTransport(server.getPort()))
		{
			final HarnessService.Client client = HarnessThriftTestClient.authenticated(transport,
					HarnessThriftTestClient.TEST_TOKEN);
			actual = client.getContainerSlots();
		} finally
		{
			server.stop();
		}

		// Assert
		assertEquals(expected, actual, "Screen identity, slot indexes and item details must survive the wire");
	}

	private static ContainerSlots containerSlots()
	{
		return new ContainerSlots().setScreen("DispenserScreen")
				.setSlots(Arrays.asList(
						new ContainerSlot().setIndex(0)
								.setBounds(new ScreenBounds().setStartX(12).setStartY(34).setEndX(28).setEndY(50))
								.setStack(new ItemStack().setItem(new Item().setKey("minecraft:coal").setName("Coal"))
										.setCount(4)),
						new ContainerSlot().setIndex(36)
								.setBounds(new ScreenBounds().setStartX(20).setStartY(80).setEndX(36).setEndY(96))));
	}

	private static HarnessServiceHandler handler(EnvironmentProbe probe)
	{
		return new HarnessServiceHandler(new GameLoadState(), new GamePhaseTracker(), probe);
	}

	private static TTransport openTransport(int port) throws TTransportException
	{
		final TTransport transport = new TSocket(InetAddress.getLoopbackAddress().getHostAddress(), port, 5000);
		transport.open();
		return transport;
	}
}
