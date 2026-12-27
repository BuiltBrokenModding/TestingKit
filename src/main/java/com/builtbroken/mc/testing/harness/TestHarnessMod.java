package com.builtbroken.mc.testing.harness;

import java.util.function.BooleanSupplier;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Forge mod entry point for the live-game test harness.
 * <p>
 * When the {@value #THRIFT_PORT_PROPERTY} system property is set, an Apache
 * Thrift server is started during common setup so external test runners can
 * query the game. The server answers {@code isReady} with false until Forge
 * reports that loading is complete.
 */
@Mod(TestHarnessMod.MOD_ID)
@SuppressWarnings("PMD.TestClassWithoutTestCases")
public class TestHarnessMod
{
	public static final String MOD_ID = "testkit_harness";

	/**
	 * System property holding the TCP port for the Thrift server; the server is not
	 * started when it is absent.
	 */
	public static final String THRIFT_PORT_PROPERTY = "testkit.harness.thrift.port";

	private static final Logger LOGGER = LogManager.getLogger(TestHarnessMod.class);

	private final GameLoadState loadState;
	private HarnessThriftServer thriftServer;

	public TestHarnessMod()
	{
		final BooleanSupplier distributionCheck = DistExecutor
				.runForDist(() -> () -> ClientLoadCheck::isLoadingOverlayGone, () -> () -> () -> true);
		loadState = new GameLoadState(distributionCheck);

		FMLJavaModLoadingContext.get().getModEventBus().addListener(this::onCommonSetup);
		FMLJavaModLoadingContext.get().getModEventBus().addListener(this::onLoadComplete);
	}

	@SuppressWarnings("PMD.UnusedFormalParameter") // Forge event listeners must accept the event
	private void onCommonSetup(FMLCommonSetupEvent event)
	{
		final String portProperty = System.getProperty(THRIFT_PORT_PROPERTY);
		if (portProperty == null || portProperty.trim().isEmpty())
		{
			LOGGER.info("{} not set; harness Thrift server disabled", THRIFT_PORT_PROPERTY);
			return;
		}
		try
		{
			thriftServer = new HarnessThriftServer(Integer.parseInt(portProperty.trim()),
					new HarnessServiceHandler(loadState));
			thriftServer.start();
			Runtime.getRuntime().addShutdownHook(new Thread(thriftServer::stop, "testkit-harness-thrift-shutdown"));
			if (LOGGER.isInfoEnabled())
			{
				LOGGER.info("Harness Thrift server listening on 127.0.0.1:{}", thriftServer.getPort());
			}
		} catch (NumberFormatException e)
		{
			LOGGER.error("Invalid {} value '{}'; harness Thrift server disabled", THRIFT_PORT_PROPERTY, portProperty,
					e);
		} catch (org.apache.thrift.transport.TTransportException e)
		{
			LOGGER.error("Unable to start harness Thrift server on port {}", portProperty, e);
		}
	}

	@SuppressWarnings("PMD.UnusedFormalParameter") // Forge event listeners must accept the event
	private void onLoadComplete(FMLLoadCompleteEvent event)
	{
		loadState.markLoaded();
	}
}
