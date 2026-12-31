package com.builtbroken.mc.testing.harness;

import java.util.function.BooleanSupplier;
import net.minecraft.block.Block;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.minecraftforge.fml.event.lifecycle.InterModEnqueueEvent;
import net.minecraftforge.fml.event.lifecycle.InterModProcessEvent;
import net.minecraftforge.fml.event.server.FMLServerStartedEvent;
import net.minecraftforge.fml.event.server.FMLServerStartingEvent;
import net.minecraftforge.fml.event.server.FMLServerStoppedEvent;
import net.minecraftforge.fml.event.server.FMLServerStoppingEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Forge mod entry point for the live-game test harness.
 * <p>
 * When the {@value #THRIFT_PORT_PROPERTY} system property and
 * {@value HarnessThriftServer#TOKEN_ENVIRONMENT_VARIABLE} environment variable
 * are set, an Apache Thrift server is started as soon as the mod is
 * constructed, which is the earliest point mod code runs (before registries are
 * created), so external test runners can query the game while it is still
 * booting. The server answers {@code isReady} with false until Forge reports
 * that loading is complete, and {@code getStatus} reports the lifecycle phase
 * the game has reached.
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
	private final GamePhaseTracker phaseTracker = new GamePhaseTracker();
	private HarnessThriftServer thriftServer;
	private final HarnessServiceHandler handler;

	public TestHarnessMod()
	{
		phaseTracker.record(GamePhase.MOD_CONSTRUCT);

		final BooleanSupplier distributionCheck = DistExecutor
				.runForDist(() -> () -> ClientLoadCheck::isLoadingOverlayGone, () -> () -> () -> true);
		final BooleanSupplier shutdownCheck = DistExecutor.runForDist(() -> () -> ClientLoadCheck::isShuttingDown,
				() -> () -> () -> false);
		loadState = new GameLoadState(distributionCheck, shutdownCheck);
		handler = new HarnessServiceHandler(loadState, phaseTracker, new ForgeEnvironmentProbe());

		registerPhaseListeners(FMLJavaModLoadingContext.get().getModEventBus());
		startThriftServer();
	}

	private void registerPhaseListeners(IEventBus modEventBus)
	{
		modEventBus.addListener((RegistryEvent.NewRegistry event) -> phaseTracker.record(GamePhase.REGISTRIES_CREATED));
		// Blocks are the first registry Forge populates; later registries need no phase
		// of their own
		modEventBus.addGenericListener(Block.class,
				(RegistryEvent.Register<Block> event) -> phaseTracker.record(GamePhase.REGISTRY_POPULATION));
		modEventBus.addListener((FMLCommonSetupEvent event) -> phaseTracker.record(GamePhase.COMMON_SETUP));
		modEventBus.addListener((InterModEnqueueEvent event) -> phaseTracker.record(GamePhase.ENQUEUE_IMC));
		modEventBus.addListener((InterModProcessEvent event) -> phaseTracker.record(GamePhase.PROCESS_IMC));
		modEventBus.addListener(this::onLoadComplete);

		DistExecutor.runWhenOn(Dist.CLIENT, () -> () -> ClientPhaseHooks.register(phaseTracker, modEventBus));
		DistExecutor.runWhenOn(Dist.DEDICATED_SERVER, () -> () -> ServerPhaseHooks.register(phaseTracker, modEventBus));
		DistExecutor.runWhenOn(Dist.CLIENT, () -> () -> ClientAimAccess.register());
		DistExecutor.runWhenOn(Dist.CLIENT, () -> () -> ClientTickWaits.register(this::afterClientTick));
		ServerAimAccess.register();

		MinecraftForge.EVENT_BUS
				.addListener((FMLServerStartingEvent event) -> phaseTracker.record(GamePhase.SERVER_STARTING));
		MinecraftForge.EVENT_BUS
				.addListener((FMLServerStartedEvent event) -> phaseTracker.record(GamePhase.SERVER_STARTED));
		MinecraftForge.EVENT_BUS.addListener(this::onServerStopping);
		MinecraftForge.EVENT_BUS.addListener((FMLServerStoppedEvent event) -> loadState.markServerStopped());
	}

	@SuppressWarnings("PMD.UnusedFormalParameter") // Forge event listeners must accept the event
	private void onServerStopping(FMLServerStoppingEvent event)
	{
		loadState.markServerStopping();
		// A dedicated server is the game, so it does not come back
		if (FMLEnvironment.dist == Dist.DEDICATED_SERVER)
		{
			loadState.markStopping();
			handler.onGameStopping();
		}
		handler.onServerStopping();
	}

	/** The client has no shutdown event, so the flag is looked at every tick. */
	private void afterClientTick()
	{
		if (loadState.isStopping())
		{
			handler.onGameStopping();
		}
	}

	private void startThriftServer()
	{
		final String portProperty = System.getProperty(THRIFT_PORT_PROPERTY);
		if (portProperty == null || portProperty.trim().isEmpty())
		{
			LOGGER.info("{} not set; harness Thrift server disabled", THRIFT_PORT_PROPERTY);
			return;
		}
		try
		{
			thriftServer = new HarnessThriftServer(Integer.parseInt(portProperty.trim()), handler,
					System.getenv(HarnessThriftServer.TOKEN_ENVIRONMENT_VARIABLE));
			thriftServer.start();
			Runtime.getRuntime().addShutdownHook(new Thread(() ->
			{
				handler.onGameStopping();
				thriftServer.stop();
			}, "testkit-harness-thrift-shutdown"));
			if (LOGGER.isInfoEnabled())
			{
				LOGGER.info("Harness Thrift server listening on port {}", thriftServer.getPort());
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
		phaseTracker.record(GamePhase.LOAD_COMPLETE);
		loadState.markLoaded();
	}
}
