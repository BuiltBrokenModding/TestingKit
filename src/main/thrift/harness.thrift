/**
 * Apache Thrift API exposed by the live-game test harness mod.
 *
 * The Java sources are generated, never hand-edited. They are checked in under
 * src/generated/java/com/builtbroken/mc/testing/harness/thrift.
 *
 * The Gradle task `generateThrift` (a dependency of compileJava) regenerates them whenever this file changes, provided
 * the Thrift 0.19.0 compiler is available (`thrift` on the PATH, the THRIFT_COMPILER environment variable, or
 * -PthriftCompiler=<path>). Commit the regenerated output together with the change to this file. Without a compiler the
 * task is skipped and the checked-in sources are used. The equivalent manual command, from the repository root, is:
 *
 *   thrift --gen java:generated_annotations=suppress -out src/generated/java src/main/thrift/harness.thrift
 */
namespace java com.builtbroken.mc.testing.harness.thrift

/**
 * One change of the game's lifecycle phase as seen by the harness mod.
 */
struct PhaseTransition {
    /** Phase name, see GameStatus.phase. */
    1: string phase,
    /** Wall-clock time of the change, in milliseconds since the Unix epoch. */
    2: i64 epochMillis,
    /** Milliseconds between JVM start and the change; shows how long the game took to boot up to this phase. */
    3: i64 millisSinceJvmStart
}

/**
 * A progress message recorded by Forge's own early-loading tracker (the text shown on the loading screen).
 * Forge records these before any mod code runs, so they cover phases the harness mod cannot observe itself.
 */
struct StartupMessage {
    1: string text,
    /** Milliseconds between the message being recorded and this status being taken. */
    2: i64 ageMillis
}

/**
 * Snapshot of how far the game has got in starting up.
 */
struct GameStatus {
    /** Same value as HarnessService.isReady(). */
    1: bool ready,
    /**
     * Latest lifecycle phase seen by the harness mod, one of: MOD_CONSTRUCT, REGISTRIES_CREATED, REGISTRY_POPULATION,
     * COMMON_SETUP, SIDED_SETUP, ENQUEUE_IMC, PROCESS_IMC, LOAD_COMPLETE, MAIN_MENU, SERVER_STARTING,
     * SERVER_STARTED, or UNKNOWN if none has been recorded yet. The harness is a mod, so MOD_CONSTRUCT is the first
     * phase it can report itself; everything earlier is only visible through startupMessages and jvmUptimeMillis.
     */
    2: string phase,
    /** CLIENT or DEDICATED_SERVER. */
    3: string side,
    /** Milliseconds since the JVM started. */
    4: i64 jvmUptimeMillis,
    /** Every phase change seen so far, oldest first. */
    5: list<PhaseTransition> phases,
    /** Forge's startup progress messages, oldest first. */
    6: list<StartupMessage> startupMessages,
    /** Client only: simple class name of the screen currently shown (for example MainMenuScreen); empty if none. */
    7: string screen,
    /** True when Forge reported that mod loading failed. */
    8: bool loadingFailed,
    /** Number of mod loading warnings Forge has recorded. */
    9: i32 loadingWarnings
}

/**
 * Thrown when an endpoint is called in a game environment it cannot work in, for example a client-only call made
 * against a dedicated server. HarnessService.getEndpoints() lists which calls are usable before calling them.
 */
exception EndpointUnavailable {
    /** Name of the endpoint that was called. */
    1: string endpoint,
    /** Why the endpoint cannot be used right now. */
    2: string reason
}

/**
 * One harness endpoint and where it works.
 */
struct EndpointInfo {
    /** Method name as declared in HarnessService, for example isReady. */
    1: string name,
    /** One-line description of what the endpoint does. */
    2: string description,
    /** Environments the endpoint supports: any of CLIENT, LAN_SERVER, DEDICATED_SERVER. */
    3: list<string> supportedEnvironments,
    /** True when the endpoint can be called right now, that is, a supported environment is currently active. */
    4: bool available,
    /** Why the endpoint is not available; empty when available is true. */
    5: string unavailableReason
}

/**
 * Every harness endpoint together with the environments the game is running in right now.
 */
struct EndpointCatalog {
    /**
     * Environments active right now. A physical client is always CLIENT, and also LAN_SERVER while it is hosting an
     * integrated server (a single-player world or a world opened to LAN). A dedicated server is DEDICATED_SERVER.
     */
    1: list<string> activeEnvironments,
    2: list<EndpointInfo> endpoints
}

service HarnessService {

    /**
     * Reports whether the game is fully loaded.
     *
     * Returns false while Forge is still loading mods (and, on the client, while the loading
     * overlay is still shown) and true once loading has completed.
     */
    bool isReady() throws (1: EndpointUnavailable unavailable)

    /**
     * Reports how far the game has got in starting up: the current lifecycle phase, a timeline of phase
     * changes, and Forge's own startup messages. Can be called as soon as the harness mod has been constructed.
     */
    GameStatus getStatus() throws (1: EndpointUnavailable unavailable)

    /**
     * Lists every endpoint with the environments it supports and whether it can be called right now, so a test
     * runner can skip calls that cannot work. Always available.
     */
    EndpointCatalog getEndpoints()
}
