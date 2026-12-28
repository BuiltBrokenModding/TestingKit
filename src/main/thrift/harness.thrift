/**
 * Apache Thrift API exposed by the live-game test harness mod.
 *
 * The Java and Python sources are generated, never hand-edited. They are checked in under src/generated/java and
 * src/generated/python/testkit_harness.
 *
 * The Gradle tasks `generateThrift` and `generateThriftPython` regenerate them whenever this file changes, provided the
 * Thrift 0.19.0 compiler is available (`thrift` on the PATH, the THRIFT_COMPILER environment variable, or
 * -PthriftCompiler=<path>). Commit the regenerated output together with the change to this file. Without a compiler the
 * tasks are skipped and the checked-in sources are used. The equivalent manual commands, from the repository root, are:
 *
 *   thrift --gen java:generated_annotations=suppress -out src/generated/java src/main/thrift/harness.thrift
 *   thrift --gen py -out src/generated/python src/main/thrift/harness.thrift
 */
namespace java com.builtbroken.mc.testing.harness.thrift
namespace py testkit_harness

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

/** Pixel bounds for a screen component, with end coordinates exclusive. */
struct ScreenBounds {
    /** Left edge in Minecraft GUI-scaled screen coordinates. */
    1: i32 startX,
    /** Top edge in Minecraft GUI-scaled screen coordinates. */
    2: i32 startY,
    /** Right edge in Minecraft GUI-scaled screen coordinates, exclusive. */
    3: i32 endX,
    /** Bottom edge in Minecraft GUI-scaled screen coordinates, exclusive. */
    4: i32 endY
}

/** Classification for a child element exposed by the active screen. */
enum ScreenElementType {
    COMPONENT = 1,
    WIDGET = 2
}

/** Inspectable details for one element on the active screen. */
struct ScreenElement {
    /** Fully qualified Java class name. */
    1: string className,
    /** WIDGET for Minecraft widgets, otherwise COMPONENT. */
    2: ScreenElementType type,
    /** Set for widgets; reflects the widget's active state. */
    3: optional bool enabled,
    /** Set for widgets; reflects the widget's visible state. */
    4: optional bool visible,
    /** Set for widgets; true only when the widget is active and visible. */
    5: optional bool clickable,
    /** Set for widgets; coordinates use GUI-scaled screen pixels. */
    6: optional ScreenBounds bounds,
    /** Additional string properties; empty until a component exposes useful extras. */
    7: map<string, string> properties
}

/** Snapshot of the client screen and its inspectable child elements. */
struct ScreenInfo {
    /** Simple class name of the screen currently shown; empty when there is none. */
    1: string screen,
    /** Active-screen child elements in screen order. */
    2: list<ScreenElement> elements
}

/** Current mouse cursor position in Minecraft GUI-scaled screen coordinates. */
struct MousePosition {
    1: double x,
    2: double y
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

/** Thrown when a requested screenshot rectangle is empty or outside the active framebuffer. */
exception InvalidScreenshotRegion {
    1: string reason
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
     * Reports the active client screen and its inspectable child UI items. Only works in a physical client.
     */
    ScreenInfo getScreen() throws (1: EndpointUnavailable unavailable)

    /** Reports the mouse cursor position in Minecraft GUI-scaled screen coordinates. Only works in a physical client. */
    MousePosition getMousePosition() throws (1: EndpointUnavailable unavailable)

    /**
     * Moves the game's mouse cursor to the given Minecraft GUI-scaled screen coordinates. The move is delivered to
     * the game's own mouse handler, so the operating system cursor does not move. Only works in a physical client.
     */
    void setMousePosition(1: double x, 2: double y) throws (1: EndpointUnavailable unavailable)

    /**
     * Presses or releases a mouse button at the game's current cursor position, using GLFW button numbers (0 left,
     * 1 right, 2 middle, up to 7). The event is delivered to the game's own mouse handler, so no operating system
     * input is sent. Only works in a physical client.
     */
    void setMouseButton(1: i32 button, 2: bool pressed) throws (1: EndpointUnavailable unavailable)

    /** Captures the current client window as PNG bytes. Only works in a physical client. */
    binary takeScreenshot() throws (1: EndpointUnavailable unavailable)

    /** Captures a framebuffer-pixel rectangle as PNG bytes; end coordinates are exclusive. Only works in a client. */
    binary takeScreenshotRegion(1: i32 startX, 2: i32 startY, 3: i32 endX, 4: i32 endY)
        throws (1: EndpointUnavailable unavailable, 2: InvalidScreenshotRegion invalidRegion)

    /**
     * Lists every endpoint with the environments it supports and whether it can be called right now, so a test
     * runner can skip calls that cannot work. Always available.
     */
    EndpointCatalog getEndpoints()
}
