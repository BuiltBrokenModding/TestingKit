package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.AimAtRequest;
import com.builtbroken.mc.testing.harness.thrift.AimRequest;
import com.builtbroken.mc.testing.harness.thrift.AwaitScreenStep;
import com.builtbroken.mc.testing.harness.thrift.InputResult;
import com.builtbroken.mc.testing.harness.thrift.SendKeyEventStep;
import com.builtbroken.mc.testing.harness.thrift.SendMouseButtonEventStep;
import com.builtbroken.mc.testing.harness.thrift.SequenceStep;
import com.builtbroken.mc.testing.harness.thrift.SetGameRuleStep;
import com.builtbroken.mc.testing.harness.thrift.BlockInfo;
import com.builtbroken.mc.testing.harness.thrift.BlockPosition;
import com.builtbroken.mc.testing.harness.thrift.BlockQuery;
import com.builtbroken.mc.testing.harness.thrift.BlockScanRequest;
import com.builtbroken.mc.testing.harness.thrift.BlockScanResult;
import com.builtbroken.mc.testing.harness.thrift.BlockTypeInfo;
import com.builtbroken.mc.testing.harness.thrift.ContainerSlots;
import com.builtbroken.mc.testing.harness.thrift.CreativeTabsInfo;
import com.builtbroken.mc.testing.harness.thrift.EndpointCatalog;
import com.builtbroken.mc.testing.harness.thrift.ItemQuery;
import com.builtbroken.mc.testing.harness.thrift.ItemStack;
import com.builtbroken.mc.testing.harness.thrift.EntityInfo;
import com.builtbroken.mc.testing.harness.thrift.EntityScanRequest;
import com.builtbroken.mc.testing.harness.thrift.EntityScanResult;
import com.builtbroken.mc.testing.harness.thrift.EntityTypeInfo;
import com.builtbroken.mc.testing.harness.thrift.GameStatus;
import com.builtbroken.mc.testing.harness.thrift.HarnessError;
import com.builtbroken.mc.testing.harness.thrift.HarnessFailure;
import com.builtbroken.mc.testing.harness.thrift.HarnessService;
import com.builtbroken.mc.testing.harness.thrift.Item;
import com.builtbroken.mc.testing.harness.thrift.KeyAction;
import com.builtbroken.mc.testing.harness.thrift.MouseButtonAction;
import com.builtbroken.mc.testing.harness.thrift.MousePosition;
import com.builtbroken.mc.testing.harness.thrift.OperationPayload;
import com.builtbroken.mc.testing.harness.thrift.OperationResult;
import com.builtbroken.mc.testing.harness.thrift.PlayerAim;
import com.builtbroken.mc.testing.harness.thrift.PlayerInfo;
import com.builtbroken.mc.testing.harness.thrift.RaytraceRequest;
import com.builtbroken.mc.testing.harness.thrift.RaytraceResult;
import com.builtbroken.mc.testing.harness.thrift.ScreenInfo;
import com.builtbroken.mc.testing.harness.thrift.TileEntityInfo;
import com.builtbroken.mc.testing.harness.thrift.Vec3d;
import com.builtbroken.mc.testing.harness.thrift.WindowFocusState;
import com.builtbroken.mc.testing.harness.thrift.WorldReference;
import com.builtbroken.mc.testing.harness.thrift.WorldSnapshot;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Implementation of the {@link HarnessService} Thrift API. Each call is checked
 * against the {@link EndpointRegistry} first, so a call that cannot work in the
 * current environment is refused. Every failure reaches the caller as a
 * {@link HarnessFailure} with an error key.
 */
@SuppressWarnings("PMD.DataflowAnomalyAnalysis") // Reports the final locals used to validate requests
public class HarnessServiceHandler implements HarnessService.Iface
{
	private static final Logger LOGGER = LogManager.getLogger(HarnessServiceHandler.class);

	/** Phase reported before the harness has recorded any. */
	static final String UNKNOWN_PHASE = "UNKNOWN";
	/** Largest horizontal coordinate Minecraft allows for an entity. */
	private static final double MAX_HORIZONTAL_COORDINATE = 30_000_000;
	private static final int MAX_TURN_TICKS = 200;
	private static final double MAX_PITCH = 90;
	private static final int MAX_SCAN_BLOCKS = 32_768;
	/**
	 * Longest horizontal side of an entity search, which bounds the chunks it
	 * visits.
	 */
	private static final double MAX_ENTITY_SCAN_SIDE = 512;
	private static final int MAX_SCAN_ENTITIES = 32_768;
	private static final double MAX_TRACE_DISTANCE = 128;
	private static final int MAX_SEQUENCE_STEPS = 100;
	private static final int MAX_STEP_TIMEOUT_MILLIS = 600_000;

