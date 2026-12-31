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

/** Snapshot of every slot in the active container screen's menu. */
struct ContainerSlots {
    /** Simple class name of the screen whose container is being reported. */
    1: string screen,
    /** Slots in the menu's global order, including slots backed by player inventory. */
    2: list<ContainerSlot> slots
}

/** One indexed slot in the active screen's menu. */
struct ContainerSlot {
    /** Zero-based index in the menu's ordered slot list. */
    1: i32 index,
    /** Unset when the slot is empty. */
    2: optional ItemStack stack,
    /** GUI-scaled bounds of the 16-by-16 slot area; present for empty and occupied slots. */
    3: optional ScreenBounds bounds
}

/** Item data currently held by a container slot. */
struct ItemStack {
    1: Item item,
    2: i32 count,
    /** Set together for damageable items. */
    3: optional i32 damage,
    /** Set together for damageable items. */
    4: optional i32 maxDamage
}

/** Registry and localized display information for an item type. */
struct Item {
    /** Registry name, for example minecraft:iron_ingot. */
    1: string key,
    /** Localized name of the item type, excluding stack-specific custom names. */
    2: string name
}

/** Current mouse cursor position in Minecraft GUI-scaled screen coordinates. */
struct MousePosition {
    1: double x,
    2: double y
}

/** A mouse button transition. */
enum MouseButtonAction {
    PRESS = 1,
    RELEASE = 2
}

/** A keyboard key transition. */
enum KeyAction {
    PRESS = 1,
    RELEASE = 2
}

/** What a mouse button action was observed to be aimed at. */
enum MouseTargetType {
    /** An element of the active screen. */
    SCREEN_ELEMENT = 1,
    /** The block the player was looking at. */
    BLOCK = 2,
    /** The entity the player was looking at. */
    ENTITY = 3
}

/**
 * Best-effort description of what was under a mouse button action when it was dispatched. It is an observation made
 * at dispatch time; it does not mean the game accepted or completed the interaction.
 */
struct MouseButtonTarget {
    1: MouseTargetType type,
    /** Screen element class name, block registry name, or entity type name. */
    2: string identifier,
    /** Block position; only set for BLOCK targets. */
    3: optional i32 blockX,
    4: optional i32 blockY,
    5: optional i32 blockZ
}

/** Feedback for a mouse button call. */
struct MouseButtonResult {
    /**
     * Cursor position in GUI-scaled screen coordinates, sampled immediately before the transition. For a click this
     * is the press position.
     */
    1: MousePosition position,
    /** Target observed for a press or click; unset when it cannot be identified or for a release. */
    2: optional MouseButtonTarget target,
    /** True when the cursor is captured by gameplay (no screen open), so the position is informational only. */
    3: bool cursorGrabbed
}

