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

/*
 * Error keys carried by HarnessError.key. Scripts match on these; a published key is never renamed or reused.
 */
const string ERROR_GAME_NOT_READY = "error.game.not_ready"
const string ERROR_GAME_LOADING_FAILED = "error.game.loading_failed"
const string ERROR_GAME_STOPPING = "error.game.stopping"
const string ERROR_SERVER_NOT_RUNNING = "error.server.not_running"
const string ERROR_SERVER_STOPPING = "error.server.stopping"
const string ERROR_WORLD_NOT_LOADED = "error.world.not_loaded"
const string ERROR_DIMENSION_UNKNOWN = "error.dimension.unknown"
const string ERROR_DIMENSION_NOT_LOADED = "error.dimension.not_loaded"
const string ERROR_PLAYER_NOT_FOUND = "error.player.not_found"
const string ERROR_ENTITY_NOT_FOUND = "error.entity.not_found"
const string ERROR_TILE_ENTITY_SAVE_FAILED = "error.tile_entity.save_failed"
const string ERROR_TILE_ENTITY_NOT_FOUND = "error.tile_entity.not_found"
const string ERROR_CHUNK_NOT_LOADED = "error.chunk.not_loaded"
const string ERROR_ITEM_NOT_FOUND = "error.item.not_found"
const string ERROR_ITEM_UNKNOWN = "error.item.unknown"
const string ERROR_ITEM_SAVE_FAILED = "error.item.save_failed"
const string ERROR_BLOCK_UNKNOWN = "error.block.unknown"
const string ERROR_ENTITY_TYPE_UNKNOWN = "error.entity_type.unknown"
const string ERROR_SCREEN_NO_CONTAINER = "error.screen.no_container"
const string ERROR_SCREEN_NOT_CREATIVE = "error.screen.not_creative"
const string ERROR_SCREEN_CREATIVE_TABS_UNAVAILABLE = "error.screen.creative_tabs_unavailable"
const string ERROR_GAMERULE_UNKNOWN = "error.gamerule.unknown"
const string ERROR_GAMERULE_INVALID_VALUE = "error.gamerule.invalid_value"
const string ERROR_INPUT_NO_TARGET = "error.input.no_target"
const string ERROR_INPUT_POSITION_MISMATCH = "error.input.position_mismatch"
const string ERROR_INPUT_INVALID_KEY = "error.input.invalid_key"
const string ERROR_INPUT_INVALID_BUTTON = "error.input.invalid_button"
const string ERROR_INPUT_INVALID_SCROLL = "error.input.invalid_scroll"
const string ERROR_WINDOW_UNAVAILABLE = "error.window.unavailable"
const string ERROR_REQUEST_INVALID = "error.request.invalid"
const string ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT = "error.endpoint.unsupported_environment"
const string ERROR_OPERATION_TIMEOUT = "error.operation.timeout"
const string ERROR_OPERATION_CANCELLED = "error.operation.cancelled"
const string ERROR_OPERATION_UNKNOWN = "error.operation.unknown"
const string ERROR_OPERATION_CAPACITY = "error.operation.capacity"
const string ERROR_INTERNAL = "error.internal"

/** Why something could not be done. */
struct HarnessError {
    /** Stable identifier for scripts, one of the ERROR_ constants, for example error.game.stopping. */
    1: string key,
    /** English sentence for people; its wording may change. */
    2: string message,
    /** Values a script may need, for example ruleName or dimensionId; empty when there are none. */
    3: map<string, string> details
}

/**
 * Thrown when a call is refused or a read fails. Nothing was changed unless the error says otherwise. An accepted
 * action that fails does not throw: it returns an OperationResult with state FAILED and the error.
 */
exception HarnessFailure {
    /** Name of the endpoint that was called. */
    1: string endpoint,
    2: HarnessError error
}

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

/** One entry of a list shown by a screen element, such as a world save. */
struct ScreenElementEntry {
    /** Stable identifier of the entry, never a filesystem path; the save folder name for a world. */
    1: string id,
    /** Name shown to the player. */
    2: string label,
    /** True for the highlighted entry. */
    3: optional bool selected
}