	private final GameLoadState loadState;
	private final GamePhaseTracker phaseTracker;
	private final HarnessOperationCoordinator operations = new HarnessOperationCoordinator();
	private final SequenceRunner sequences = new SequenceRunner();
	private final EnvironmentProbe probe;
	private final EndpointRegistry registry;

	public HarnessServiceHandler(GameLoadState loadState)
	{
		this(loadState, new GamePhaseTracker(), EnvironmentProbe.NONE);
	}

	public HarnessServiceHandler(GameLoadState loadState, GamePhaseTracker phaseTracker, EnvironmentProbe probe)
	{
		this(loadState, phaseTracker, probe, EndpointRegistry.defaults());
	}

	public HarnessServiceHandler(GameLoadState loadState, GamePhaseTracker phaseTracker, EnvironmentProbe probe,
			EndpointRegistry registry)
	{
		this.loadState = loadState;
		this.phaseTracker = phaseTracker;
		this.probe = probe;
		this.registry = registry;
	}

	@Override
	public boolean isReady() throws HarnessFailure
	{
		return call(EndpointRegistry.IS_READY, () ->
		{
			registry.require(EndpointRegistry.IS_READY, probe.activeEnvironments());
			return loadState.isFullyLoaded();
		});
	}

	@Override
	public GameStatus getStatus() throws HarnessFailure
	{
		return call(EndpointRegistry.GET_STATUS, () ->
		{
			registry.require(EndpointRegistry.GET_STATUS, probe.activeEnvironments());
			final GameStatus status = new GameStatus();
			status.setReady(loadState.isFullyLoaded());
			status.setPhase(phaseTracker.current().map(GamePhase::name).orElse(UNKNOWN_PHASE));
			status.setSide(probe.side());
			status.setJvmUptimeMillis(phaseTracker.jvmUptimeMillis());
			status.setPhases(phaseTracker.history());
			status.setStartupMessages(probe.startupMessages());
			status.setLoadingFailed(probe.loadingFailed());
			status.setLoadingWarnings(probe.loadingWarnings());
			return status;
		});
	}

	@Override
	public WorldSnapshot getCurrentPlayerWorld() throws HarnessFailure
	{
		return call(EndpointRegistry.GET_CURRENT_PLAYER_WORLD, () ->
		{
			requireEndpoint(EndpointRegistry.GET_CURRENT_PLAYER_WORLD);
			return probe.currentPlayerWorld();
		});
	}

	@Override
	public WorldSnapshot getWorldInfo(String dimensionId) throws HarnessFailure
	{
		return call(EndpointRegistry.GET_WORLD_INFO, () ->
		{
			requireEndpoint(EndpointRegistry.GET_WORLD_INFO);
			requireServer();
			return probe.worldInfo(dimensionId);
		});
	}

	@Override
	public List<WorldReference> getWorlds() throws HarnessFailure
	{
		return call(EndpointRegistry.GET_WORLDS, () ->
		{
			requireEndpoint(EndpointRegistry.GET_WORLDS);
			requireServer();
			return probe.worlds();
		});
	}

	@Override
	public OperationResult setGameRule(String dimensionId, String ruleName, String value, int waitMillis)
			throws HarnessFailure
	{
		return call(EndpointRegistry.SET_GAME_RULE, () ->
		{
			requireAction(EndpointRegistry.SET_GAME_RULE);
			requireServer();
			return operations.submitServer(() -> probe.setGameRule(dimensionId, ruleName, value),
					OperationPayload::gameRule, waitMillis);
		});
	}

	@Override
	public OperationResult runSequence(List<SequenceStep> steps, int waitMillis) throws HarnessFailure
	{
		return call(EndpointRegistry.RUN_SEQUENCE, () ->
		{
			requireAction(EndpointRegistry.RUN_SEQUENCE);
			if (steps == null || steps.isEmpty() || steps.size() > MAX_SEQUENCE_STEPS)
			{
				throw invalidRequest("A sequence needs 1 to " + MAX_SEQUENCE_STEPS + " steps");
			}
			// All steps are turned into calls first, so that a malformed one stops the
			// whole sequence
			final List<SequenceRunner.Step> calls = steps.stream().map(this::step).collect(Collectors.toList());
			return operations.submit(() -> sequences.run(calls), Function.identity(), waitMillis);
		});
	}