/** Whether the game believes its window has focus, and whether that belief is faked. */
struct WindowFocusState {
    /** What the game currently believes: true when it treats its window as focused. */
    1: bool focused,
    /** True while the focus state is faked by setWindowFocus, so operating system focus events are ignored. */
    2: bool overridden,
    /**
     * Whether GLFW reports the game window as the active window right now. This is what clearWindowFocus gives the
     * game back. On Windows a window with its input disabled (see OS input blocking) can still be reported as
     * active, so this can be true while the game's own focused flag was false.
     */
    3: bool osFocused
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

/** A registered world dimension and whether it is currently loaded on the server. */
struct WorldReference {
    1: string dimensionId,
    2: bool loaded
}

/** World settings and gamerule values. */
struct WorldSnapshot {
    /** False when the requested world is unknown, unloaded, or no client player world is available. */
    1: bool loaded,
    2: optional string worldName,
    /** Default game mode saved for the world; per-player game mode overrides are not included. */
    3: optional string gameMode,
    4: optional string difficulty,
    5: optional bool hardcore,
    6: optional bool commandsAllowed,
    7: optional bool generateStructures,
    8: optional bool difficultyLocked,
    9: optional string worldType,
    /** Generator-specific options as their Minecraft NBT string representation. */
    10: optional string generatorOptions,
    11: optional i64 seed,
    /** Every registered game rule and its current value as a string; empty if no world is loaded. */
    12: map<string, string> gameRules,
    /** Registry name identifying this world dimension, for example minecraft:the_nether. */
    13: optional string dimensionId
}

/** A position or vector in world coordinates, in blocks. */
struct Vec3d {
    1: double x,
    2: double y,
    3: double z
}

/** State every entity has, plus a map for values that depend on the kind of entity. */
struct EntityInfo {
    1: string uuid,
    /** Network id of the entity; only stable while the entity is loaded. */
    2: i32 entityId,
    /** Registry name of the entity type, for example minecraft:player. */
    3: string key,
    /** Name shown in game; the custom name when the entity has one. */
    4: string name,
    /** Position of the entity's feet. */
    5: Vec3d position,
    /** Horizontal look angle in Minecraft degrees, not normalised. */
    6: double yaw,
    /** Vertical look angle in Minecraft degrees; negative looks up. */
    7: double pitch,
    /** Registry name of the dimension the entity is in. */
    8: string dimensionId,
    9: bool isAlive,
    10: bool isGrounded,
    /**
     * Values that only some entities have, as strings. Always present; a value that does not apply has no key.
     * Keys are lowercase snake case. Living entities have health and max_health.
     */
    11: map<string, string> properties,
    /** True in creative flight, while gliding with an elytra, and for flying mobs that are off the ground. */
    12: bool isFlying
}

/** A player: the basic entity state plus what only players have. */
struct PlayerInfo {
    1: EntityInfo entity,
    /** Account name of the player. */
    2: string name,
    /** survival, creative, adventure or spectator. */
    3: string gameMode,
    4: i32 foodLevel,
    5: double saturation,
    6: i32 experienceLevel,
    /** Selected hotbar slot, 0 to 8. */
    7: i32 selectedSlot,
    /** Same value as entity.isFlying. */
    8: bool isFlying,
    9: double health,
    10: double maxHealth
}

/** Where a player is looking, and what is needed to work out what they can reach. */
struct PlayerAim {
    /** Horizontal look angle in Minecraft degrees, not normalised. */
    1: double yaw,
    /** Vertical look angle in Minecraft degrees, -90 (up) to 90 (down). */
    2: double pitch,
    3: Vec3d eyePosition,
    /** Block reach distance for the player's current game mode. */
    4: double reach
}

/** A change of a player's view. */
struct AimRequest {
    /** Horizontal look angle in Minecraft degrees; any finite value. */
    1: double yaw,
    /** Vertical look angle in Minecraft degrees, -90 (up) to 90 (down). */
    2: double pitch,
    /** Player name or UUID; unset or empty for the local client player. */
    3: optional string player,
    /** Game ticks to turn over, 0 to 200; unset or 0 snaps to the new view. */
    4: optional i32 durationTicks
}

/** A turn of a player's view towards a point in the player's dimension. */
struct AimAtRequest {
    /** Point to look at, in world coordinates. */
    1: Vec3d target,
    /** Player name or UUID; unset or empty for the local client player. */
    2: optional string player,
    /** Game ticks to turn over, 0 to 200; unset or 0 snaps to the new view. */
    3: optional i32 durationTicks
}

/** Position of a block in the block grid. */
struct BlockPosition {
    1: i32 x,
    2: i32 y,
    3: i32 z
}

/** One block in a world. Only position, loaded, properties and tags are set for a position that is not loaded. */
struct BlockInfo {
    1: BlockPosition position,
    /** False when the chunk is not loaded; nothing is loaded to answer the call. */
    2: bool loaded,
    /** Registry name of the block, for example minecraft:stone. */
    3: optional string key,
    /** Translated block name; a dedicated server only has English. */
    4: optional string name,
    /** Block state properties as strings, for example facing=north; empty for blocks without any. */
    5: map<string, string> properties,
    /** Block tags, sorted. */
    6: list<string> tags,
    7: optional bool isAir,
    /** Whether placing a block here would replace this one, as with air, water or tall grass. */
    8: optional bool isReplaceable,
    9: optional bool hasTileEntity,
    10: optional double hardness,
    /** A point inside the block's outline shape to aim at; unset for blocks without a shape, such as air. */
    11: optional Vec3d aimPoint
}

/** Which block to read. At most one of player and dimensionId may be set; neither reads the local client's world. */
struct BlockQuery {
    1: BlockPosition position,
    /** Player name or UUID; reads the server world the player is in. */
    2: optional string player,
    /** Registry name of a loaded server dimension. */
    3: optional string dimensionId
}

/**
 * An area to search. The two corners are inclusive, in any order, and may hold at most 32768 positions. At most one
 * of player and dimensionId may be set; neither reads the local client's world.
 */
struct BlockScanRequest {
    1: BlockPosition start,
    2: BlockPosition end,
    /** Only these registry names; the minecraft: namespace may be left out. Unset or empty matches every block. */
    3: optional list<string> keys,
    /** Only blocks whose state has all of these property values. */
    4: optional map<string, string> properties,
    /** Air is skipped unless this is true or keys asks for it. */
    5: optional bool includeAir,
    /** Most blocks to return, 1 to 32768; unset means 1024. */
    6: optional i32 maxResults,
    7: optional string player,
    8: optional string dimensionId
}

/** Result of an area search. */
struct BlockScanResult {
    /** Matching blocks, ordered by y, then z, then x. */
    1: list<BlockInfo> blocks,
    /** Loaded positions that were looked at. */
    2: i32 scanned,
    /** Positions skipped because their chunk is not loaded. */
    3: i32 unloaded,
    /** True when more blocks matched than maxResults allows. */
    4: bool truncated
}

enum HitType {
    MISS = 1,
    BLOCK = 2,
    ENTITY = 3
}

enum BlockFace {
    DOWN = 1,
    UP = 2,
    NORTH = 3,
    SOUTH = 4,
    WEST = 5,
    EAST = 6
}

/** A line of sight to follow from a player's eyes. Every field is optional. */
struct RaytraceRequest {
    /** Defaults to the player's current yaw. */
    1: optional double yaw,
    /** -90 (up) to 90 (down); defaults to the player's current pitch. */
    2: optional double pitch,
    /** Blocks to look, above 0 and at most 128; defaults to the player's reach. */
    3: optional double distance,
    /** Player name or UUID; unset or empty for the local client player. */
    4: optional string player,
    /** Whether water and lava are hit; false when unset. */
    5: optional bool includeFluids,
    /** Whether entities are hit; true when unset. */
    6: optional bool includeEntities
}

/** The first thing a line of sight meets. */
struct RaytraceResult {
    1: HitType type,
    /** Point that was hit, or where a miss ended. */
    2: Vec3d hit,
    /** From the eyes to hit, in blocks. */
    3: double distance,
    /** Set for BLOCK. */
    4: optional BlockInfo block,
    /** Side of the block that was hit; set for BLOCK. */
    5: optional BlockFace face,
    /** Set for ENTITY. */
    6: optional EntityInfo entity
}

/**
 * Thrown when an entity, player or world request cannot be carried out, for example when the player is not online,
 * the entity is not loaded, or coordinates are not valid. Nothing was changed.
 */
exception InvalidWorldRequest {
    1: string reason
}

/** Thrown when no active container screen is available to inspect. */
exception InvalidContainerRequest {
    1: string reason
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
 * Thrown when a guarded press or click was not sent because the cursor was not at the expected position. Nothing
 * was pressed. Not thrown for releases.
 */
exception MousePositionMismatch {
    1: MousePosition expected,
    /** Cursor position that was sampled instead. */
    2: MousePosition actual,
    /** True when the cursor is captured by gameplay, so no expected position can be honoured. */
    3: bool cursorGrabbed
}

/** Thrown when a mouse button number is not a supported GLFW button. */
exception InvalidMouseButton {
    1: i32 button,
    2: string reason
}

/** Thrown when mouse wheel offsets are non-finite. No scroll event was sent. */
exception InvalidMouseScroll {
    1: double horizontal,
    2: double vertical,
    3: string reason
}

/**
 * Thrown when a keyboard call was not sent because its input is not valid: a key outside the supported GLFW key range,
 * modifier bits outside the GLFW modifier mask, a missing action, or empty text. Nothing was sent.
 */
exception InvalidKeyboardInput {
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

    /** Reports the local player's world and its current settings and game rules. Only works in a physical client. */
    WorldSnapshot getCurrentPlayerWorld() throws (1: EndpointUnavailable unavailable)

    /**
     * Reports the specified server dimension's settings and current game rules. The dimensionId is its registry name.
     * Works on an integrated or dedicated server; returns loaded=false when that dimension is not loaded.
     */
    WorldSnapshot getWorldInfo(1: string dimensionId) throws (1: EndpointUnavailable unavailable)

    /** Lists all registered server dimensions, including those that are not currently loaded. */
    list<WorldReference> getWorlds() throws (1: EndpointUnavailable unavailable)

    /**
     * Sets one registered game rule on a loaded server dimension. The value is supplied as its game-rule string;
     * returns false when the dimension is not loaded, the rule is unknown, or the value is invalid. Only works on an
     * integrated or dedicated server.
     */
    bool setGameRule(1: string dimensionId, 2: string ruleName, 3: string value)
        throws (1: EndpointUnavailable unavailable)

    /**
     * Reports the basic state of one entity. The entity is a UUID, with or without dashes, or the name of an online
     * player. A given entity is read from the server, so it needs an integrated or dedicated server. Leave it empty
     * to read the local player as the client sees it, which only works in a physical client.
     */
    EntityInfo getEntity(1: string entity)
        throws (1: EndpointUnavailable unavailable, 2: InvalidWorldRequest invalidRequest)

    /**
     * Reports the state of one player: the same as getEntity plus player-only details. The player is a name or UUID,
     * and is resolved as in getEntity.
     */
    PlayerInfo getPlayer(1: string player)
        throws (1: EndpointUnavailable unavailable, 2: InvalidWorldRequest invalidRequest)

    /**
     * Moves a player to the position of their feet within their current dimension, keeping their look angles. The
     * player is a name or UUID; leave it empty for the local player of a client hosting an integrated server. Works
     * on an integrated or dedicated server, not on a client connected to another server without a player name.
     * Returns the player as the server sees them after the move. For the local player it also waits, for up to 5
     * seconds, until the client has moved.
     */
    PlayerInfo teleportPlayer(1: Vec3d position, 2: string player)
        throws (1: EndpointUnavailable unavailable, 2: InvalidWorldRequest invalidRequest)

    /**
     * Where a player is looking. An empty player reads the local client player (CLIENT only); a player name or UUID
     * is read from the server.
     */
    PlayerAim getPlayerAim(1: string player)
        throws (1: EndpointUnavailable unavailable, 2: InvalidWorldRequest invalidRequest)

    /**
     * Turns a player's view, taking the shortest way round, and returns once the game has applied it. A newer
     * request for the same player cancels an unfinished one, which gets InvalidWorldRequest.
     */
    PlayerAim setPlayerAim(1: AimRequest request)
        throws (1: EndpointUnavailable unavailable, 2: InvalidWorldRequest invalidRequest)

    /**
     * Turns a player to look from their eyes at a point; otherwise behaves like setPlayerAim.
     */
    PlayerAim aimAt(1: AimAtRequest request)
        throws (1: EndpointUnavailable unavailable, 2: InvalidWorldRequest invalidRequest)

    /** Reads one block from the local client's world or from a server world. */
    BlockInfo getBlock(1: BlockQuery query)
        throws (1: EndpointUnavailable unavailable, 2: InvalidWorldRequest invalidRequest)

    /** Finds blocks in an area of the local client's world or of a server world. */
    BlockScanResult scanBlocks(1: BlockScanRequest request)
        throws (1: EndpointUnavailable unavailable, 2: InvalidWorldRequest invalidRequest)

    /**
     * What a player's line of sight meets, without moving their view. The line stops at chunks that are not loaded.
     */
    RaytraceResult raytrace(1: RaytraceRequest request)
        throws (1: EndpointUnavailable unavailable, 2: InvalidWorldRequest invalidRequest)

    /**
     * Reports the active client screen and its inspectable child UI items. Only works in a physical client.
     */
    ScreenInfo getScreen() throws (1: EndpointUnavailable unavailable)

    /** Reports every slot in the active container screen's menu. Only works in a physical client. */
    ContainerSlots getContainerSlots() throws (1: EndpointUnavailable unavailable,
                                               2: InvalidContainerRequest invalidRequest)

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
     * input is sent. Returns the cursor position sampled immediately before the transition and, for a press, the
     * target observed at that moment. When expectedPosition is set on a PRESS, the cursor must be within one
     * GUI-scaled pixel of it, or nothing is pressed and MousePositionMismatch is thrown; a RELEASE is never blocked.
     * expectedPosition may be left unset to skip the check. Only works in a physical client.
     */
    MouseButtonResult sendMouseButtonEvent(1: i32 button, 2: MouseButtonAction action,
            3: MousePosition expectedPosition)
        throws (1: EndpointUnavailable unavailable, 2: MousePositionMismatch positionMismatch,
                3: InvalidMouseButton invalidButton)

    /**
     * Presses and then releases a mouse button at the game's current cursor position. The release is attempted even
     * if the press fails. Returns the press position and target. expectedPosition is checked like a PRESS in
     * sendMouseButtonEvent. Only works in a physical client.
     */
    MouseButtonResult clickMouseButton(1: i32 button, 2: MousePosition expectedPosition)
        throws (1: EndpointUnavailable unavailable, 2: MousePositionMismatch positionMismatch,
                3: InvalidMouseButton invalidButton)

    /**
     * Scrolls the mouse wheel by the given GLFW horizontal and vertical offsets. The event is delivered to the game's
     * own mouse handler, so no operating system input is sent. Only works in a physical client.
     */
    void scrollMouseWheel(1: double horizontal, 2: double vertical)
        throws (1: EndpointUnavailable unavailable, 2: InvalidMouseScroll invalidScroll)

    /**
     * Presses or releases a keyboard key, using GLFW key codes (for example 69 for E, 256 for Escape, 340 for left
     * Shift) and a GLFW modifier bit mask (1 Shift, 2 Control, 4 Alt, 8 Super, 16 Caps Lock, 32 Num Lock; 0 for none).
     * The event is delivered to the game's own keyboard handler, so no operating system input is sent and the key
     * binding or screen reacts as it would to a real key. The modifiers are passed to the handler as given; they are
     * not tracked or held for later calls. Minecraft 1.14.4 reads Control, Shift and similar keys for shortcuts such as
     * Ctrl+A by polling the real keyboard, so a modifier here does not make those shortcuts work. Only works in a
     * physical client.
     */
    void sendKeyEvent(1: i32 key, 2: KeyAction action, 3: i32 modifiers)
        throws (1: EndpointUnavailable unavailable, 2: InvalidKeyboardInput invalidInput)

    /**
     * Presses and then releases a keyboard key in one call. The release is attempted even if the press fails.
     * key and modifiers are as in sendKeyEvent. Only works in a physical client.
     */
    void clickKey(1: i32 key, 2: i32 modifiers)
        throws (1: EndpointUnavailable unavailable, 2: InvalidKeyboardInput invalidInput)

    /**
     * Types text into whatever the game currently accepts typed characters in, such as the chat box or a text field
     * on the open screen, one Unicode code point at a time through the game's own character handler. This is separate
     * from key presses: it does not press any key. Text the game is not accepting characters for is dropped by the
     * game. Only works in a physical client.
     */
    void typeText(1: string text)
        throws (1: EndpointUnavailable unavailable, 2: InvalidKeyboardInput invalidInput)

    /** Reports whether the game treats its window as focused, whether that is faked, and the real operating system focus. Only works in a physical client. */
    WindowFocusState getWindowFocus() throws (1: EndpointUnavailable unavailable)

    /**
     * Makes the game treat its window as focused (true) or unfocused (false) regardless of the operating system, so a
     * window that is in the background or has its operating system input blocked keeps behaving as focused: it does
     * not pause on lost focus and can capture the cursor. The game's own window focus events are ignored until
     * clearWindowFocus is called. Calling it again only changes the faked value. Returns the resulting state. Only
     * works in a physical client.
     */
    WindowFocusState setWindowFocus(1: bool focused) throws (1: EndpointUnavailable unavailable)

    /**
     * Stops faking the window focus: the game's own focus events are restored and the game takes the real operating
     * system focus again. Does nothing when focus is not faked. Returns the resulting state. Only works in a physical
     * client.
     */
    WindowFocusState clearWindowFocus() throws (1: EndpointUnavailable unavailable)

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