/** Current content of a supported screen element. */
struct ScreenElementContent {
    /** Text field input, button label or slider message; may be empty. */
    1: optional string text,
    /** List entries in list order; may be empty. */
    2: optional list<ScreenElementEntry> entries,
    /** Normalized slider position in the range [0, 1]. */
    3: optional double sliderValue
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
    7: map<string, string> properties,
    /** Set for supported elements; unset when the content is unsupported, withheld or unreadable. */
    8: optional ScreenElementContent content
}

/** Snapshot of the client screen and its inspectable child elements. */
struct ScreenInfo {
    /** Simple class name of the screen currently shown; empty when there is none. */
    1: string screen,
    /** Active-screen child elements in screen order. */
    2: list<ScreenElement> elements
}

/** One creative tab, identified by its stable translation key. */
struct CreativeTabInfo {
    1: string id,
    /** Localized label shown for the tab. */
    2: string name,
    /** Zero-based tab page assigned by Forge. */
    3: i32 page,
    /** Clickable GUI-scaled bounds when this tab is visible on the current page; unset otherwise. */
    4: optional ScreenBounds bounds
}

/** Snapshot of the live creative tab groups and the selected tab. */
struct CreativeTabsInfo {
    /** Simple class name of the screen; always CreativeScreen on success. */
    1: string screen,
    /** Registered tabs in Forge's live group collection; null holes are omitted. */
    2: list<CreativeTabInfo> tabs,
    /** Stable translation key of the selected tab. */
    3: string selectedTabId,
    /** Zero-based page currently shown. */
    4: i32 currentPage,
    /** Total page count, including page zero. */
    5: i32 pageCount
}

/** One NBT tag. The field that is set is the type of the tag in the game. */
union NbtTag {
    1: i8 byteValue,
    2: i16 shortValue,
    3: i32 intValue,
    4: i64 longValue,
    5: double floatValue,
    6: double doubleValue,
    7: binary byteArrayValue,
    8: string stringValue,
    9: list<NbtTag> listValue,
    /** A compound tag: its child tags by name. */
    10: map<string, NbtTag> compoundValue,
    11: list<i32> intArrayValue,
    12: list<i64> longArrayValue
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
    4: optional i32 maxDamage,
    /** The compound tag the stack saves (id, Count, tag, ForgeCaps), by tag name; set only by getItemStack. */
    5: optional map<string, NbtTag> nbt
}

/** Which item stack to read. */
struct ItemQuery {
    /** Zero-based slot index in the menu the player has open, see ContainerSlot.index. */
    1: i32 slot,
    /** Player name or UUID; reads the server's copy. Unset or empty reads the local client player's copy. */
    2: optional string player
}

/** Registry, localization and stack properties of an item type. */
struct Item {
    /** Registry name, for example minecraft:iron_ingot. */
    1: string key,
    /** Localized name of the item type, excluding stack-specific custom names. */
    2: string name,
    /** Translation key used to localize the item type. */
    3: optional string translationKey,
    /** Largest stack the item type permits. */
    4: optional i32 maxStackSize,
    /** Maximum durability; unset when the item is not damageable. */
    5: optional i32 maxDamage
}

/** Registry and localized properties of a block type. */
struct BlockTypeInfo {
    /** Registry name, for example minecraft:stone. */
    1: string key,
    /** Localized name of the block type. */
    2: string name,
    /** Translation key used to localize the block type. */
    3: optional string translationKey
}