	private SequenceRunner.Step step(SequenceStep step)
	{
		if (step == null || step.getSetField() == null)
		{
			throw invalidRequest("Every step needs exactly one field set");
		}
		switch (step.getSetField())
		{
			case AWAIT_SCREEN :
				final AwaitScreenStep screen = step.getAwaitScreen();
				requireStepTimeout(screen.getTimeoutMillis());
				return await(() -> probe.awaitScreen(screen.getScreen(), screen.getTimeoutMillis()));
			case AWAIT_WORLD_LOADED :
				final int loadTimeout = step.getAwaitWorldLoaded().getTimeoutMillis();
				requireStepTimeout(loadTimeout);
				return await(() -> probe.awaitWorld(true, loadTimeout));
			case AWAIT_WORLD_UNLOADED :
				final int unloadTimeout = step.getAwaitWorldUnloaded().getTimeoutMillis();
				requireStepTimeout(unloadTimeout);
				return await(() -> probe.awaitWorld(false, unloadTimeout));
			default :
				return () -> operations.completion(perform(step).getOperationId());
		}
	}

	private SequenceRunner.Step await(Supplier<CompletableFuture<InputResult>> wait)
	{
		return () -> operations.completion(call(EndpointRegistry.RUN_SEQUENCE, () ->
		{
			requireAction(EndpointRegistry.RUN_SEQUENCE);
			return operations.submit(wait, OperationPayload::input, 0);
		}).getOperationId());
	}

	/** Calls the endpoint an action step names, without waiting for it. */
	private OperationResult perform(SequenceStep step) throws HarnessFailure
	{
		switch (step.getSetField())
		{
			case SET_GAME_RULE :
				final SetGameRuleStep rule = step.getSetGameRule();
				return setGameRule(rule.getDimensionId(), rule.getRuleName(), rule.getValue(), 0);
			case TELEPORT_PLAYER :
				return teleportPlayer(step.getTeleportPlayer().getPosition(), step.getTeleportPlayer().getPlayer(), 0);
			case SET_PLAYER_AIM :
				return setPlayerAim(step.getSetPlayerAim(), 0);
			case AIM_AT :
				return aimAt(step.getAimAt(), 0);
			case SET_MOUSE_POSITION :
				return setMousePosition(step.getSetMousePosition().getX(), step.getSetMousePosition().getY(), 0);
			case SEND_MOUSE_BUTTON_EVENT :
				final SendMouseButtonEventStep event = step.getSendMouseButtonEvent();
				return sendMouseButtonEvent(event.getButton(), event.getAction(), event.getExpectedPosition(), 0);
			case CLICK_MOUSE_BUTTON :
				return clickMouseButton(step.getClickMouseButton().getButton(),
						step.getClickMouseButton().getExpectedPosition(), 0);
			case SCROLL_MOUSE_WHEEL :
				return scrollMouseWheel(step.getScrollMouseWheel().getHorizontal(),
						step.getScrollMouseWheel().getVertical(), 0);
			case SEND_KEY_EVENT :
				final SendKeyEventStep key = step.getSendKeyEvent();
				return sendKeyEvent(key.getKey(), key.getAction(), key.getModifiers(), 0);
			case CLICK_KEY :
				return clickKey(step.getClickKey().getKey(), step.getClickKey().getModifiers(), 0);
			case TYPE_TEXT :
				return typeText(step.getTypeText().getText(), 0);
			case SET_WINDOW_FOCUS :
				return setWindowFocus(step.getSetWindowFocus().isFocused(), 0);
			case CLEAR_WINDOW_FOCUS :
				return clearWindowFocus(0);
			default :
				throw new IllegalArgumentException("Not an action step: " + step.getSetField());
		}
	}

	private static void requireStepTimeout(int timeoutMillis)
	{
		if (timeoutMillis < 1 || timeoutMillis > MAX_STEP_TIMEOUT_MILLIS)
		{
			throw invalidRequest("timeoutMillis must be between 1 and " + MAX_STEP_TIMEOUT_MILLIS);
		}
	}

	@Override
	public OperationResult waitForOperation(String operationId, int timeoutMillis) throws HarnessFailure
	{
		return call(EndpointRegistry.WAIT_FOR_OPERATION, () ->
		{
			registry.require(EndpointRegistry.WAIT_FOR_OPERATION, probe.activeEnvironments());
			return operations.await(operationId, timeoutMillis);
		});
	}

