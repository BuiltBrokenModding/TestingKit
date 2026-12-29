package com.builtbroken.mc.testing.harness;

/**
 * Lifecycle phases the harness mod can observe, in the order they normally
 * happen. The names are reported over Thrift (see {@code GameStatus.phase} in
 * {@code harness.thrift}), so do not rename them lightly.
 * <p>
 * The harness is itself a mod, so {@link #MOD_CONSTRUCT} is the first phase it
 * can see. Anything before that is only visible through Forge's startup
 * messages and the JVM uptime.
 */
public enum GamePhase
{
	/** The harness mod class was constructed; the earliest point mod code runs. */
	MOD_CONSTRUCT,
	/**
	 * Forge fired {@code RegistryEvent.NewRegistry} so mods can create registries.
	 */
	REGISTRIES_CREATED,
	/** Forge started filling registries (the first one is blocks). */
	REGISTRY_POPULATION,
	/** {@code FMLCommonSetupEvent}. */
	COMMON_SETUP,
	/** {@code FMLClientSetupEvent} or {@code FMLDedicatedServerSetupEvent}. */
	SIDED_SETUP,
	/** {@code InterModEnqueueEvent}. */
	ENQUEUE_IMC,
	/** {@code InterModProcessEvent}. */
	PROCESS_IMC,
	/** {@code FMLLoadCompleteEvent}; mod loading is finished. */
	LOAD_COMPLETE,
	/** Client only: the main menu screen was opened. */
	MAIN_MENU,
	/** A server (dedicated or integrated) is starting. */
	SERVER_STARTING,
	/** A server (dedicated or integrated) finished starting. */
	SERVER_STARTED
}