/** Registry and localized properties of an entity type. */
struct EntityTypeInfo {
    /** Registry name, for example minecraft:zombie. */
    1: string key,
    /** Localized name of the entity type. */
    2: string name,
    /** Translation key used to localize the entity type. */
    3: optional string translationKey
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

/** An axis aligned box in world coordinates, in blocks. */
struct BoundingBox {
    /** Corner with the lowest x, y and z. */
    1: Vec3d min,
    /** Corner with the highest x, y and z. */
    2: Vec3d max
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
    12: bool isFlying,
    /** Physical box of the entity, which collides with blocks. */
    13: BoundingBox boundingBox,
    /**
     * Box the crosshair can hit, used to attack or use the entity: boundingBox grown by the entity's collision
     * border. Unset when the entity cannot be targeted, such as a dropped item or a spectator.
     */
    14: optional BoundingBox clickBox,
    /** Middle of clickBox, a point to aim at; set with clickBox. Something in front can still block it. */
    15: optional Vec3d aimPoint,
    /** Box other entities cannot move into, as with a boat; unset for entities they can overlap, such as mobs. */
    16: optional BoundingBox collisionBox,
    /** Whether other entities can push this one. */
    17: bool isPushable,
    /** Motion in blocks per tick. A client does not keep this accurate for entities the server moves. */
    18: Vec3d velocity,
    /** Position the entity looks from. */
    19: Vec3d eyePosition,
    /** Whether the last movement was stopped horizontally by something solid. */
    20: bool isCollidingHorizontally,
    /** Whether the last movement was stopped vertically, including by the ground. */
    21: bool isCollidingVertically,
    /** True when the entity moves through blocks. */
    22: bool isNoClip,
    23: bool hasGravity,
    24: bool isInvisible,
    /** Game ticks the entity has existed on the side that was read. */
    25: i32 ticksExisted,
    /** UUID of the entity being ridden; unset when not riding. */
    26: optional string vehicleUuid,
    /** UUIDs of the entities riding this one. */
    27: list<string> passengerUuids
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

/** The tile entity (BlockEntity) of a block. */
struct TileEntityInfo {
    /** Registry name of the tile entity type, for example minecraft:chest; unset for an unregistered type. */
    1: optional string key,
    /** Java class of the tile entity. */
    2: string className,
    /** Whether the class is updated every tick. */
    3: bool isTicking,
    /** The compound tag the tile entity saves, by tag name; set only by getTileEntity. */
    4: optional map<string, NbtTag> nbt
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
    11: optional Vec3d aimPoint,
    /** Set only by getBlock, when a tile entity exists at the position. */
    12: optional TileEntityInfo tileEntity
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

/**
 * A box to search for entities. The two corners are inclusive and in any order; each horizontal side may be at most
 * 512 blocks long. An entity is inside when the position of its feet is. At most one of player and dimensionId may
 * be set; neither reads the local client's world.
 */
struct EntityScanRequest {
    1: Vec3d start,
    2: Vec3d end,
    /** Only these entity types; the minecraft: namespace may be left out. Unset or empty matches every type. */
    3: optional list<string> keys,
    /** Only entities shown in game under one of these names, matched exactly. Unset or empty matches every name. */
    4: optional list<string> names,
    /** Only entities whose EntityInfo.properties has all of these values. */
    5: optional map<string, string> properties,
    /** Most entities to return, 1 to 32768; unset means 1024. */
    6: optional i32 maxResults,
    7: optional string player,
    8: optional string dimensionId
}

/** Result of an entity search. */
struct EntityScanResult {
    /** Matching entities, nearest to the center of the box first. */
    1: list<EntityInfo> entities,
    /** Entities inside the box that were looked at. */
    2: i32 scanned,
    /** Chunks the box covers that are not loaded, so their entities are missing. */
    3: i32 unloadedChunks,
    /** True when more entities matched than maxResults allows. */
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

/** How far an operation has got. */
enum OperationState {
    /** Accepted, but its game thread has not started it. */
    QUEUED = 1,
    /** Started and not finished. */
    RUNNING = 2,
    SUCCEEDED = 3,
    FAILED = 4
}

/** A game rule after setGameRule. */
struct GameRuleResult {
    1: string ruleName,
    2: string previousValue,
    3: string currentValue,
    /** False when the rule already had the value. */
    4: bool changed
}

/** What the client screen was around an input event; empty names mean no screen. */
struct InputResult {
    1: string screenBefore,
    2: string screenAfter
}

/** The payload of one sequence step; the same as OperationPayload, without sequence. */
union StepPayload {
    1: GameRuleResult gameRule,
    2: PlayerInfo player,
    3: PlayerAim aim,
    4: MouseButtonResult mouseButton,
    5: WindowFocusState windowFocus,
    6: InputResult input,
    7: MousePosition mousePosition
}

enum StepOutcome {
    SUCCEEDED = 1,
    FAILED = 2,
    /** Not run, because an earlier step failed. */
    SKIPPED = 3
}

struct SequenceStepResult {
    /** Position of the step in the request, from 0. */
    1: i32 index,
    2: StepOutcome outcome,
    /** Set for SUCCEEDED. A wait step has input, the screen when it began and when it was satisfied. */
    3: optional StepPayload payload,
    /** Set for FAILED. */
    4: optional HarnessError error
}

/** One result for every step of a sequence, in order. */
struct SequenceResult {
    1: list<SequenceStepResult> steps
}

/** The result of a successful operation; which field is set depends on the endpoint. */
union OperationPayload {
    1: GameRuleResult gameRule,
    2: PlayerInfo player,
    3: PlayerAim aim,
    4: MouseButtonResult mouseButton,
    5: WindowFocusState windowFocus,
    6: InputResult input,
    7: MousePosition mousePosition,
    8: SequenceResult sequence
}

/** An accepted change of the game and what became of it. */
struct OperationResult {
    /** Pass to waitForOperation. */
    1: string operationId,
    2: OperationState state,
    /** Set for SUCCEEDED, and for a sequence that FAILED because of one of its steps. */
    3: optional OperationPayload payload,
    /** Set for FAILED; for a sequence, the error of the step that failed. */
    4: optional HarnessError error
}

/* Sequence steps. Each action step takes the arguments of the endpoint of the same name. */

struct SetGameRuleStep {
    1: string dimensionId,
    2: string ruleName,
    3: string value
}

struct TeleportPlayerStep {
    1: Vec3d position,
    2: optional string player
}

struct SetMousePositionStep {
    1: double x,
    2: double y
}

struct SendMouseButtonEventStep {
    1: i32 button,
    2: MouseButtonAction action,
    3: optional MousePosition expectedPosition
}

struct ClickMouseButtonStep {
    1: i32 button,
    2: optional MousePosition expectedPosition
}

struct ScrollMouseWheelStep {
    1: double horizontal,
    2: double vertical
}

struct SendKeyEventStep {
    1: i32 key,
    2: KeyAction action,
    3: i32 modifiers
}

struct ClickKeyStep {
    1: i32 key,
    2: i32 modifiers
}

struct TypeTextStep {
    1: string text
}

struct SetWindowFocusStep {
    1: bool focused
}

struct ClearWindowFocusStep {
}

/** Waits until the client shows a screen. */
struct AwaitScreenStep {
    /** Simple class name as in ScreenInfo.screen; empty for no screen. */
    1: string screen,
    /** 1 to 600000. */
    2: i32 timeoutMillis
}

/** Waits until the client has a world and a player, or no world. */
struct AwaitWorldStep {
    /** 1 to 600000. */
    1: i32 timeoutMillis
}

/** One step of a sequence; set exactly one field. */
union SequenceStep {
    1: SetGameRuleStep setGameRule,
    2: TeleportPlayerStep teleportPlayer,
    3: AimRequest setPlayerAim,
    4: AimAtRequest aimAt,
    5: SetMousePositionStep setMousePosition,
    6: SendMouseButtonEventStep sendMouseButtonEvent,
    7: ClickMouseButtonStep clickMouseButton,
    8: ScrollMouseWheelStep scrollMouseWheel,
    9: SendKeyEventStep sendKeyEvent,
    10: ClickKeyStep clickKey,
    11: TypeTextStep typeText,
    12: SetWindowFocusStep setWindowFocus,
    13: ClearWindowFocusStep clearWindowFocus,
    14: AwaitScreenStep awaitScreen,
    15: AwaitWorldStep awaitWorldLoaded,
    16: AwaitWorldStep awaitWorldUnloaded
}

service HarnessService {

    /**
     * Runs up to 100 steps in order, each after the one before has succeeded. The first step that fails ends the
     * sequence; later steps are SKIPPED. Each action is checked when its turn comes, like a call of that endpoint.
     * The wait steps only work in a physical client and fail with error.operation.timeout. The payload is sequence.
     * Waits for at most waitMillis (0 returns at once, capped at 60000); use waitForOperation for longer sequences.
     */
    OperationResult runSequence(1: list<SequenceStep> steps, 2: i32 waitMillis) throws (1: HarnessFailure failure)

    /**
     * Waits for an operation to finish, for at most timeoutMillis (0 to read its state now, capped at 60000).
     * An operation that is still unfinished is returned as QUEUED or RUNNING and continues. Finished operations are
     * kept for 5 minutes, at most 256 operations in all; an unknown id fails with error.operation.unknown.
     */
    OperationResult waitForOperation(1: string operationId, 2: i32 timeoutMillis)
        throws (1: HarnessFailure failure)

    /**
     * Reports whether the game is fully loaded.
     *
     * Returns false while Forge is still loading mods (and, on the client, while the loading
     * overlay is still shown) and true once loading has completed.
     */
    bool isReady() throws (1: HarnessFailure failure)

    /**
     * Reports how far the game has got in starting up: the current lifecycle phase, a timeline of phase
     * changes, and Forge's own startup messages. Can be called as soon as the harness mod has been constructed.
     */
    GameStatus getStatus() throws (1: HarnessFailure failure)

    /** Reports the local player's world and its current settings and game rules. Only works in a physical client. */
    WorldSnapshot getCurrentPlayerWorld() throws (1: HarnessFailure failure)

    /**
     * Reports the specified server dimension's settings and current game rules. The dimensionId is its registry name.
     * Works on an integrated or dedicated server; returns loaded=false when that dimension is not loaded.
     */
    WorldSnapshot getWorldInfo(1: string dimensionId) throws (1: HarnessFailure failure)

    /** Lists all registered server dimensions, including those that are not currently loaded. */
    list<WorldReference> getWorlds() throws (1: HarnessFailure failure)

    /**
     * Sets one registered game rule on a loaded server dimension. The value is supplied as its game-rule string. An
     * unknown or unloaded dimension, an unknown rule or an invalid value fails the operation and changes nothing.
     * The payload is gameRule. Waits for at most waitMillis (0 returns at once, capped at 60000). Only works on an
     * integrated or dedicated server.
     */
    OperationResult setGameRule(1: string dimensionId, 2: string ruleName, 3: string value, 4: i32 waitMillis)
        throws (1: HarnessFailure failure)

    /**
     * Reports the basic state of one entity. The entity is a UUID, with or without dashes, or the name of an online
     * player. A given entity is read from the server, so it needs an integrated or dedicated server. Leave it empty
     * to read the local player as the client sees it, which only works in a physical client.
     */
    EntityInfo getEntity(1: string entity)
        throws (1: HarnessFailure failure)

    /**
     * Reports the state of one player: the same as getEntity plus player-only details. The player is a name or UUID,
     * and is resolved as in getEntity.
     */
    PlayerInfo getPlayer(1: string player)
        throws (1: HarnessFailure failure)

    /**
     * Moves a player to the position of their feet within their current dimension, keeping their look angles. The
     * player is a name or UUID; leave it empty for the local player of a client hosting an integrated server. Works
     * on an integrated or dedicated server, not on a client connected to another server without a player name.
     * The payload is player, as the server sees them after the move. For the local player the operation succeeds only
     * once the client has moved too, and fails with error.operation.timeout if that takes over 5 seconds, although
     * the server has moved the player. Waits for at most waitMillis (0 returns at once, capped at 60000).
     */
    OperationResult teleportPlayer(1: Vec3d position, 2: string player, 3: i32 waitMillis)
        throws (1: HarnessFailure failure)

    /**
     * Where a player is looking. An empty player reads the local client player (CLIENT only); a player name or UUID
     * is read from the server.
     */
    PlayerAim getPlayerAim(1: string player)
        throws (1: HarnessFailure failure)

    /**
     * Turns a player's view, taking the shortest way round; the operation succeeds once the game has applied it, with
     * the payload aim. A newer request for the same player cancels an unfinished one, which fails with
     * error.operation.cancelled. Waits for at most waitMillis (0 returns at once, capped at 60000).
     */
    OperationResult setPlayerAim(1: AimRequest request, 2: i32 waitMillis)
        throws (1: HarnessFailure failure)

    /**
     * Turns a player to look from their eyes at a point; otherwise behaves like setPlayerAim.
     */
    OperationResult aimAt(1: AimAtRequest request, 2: i32 waitMillis)
        throws (1: HarnessFailure failure)

    /** Reads one block from the local client's world or from a server world. */
    BlockInfo getBlock(1: BlockQuery query)
        throws (1: HarnessFailure failure)

    /**
     * Reads the tile entity (BlockEntity) of one block, including the NBT it saves. A client world only holds what was
     * synced to it. Fails when the chunk is not loaded or there is no tile entity.
     */
    TileEntityInfo getTileEntity(1: BlockQuery query)
        throws (1: HarnessFailure failure)

    /**
     * Reads the item stack in one slot of the menu a player has open, including the NBT it saves. With no screen open
     * the menu is the player's inventory. A client only holds what was synced to it. Fails when the slot is empty.
     */
    ItemStack getItemStack(1: ItemQuery query)
        throws (1: HarnessFailure failure)

    /** Reads a registered item's registry and localized properties by registry name. */
    Item getRegisteredItem(1: string key)
        throws (1: HarnessFailure failure)

    /** Lists every registered item's registry and localized properties. */
    list<Item> getRegisteredItems()
        throws (1: HarnessFailure failure)

    /** Reads a registered block's registry and localized properties by registry name. */
    BlockTypeInfo getRegisteredBlock(1: string key)
        throws (1: HarnessFailure failure)

    /** Lists every registered block's registry and localized properties. */
    list<BlockTypeInfo> getRegisteredBlocks()
        throws (1: HarnessFailure failure)

    /** Reads a registered entity type's registry and localized properties by registry name. */
    EntityTypeInfo getRegisteredEntity(1: string key)
        throws (1: HarnessFailure failure)

    /** Lists every registered entity type's registry and localized properties. */
    list<EntityTypeInfo> getRegisteredEntities()
        throws (1: HarnessFailure failure)

    /** Finds blocks in an area of the local client's world or of a server world. */
    BlockScanResult scanBlocks(1: BlockScanRequest request)
        throws (1: HarnessFailure failure)

    /**
     * Finds entities in a box of the local client's world or of a server world, without loading chunks. A client only
     * knows the entities the server has sent to it.
     */
    EntityScanResult scanEntities(1: EntityScanRequest request)
        throws (1: HarnessFailure failure)

    /**
     * What a player's line of sight meets, without moving their view. The line stops at chunks that are not loaded.
     */
    RaytraceResult raytrace(1: RaytraceRequest request)
        throws (1: HarnessFailure failure)

    /**
     * Reports the active client screen and its inspectable child UI items. Only works in a physical client.
     */
    ScreenInfo getScreen() throws (1: HarnessFailure failure)

    /** Reports every creative tab by stable ID, including current-page clickable bounds. Only works in a physical client. */
    CreativeTabsInfo getCreativeTabs() throws (1: HarnessFailure failure)

    /** Reports every slot in the active container screen's menu. Only works in a physical client. */
    ContainerSlots getContainerSlots() throws (1: HarnessFailure failure)

    /** Reports the mouse cursor position in Minecraft GUI-scaled screen coordinates. Only works in a physical client. */
    MousePosition getMousePosition() throws (1: HarnessFailure failure)

    /**
     * Moves the game's mouse cursor to the given Minecraft GUI-scaled screen coordinates. The move is delivered to
     * the game's own mouse handler, so the operating system cursor does not move. The payload is mousePosition. Waits
     * for at most waitMillis (0 returns at once, capped at 60000). Only works in a physical client.
     */
    OperationResult setMousePosition(1: double x, 2: double y, 3: i32 waitMillis) throws (1: HarnessFailure failure)

    /**
     * Presses or releases a mouse button at the game's current cursor position, using GLFW button numbers (0 left,
     * 1 right, 2 middle, up to 7). The event is delivered to the game's own mouse handler, so no operating system
     * input is sent. The payload mouseButton has the cursor position sampled immediately before the transition and, for a press, the
     * target observed at that moment. When expectedPosition is set on a PRESS, the cursor must be within one
     * GUI-scaled pixel of it, or nothing is pressed and the call fails with error.input.position_mismatch; a RELEASE
     * is never blocked. expectedPosition may be left unset to skip the check. Waits for at most waitMillis (0 returns
     * at once, capped at 60000). Only works in a physical client.
     */
    OperationResult sendMouseButtonEvent(1: i32 button, 2: MouseButtonAction action,
            3: MousePosition expectedPosition, 4: i32 waitMillis)
        throws (1: HarnessFailure failure)

    /**
     * Presses and then releases a mouse button at the game's current cursor position. The release is attempted even
     * if the press fails. The payload mouseButton has the press position and target. expectedPosition is checked like
     * a PRESS in sendMouseButtonEvent. Only works in a physical client.
     */
    OperationResult clickMouseButton(1: i32 button, 2: MousePosition expectedPosition, 3: i32 waitMillis)
        throws (1: HarnessFailure failure)

    /**
     * Scrolls the mouse wheel by the given GLFW horizontal and vertical offsets. The event is delivered to the game's
     * own mouse handler, so no operating system input is sent. The payload is input. Only works in a physical client.
     */
    OperationResult scrollMouseWheel(1: double horizontal, 2: double vertical, 3: i32 waitMillis)
        throws (1: HarnessFailure failure)

    /**
     * Presses or releases a keyboard key, using GLFW key codes (for example 69 for E, 256 for Escape, 340 for left
     * Shift) and a GLFW modifier bit mask (1 Shift, 2 Control, 4 Alt, 8 Super, 16 Caps Lock, 32 Num Lock; 0 for none).
     * The event is delivered to the game's own keyboard handler, so no operating system input is sent and the key
     * binding or screen reacts as it would to a real key. The modifiers are passed to the handler as given; they are
     * not tracked or held for later calls. Minecraft 1.14.4 reads Control, Shift and similar keys for shortcuts such as
     * Ctrl+A by polling the real keyboard, so a modifier here does not make those shortcuts work. The payload is
     * input; success means the client processed the event. Only works in a physical client.
     */
    OperationResult sendKeyEvent(1: i32 key, 2: KeyAction action, 3: i32 modifiers, 4: i32 waitMillis)
        throws (1: HarnessFailure failure)

    /**
     * Presses and then releases a keyboard key in one call. The release is attempted even if the press fails.
     * key and modifiers are as in sendKeyEvent. Only works in a physical client.
     */
    OperationResult clickKey(1: i32 key, 2: i32 modifiers, 3: i32 waitMillis)
        throws (1: HarnessFailure failure)

    /**
     * Types text into whatever the game currently accepts typed characters in, such as the chat box or a text field
     * on the open screen, one Unicode code point at a time through the game's own character handler. This is separate
     * from key presses: it does not press any key. With no screen open it fails with error.input.no_target; a screen
     * with no focused text field still drops the text. The payload is input. Only works in a physical client.
     */
    OperationResult typeText(1: string text, 2: i32 waitMillis)
        throws (1: HarnessFailure failure)

    /** Reports whether the game treats its window as focused, whether that is faked, and the real operating system focus. Only works in a physical client. */
    WindowFocusState getWindowFocus() throws (1: HarnessFailure failure)

    /**
     * Makes the game treat its window as focused (true) or unfocused (false) regardless of the operating system, so a
     * window that is in the background or has its operating system input blocked keeps behaving as focused: it does
     * not pause on lost focus and can capture the cursor. The game's own window focus events are ignored until
     * clearWindowFocus is called. Calling it again only changes the faked value. The payload is windowFocus, the
     * resulting state. Only works in a physical client.
     */
    OperationResult setWindowFocus(1: bool focused, 2: i32 waitMillis) throws (1: HarnessFailure failure)

    /**
     * Stops faking the window focus: the game's own focus events are restored and the game takes the real operating
     * system focus again. Does nothing when focus is not faked. The payload is windowFocus, the resulting state. Only
     * works in a physical client.
     */
    OperationResult clearWindowFocus(1: i32 waitMillis) throws (1: HarnessFailure failure)

    /** Captures the current client window as PNG bytes. Only works in a physical client. */
    binary takeScreenshot() throws (1: HarnessFailure failure)

    /** Captures a framebuffer-pixel rectangle as PNG bytes; end coordinates are exclusive. Only works in a client. */
    binary takeScreenshotRegion(1: i32 startX, 2: i32 startY, 3: i32 endX, 4: i32 endY)
        throws (1: HarnessFailure failure)

    /**
     * Lists every endpoint with the environments it supports and whether it can be called right now, so a test
     * runner can skip calls that cannot work. Always available.
     */
    EndpointCatalog getEndpoints() throws (1: HarnessFailure failure)
}