	@Override
	public EntityInfo getEntity(String entity) throws HarnessFailure
	{
		return call(EndpointRegistry.GET_ENTITY,
				() -> probe.entity(requireTarget(EndpointRegistry.GET_ENTITY, entity)));
	}

	@Override
	public PlayerInfo getPlayer(String player) throws HarnessFailure
	{
		return call(EndpointRegistry.GET_PLAYER,
				() -> probe.player(requireTarget(EndpointRegistry.GET_PLAYER, player)));
	}

	@Override
	public OperationResult teleportPlayer(Vec3d position, String player, int waitMillis) throws HarnessFailure
	{
		return call(EndpointRegistry.TELEPORT_PLAYER, () ->
		{
			final String target = requireTarget(EndpointRegistry.TELEPORT_PLAYER, player);
			requireReady();
			// The server moves the player, also the local one
			requireServer();
			if (position == null || !isInWorld(position))
			{
				throw invalidRequest("The position must be finite and within " + MAX_HORIZONTAL_COORDINATE
						+ " blocks of the origin horizontally");
			}
			return operations.submitServer(() -> probe.teleportPlayer(position, target), OperationPayload::player,
					waitMillis);
		});
	}

	@Override
	public PlayerAim getPlayerAim(String player) throws HarnessFailure
	{
		return call(EndpointRegistry.GET_PLAYER_AIM,
				() -> probe.playerAim(requireTarget(EndpointRegistry.GET_PLAYER_AIM, player)));
	}

	@Override
	public OperationResult setPlayerAim(AimRequest request, int waitMillis) throws HarnessFailure
	{
		return call(EndpointRegistry.SET_PLAYER_AIM, () ->
		{
			final String player = requireTarget(EndpointRegistry.SET_PLAYER_AIM,
					request == null ? null : request.getPlayer());
			requireReady();
			if (request == null || !Double.isFinite(request.getYaw()) || !(Math.abs(request.getPitch()) <= MAX_PITCH))
			{
				throw invalidRequest("Yaw must be finite and pitch between -90 and 90");
			}
			final AimAngles angles = new AimAngles(request.getYaw(), request.getPitch());
			return turn(eye -> angles, requireTurnTicks(request.getDurationTicks()), player, waitMillis);
		});
	}

	@Override
	public OperationResult aimAt(AimAtRequest request, int waitMillis) throws HarnessFailure
	{
		return call(EndpointRegistry.AIM_AT, () ->
		{
			final String player = requireTarget(EndpointRegistry.AIM_AT, request == null ? null : request.getPlayer());
			requireReady();
			if (request == null || request.getTarget() == null || !isInWorld(request.getTarget()))
			{
				throw invalidRequest("The target must be finite and within " + MAX_HORIZONTAL_COORDINATE
						+ " blocks of the origin horizontally");
			}
			final Vec3d target = request.getTarget();
			return turn(eye -> AimAngles.towards(eye, target), requireTurnTicks(request.getDurationTicks()), player,
					waitMillis);
		});
	}

	private OperationResult turn(Function<Vec3d, AimAngles> target, int durationTicks, String player, int waitMillis)
	{
		final Supplier<CompletableFuture<PlayerAim>> start = () -> probe.turnPlayer(target, durationTicks, player);
		// A named player is turned by the server, the local one by the client
		return player == null
				? operations.submit(start, OperationPayload::aim, waitMillis)
				: operations.submitServer(start, OperationPayload::aim, waitMillis);
	}

	/** Fails the unfinished operations, as the game is shutting down. */
	void onGameStopping()
	{
		operations.failPending(harnessConstants.ERROR_GAME_STOPPING, false);
	}

	/** Fails the unfinished operations that need the server, as it is stopping. */
	void onServerStopping()
	{
		operations.failPending(harnessConstants.ERROR_SERVER_STOPPING, true);
	}

	@Override
	public BlockInfo getBlock(BlockQuery query) throws HarnessFailure
	{
		return call(EndpointRegistry.GET_BLOCK, () ->
		{
			final WorldTarget target = requireBlockTarget(EndpointRegistry.GET_BLOCK, query);
			return probe.block(query.getPosition(), target);
		});
	}

	@Override
	public BlockTypeInfo getRegisteredBlock(String key) throws HarnessFailure
	{
		return call(EndpointRegistry.GET_REGISTERED_BLOCK, () ->
		{
			if (key == null || key.trim().isEmpty())
			{
				throw invalidRequest("A block registry name is required");
			}
			return probe.blockInfo(key);
		});
	}

	@Override
	public List<BlockTypeInfo> getRegisteredBlocks() throws HarnessFailure
	{
		return call(EndpointRegistry.GET_REGISTERED_BLOCKS, probe::registeredBlocks);
	}

	@Override
	public EntityTypeInfo getRegisteredEntity(String key) throws HarnessFailure
	{
		return call(EndpointRegistry.GET_REGISTERED_ENTITY, () ->
		{
			if (key == null || key.trim().isEmpty())
			{
				throw invalidRequest("An entity type registry name is required");
			}
			return probe.entityTypeInfo(key);
		});
	}

	@Override
	public List<EntityTypeInfo> getRegisteredEntities() throws HarnessFailure
	{
		return call(EndpointRegistry.GET_REGISTERED_ENTITIES, probe::registeredEntityTypes);
	}

	@Override
	public TileEntityInfo getTileEntity(BlockQuery query) throws HarnessFailure
	{
		return call(EndpointRegistry.GET_TILE_ENTITY, () ->
		{
			final WorldTarget target = requireBlockTarget(EndpointRegistry.GET_TILE_ENTITY, query);
			return probe.tileEntity(query.getPosition(), target);
		});
	}

	@Override
	public ItemStack getItemStack(ItemQuery query) throws HarnessFailure
	{
		return call(EndpointRegistry.GET_ITEM_STACK, () ->
		{
			if (query == null)
			{
				throw invalidRequest("A query is required");
			}
			final String player = requireTarget(EndpointRegistry.GET_ITEM_STACK, query.getPlayer());
			if (query.getSlot() < 0)
			{
				throw invalidRequest("The slot cannot be negative");
			}
			return probe.itemStack(query.getSlot(), player);
		});
	}

	@Override
	public Item getRegisteredItem(String key) throws HarnessFailure
	{
		return call(EndpointRegistry.GET_REGISTERED_ITEM, () ->
		{
			if (key == null || key.trim().isEmpty())
			{
				throw invalidRequest("An item registry name is required");
			}
			return probe.itemInfo(key);
		});
	}

	@Override
	public List<Item> getRegisteredItems() throws HarnessFailure
	{
		return call(EndpointRegistry.GET_REGISTERED_ITEMS, probe::registeredItems);
	}

	@Override
	public BlockScanResult scanBlocks(BlockScanRequest request) throws HarnessFailure
	{
		return call(EndpointRegistry.SCAN_BLOCKS, () ->
		{
			if (request == null)
			{
				throw invalidRequest("A request is required");
			}
			final WorldTarget target = requireWorld(EndpointRegistry.SCAN_BLOCKS, request.getPlayer(),
					request.getDimensionId());
			requireBlockPosition(request.getStart());
			requireBlockPosition(request.getEnd());
			requireScanSize(request.getStart(), request.getEnd());
			if (request.isSetMaxResults())
			{
				requireMaxResults(request.getMaxResults(), MAX_SCAN_BLOCKS);
			}
			return probe.scanBlocks(request, target);
		});
	}

	@Override
	public EntityScanResult scanEntities(EntityScanRequest request) throws HarnessFailure
	{
		return call(EndpointRegistry.SCAN_ENTITIES, () ->
		{
			if (request == null)
			{
				throw invalidRequest("A request is required");
			}
			final WorldTarget target = requireWorld(EndpointRegistry.SCAN_ENTITIES, request.getPlayer(),
					request.getDimensionId());
			requireEntityBox(request.getStart(), request.getEnd());
			if (request.isSetMaxResults())
			{
				requireMaxResults(request.getMaxResults(), MAX_SCAN_ENTITIES);
			}
			return probe.scanEntities(request, target);
		});
	}

	@Override
	public RaytraceResult raytrace(RaytraceRequest request) throws HarnessFailure
	{
		return call(EndpointRegistry.RAYTRACE, () ->
		{
			final String player = requireTarget(EndpointRegistry.RAYTRACE,
					request == null ? null : request.getPlayer());
			if (request == null)
			{
				throw invalidRequest("A request is required");
			}
			if (request.isSetYaw() && !Double.isFinite(request.getYaw())
					|| request.isSetPitch() && !(Math.abs(request.getPitch()) <= MAX_PITCH))
			{
				throw invalidRequest("Yaw must be finite and pitch between -90 and 90");
			}
			if (request.isSetDistance() && !(request.getDistance() > 0 && request.getDistance() <= MAX_TRACE_DISTANCE))
			{
				throw invalidRequest("distance must be above 0 and at most " + MAX_TRACE_DISTANCE);
			}
			return probe.raytrace(request, player);
		});
	}

	private <T> T call(String endpoint, Supplier<T> call) throws HarnessFailure
	{
		try
		{
			return call.get();
		} catch (HarnessRefusal refusal)
		{
			throw failure(endpoint, refusal.getError(), refusal);
		} catch (RuntimeException e)
		{
			LOGGER.error("Unexpected error in harness endpoint {}", endpoint, e);
			throw failure(endpoint, HarnessErrors.error(harnessConstants.ERROR_INTERNAL), e);
		}
	}

	private static HarnessFailure failure(String endpoint, HarnessError error, RuntimeException cause)
	{
		final HarnessFailure failure = new HarnessFailure(endpoint, error);
		failure.initCause(cause);
		return failure;
	}

	/** For a call that only reads the game. */
	private void requireEndpoint(String endpoint)
	{
		registry.require(endpoint, probe.activeEnvironments());
		requireRunning();
	}

	/** For a call that changes the game. */
	private void requireAction(String endpoint)
	{
		requireEndpoint(endpoint);
		requireReady();
	}

	private void requireRunning()
	{
		if (loadState.isStopping())
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_GAME_STOPPING);
		}
	}

	private void requireReady()
	{
		if (probe.loadingFailed())
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_GAME_LOADING_FAILED);
		}
		if (!loadState.isFullyLoaded())
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_GAME_NOT_READY);
		}
	}

	private void requireServer()
	{
		if (loadState.isServerStopping())
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_SERVER_STOPPING);
		}
	}

	private static HarnessRefusal invalidRequest(String reason)
	{
		return HarnessErrors.refusal(harnessConstants.ERROR_REQUEST_INVALID, reason);
	}

	private static void requireScanSize(BlockPosition start, BlockPosition end)
	{
		// Each side is checked first, so that the product cannot overflow
		final long width = Math.abs((long) start.getX() - end.getX()) + 1;
		final long height = Math.abs((long) start.getY() - end.getY()) + 1;
		final long depth = Math.abs((long) start.getZ() - end.getZ()) + 1;
		if (width > MAX_SCAN_BLOCKS || height > MAX_SCAN_BLOCKS || depth > MAX_SCAN_BLOCKS
				|| width * height > MAX_SCAN_BLOCKS || width * height * depth > MAX_SCAN_BLOCKS)
		{
			throw invalidRequest("A scan can cover at most " + MAX_SCAN_BLOCKS + " positions");
		}
	}

	private static void requireMaxResults(int maxResults, int limit)
	{
		if (maxResults < 1 || maxResults > limit)
		{
			throw invalidRequest("maxResults must be between 1 and " + limit);
		}
	}

	private static void requireEntityBox(Vec3d start, Vec3d end)
	{
		// The height is limited too, as the game overflows on extreme values
		if (start == null || end == null || !isInWorld(start) || !isInWorld(end)
				|| Math.abs(start.getY()) > MAX_HORIZONTAL_COORDINATE
				|| Math.abs(end.getY()) > MAX_HORIZONTAL_COORDINATE)
		{
			throw invalidRequest(
					"Two corners within " + MAX_HORIZONTAL_COORDINATE + " of the origin on every axis are required");
		}
		if (Math.abs(start.getX() - end.getX()) > MAX_ENTITY_SCAN_SIDE
				|| Math.abs(start.getZ() - end.getZ()) > MAX_ENTITY_SCAN_SIDE)
		{
			throw invalidRequest("An entity scan can be at most " + MAX_ENTITY_SCAN_SIDE + " blocks long and wide");
		}
	}

	private WorldTarget requireWorld(String endpoint, String player, String dimensionId)
	{
		if (isBlank(dimensionId))
		{
			return new WorldTarget(requireTarget(endpoint, player), null);
		}
		if (!isBlank(player))
		{
			throw invalidRequest("Give a player or a dimensionId, not both");
		}
		return new WorldTarget(null, requireTarget(endpoint, dimensionId));
	}

	private WorldTarget requireBlockTarget(String endpoint, BlockQuery query)
	{
		if (query == null)
		{
			throw invalidRequest("A query is required");
		}
		final WorldTarget target = requireWorld(endpoint, query.getPlayer(), query.getDimensionId());
		requireBlockPosition(query.getPosition());
		return target;
	}

	private static void requireBlockPosition(BlockPosition position)
	{
		if (position == null || Math.abs((double) position.getX()) > MAX_HORIZONTAL_COORDINATE
				|| Math.abs((double) position.getZ()) > MAX_HORIZONTAL_COORDINATE)
		{
			throw invalidRequest("A block position within " + MAX_HORIZONTAL_COORDINATE
					+ " blocks of the origin horizontally is required");
		}
	}

	private static int requireTurnTicks(int durationTicks)
	{
		if (durationTicks < 0 || durationTicks > MAX_TURN_TICKS)
		{
			throw invalidRequest("durationTicks must be between 0 and " + MAX_TURN_TICKS);
		}
		return durationTicks;
	}

	private static boolean isInWorld(Vec3d position)
	{
		return Double.isFinite(position.getY()) && Math.abs(position.getX()) <= MAX_HORIZONTAL_COORDINATE
				&& Math.abs(position.getZ()) <= MAX_HORIZONTAL_COORDINATE;
	}

	/**
	 * A blank target is the local client player, which needs a physical client. A
	 * named target is read from the server.
	 *
	 * @return the target, or null for the local player
	 */
	private String requireTarget(String endpoint, String target)
	{
		final Set<HarnessEnvironment> active = probe.activeEnvironments();
		registry.require(endpoint, active);
		requireRunning();
		if (isBlank(target))
		{
			if (!active.contains(HarnessEnvironment.CLIENT))
			{
				throw unsupported(
						"Without a player or entity " + endpoint + " reads the local player, which needs a CLIENT");
			}
			return null;
		}
		if (!active.contains(HarnessEnvironment.LAN_SERVER) && !active.contains(HarnessEnvironment.DEDICATED_SERVER))
		{
			throw unsupported(
					"A named player, entity or dimension is read from the server, which needs a LAN_SERVER or DEDICATED_SERVER");
		}
		requireServer();
		return target.trim();
	}

	private static HarnessRefusal unsupported(String reason)
	{
		return HarnessErrors.refusal(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT, reason);
	}

	private static boolean isBlank(String value)
	{
		return value == null || value.trim().isEmpty();
	}

	@Override
	public ScreenInfo getScreen() throws HarnessFailure
	{
		return call(EndpointRegistry.GET_SCREEN, () ->
		{
			requireEndpoint(EndpointRegistry.GET_SCREEN);
			return new ScreenInfo().setScreen(probe.currentScreen()).setElements(probe.currentScreenUIItems());
		});
	}

	@Override
	public CreativeTabsInfo getCreativeTabs() throws HarnessFailure
	{
		return call(EndpointRegistry.GET_CREATIVE_TABS, () ->
		{
			requireEndpoint(EndpointRegistry.GET_CREATIVE_TABS);
			return probe.currentCreativeTabs();
		});
	}

	@Override
	public ContainerSlots getContainerSlots() throws HarnessFailure
	{
		return call(EndpointRegistry.GET_CONTAINER_SLOTS, () ->
		{
			requireEndpoint(EndpointRegistry.GET_CONTAINER_SLOTS);
			return probe.currentContainerSlots();
		});
	}

	@Override
	public MousePosition getMousePosition() throws HarnessFailure
	{
		return call(EndpointRegistry.GET_MOUSE_POSITION, () ->
		{
			requireEndpoint(EndpointRegistry.GET_MOUSE_POSITION);
			return probe.currentMousePosition();
		});
	}

	@Override
	public OperationResult setMousePosition(double x, double y, int waitMillis) throws HarnessFailure
	{
		return call(EndpointRegistry.SET_MOUSE_POSITION, () ->
		{
			requireAction(EndpointRegistry.SET_MOUSE_POSITION);
			return operations.submit(() -> probe.setMousePosition(x, y), OperationPayload::mousePosition, waitMillis);
		});
	}

	@Override
	public OperationResult scrollMouseWheel(double horizontal, double vertical, int waitMillis) throws HarnessFailure
	{
		return call(EndpointRegistry.SCROLL_MOUSE_WHEEL, () ->
		{
			requireAction(EndpointRegistry.SCROLL_MOUSE_WHEEL);
			ClientMouseCheck.validateScroll(horizontal, vertical);
			return operations.submit(() -> probe.scrollMouseWheel(horizontal, vertical), OperationPayload::input,
					waitMillis);
		});
	}

	@Override
	public OperationResult sendMouseButtonEvent(int button, MouseButtonAction action, MousePosition expectedPosition,
			int waitMillis) throws HarnessFailure
	{
		return call(EndpointRegistry.SEND_MOUSE_BUTTON_EVENT, () ->
		{
			requireAction(EndpointRegistry.SEND_MOUSE_BUTTON_EVENT);
			return operations.submit(() -> probe.sendMouseButtonEvent(button, action, expectedPosition),
					OperationPayload::mouseButton, waitMillis);
		});
	}

	@Override
	public OperationResult clickMouseButton(int button, MousePosition expectedPosition, int waitMillis)
			throws HarnessFailure
	{
		return call(EndpointRegistry.CLICK_MOUSE_BUTTON, () ->
		{
			requireAction(EndpointRegistry.CLICK_MOUSE_BUTTON);
			return operations.submit(() -> probe.clickMouseButton(button, expectedPosition),
					OperationPayload::mouseButton, waitMillis);
		});
	}

	@Override
	public OperationResult sendKeyEvent(int key, KeyAction action, int modifiers, int waitMillis) throws HarnessFailure
	{
		return call(EndpointRegistry.SEND_KEY_EVENT, () ->
		{
			requireAction(EndpointRegistry.SEND_KEY_EVENT);
			return operations.submit(() -> probe.sendKeyEvent(key, action, modifiers), OperationPayload::input,
					waitMillis);
		});
	}

	@Override
	public OperationResult clickKey(int key, int modifiers, int waitMillis) throws HarnessFailure
	{
		return call(EndpointRegistry.CLICK_KEY, () ->
		{
			requireAction(EndpointRegistry.CLICK_KEY);
			return operations.submit(() -> probe.clickKey(key, modifiers), OperationPayload::input, waitMillis);
		});
	}

	@Override
	public OperationResult typeText(String text, int waitMillis) throws HarnessFailure
	{
		return call(EndpointRegistry.TYPE_TEXT, () ->
		{
			requireAction(EndpointRegistry.TYPE_TEXT);
			return operations.submit(() -> probe.typeText(text), OperationPayload::input, waitMillis);
		});
	}

	@Override
	public WindowFocusState getWindowFocus() throws HarnessFailure
	{
		return call(EndpointRegistry.GET_WINDOW_FOCUS, () ->
		{
			requireEndpoint(EndpointRegistry.GET_WINDOW_FOCUS);
			return probe.windowFocus();
		});
	}

	@Override
	public OperationResult setWindowFocus(boolean focused, int waitMillis) throws HarnessFailure
	{
		return call(EndpointRegistry.SET_WINDOW_FOCUS, () ->
		{
			requireAction(EndpointRegistry.SET_WINDOW_FOCUS);
			return operations.submit(() -> probe.setWindowFocus(focused), OperationPayload::windowFocus, waitMillis);
		});
	}

	@Override
	public OperationResult clearWindowFocus(int waitMillis) throws HarnessFailure
	{
		return call(EndpointRegistry.CLEAR_WINDOW_FOCUS, () ->
		{
			requireAction(EndpointRegistry.CLEAR_WINDOW_FOCUS);
			return operations.submit(probe::clearWindowFocus, OperationPayload::windowFocus, waitMillis);
		});
	}

	@Override
	public ByteBuffer takeScreenshot() throws HarnessFailure
	{
		return call(EndpointRegistry.TAKE_SCREENSHOT, () ->
		{
			requireEndpoint(EndpointRegistry.TAKE_SCREENSHOT);
			return ByteBuffer.wrap(probe.takeScreenshot());
		});
	}

	@Override
	public ByteBuffer takeScreenshotRegion(int startX, int startY, int endX, int endY) throws HarnessFailure
	{
		return call(EndpointRegistry.TAKE_SCREENSHOT_REGION, () ->
		{
			requireEndpoint(EndpointRegistry.TAKE_SCREENSHOT_REGION);
			if (startX < 0 || startY < 0 || endX <= startX || endY <= startY)
			{
				throw invalidRequest("Coordinates must define a non-empty rectangle with non-negative origin");
			}
			return ByteBuffer.wrap(probe.takeScreenshotRegion(startX, startY, endX, endY));
		});
	}

	/**
	 * Not gated by endpoint availability; the processor still authenticates the
	 * connection before dispatch.
	 */
	@Override
	public EndpointCatalog getEndpoints()
	{
		return registry.catalog(probe.activeEnvironments());
	}
}
