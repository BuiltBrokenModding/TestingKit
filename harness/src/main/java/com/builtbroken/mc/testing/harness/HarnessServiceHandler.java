package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.AimAtRequest;
import com.builtbroken.mc.testing.harness.thrift.AimRequest;
import com.builtbroken.mc.testing.harness.thrift.BlockInfo;
import com.builtbroken.mc.testing.harness.thrift.BlockPosition;
import com.builtbroken.mc.testing.harness.thrift.BlockQuery;
import com.builtbroken.mc.testing.harness.thrift.BlockScanRequest;
import com.builtbroken.mc.testing.harness.thrift.BlockScanResult;
import com.builtbroken.mc.testing.harness.thrift.ContainerSlots;
import com.builtbroken.mc.testing.harness.thrift.EndpointCatalog;
import com.builtbroken.mc.testing.harness.thrift.EndpointUnavailable;
import com.builtbroken.mc.testing.harness.thrift.EntityInfo;
import com.builtbroken.mc.testing.harness.thrift.GameStatus;
import com.builtbroken.mc.testing.harness.thrift.HarnessService;
import com.builtbroken.mc.testing.harness.thrift.InvalidContainerRequest;
import com.builtbroken.mc.testing.harness.thrift.InvalidKeyboardInput;
import com.builtbroken.mc.testing.harness.thrift.InvalidMouseButton;
import com.builtbroken.mc.testing.harness.thrift.InvalidMouseScroll;
import com.builtbroken.mc.testing.harness.thrift.InvalidScreenshotRegion;
import com.builtbroken.mc.testing.harness.thrift.InvalidWorldRequest;
import com.builtbroken.mc.testing.harness.thrift.KeyAction;
import com.builtbroken.mc.testing.harness.thrift.MouseButtonAction;
import com.builtbroken.mc.testing.harness.thrift.MouseButtonResult;
import com.builtbroken.mc.testing.harness.thrift.MousePosition;
import com.builtbroken.mc.testing.harness.thrift.MousePositionMismatch;
import com.builtbroken.mc.testing.harness.thrift.PlayerAim;
import com.builtbroken.mc.testing.harness.thrift.PlayerInfo;
import com.builtbroken.mc.testing.harness.thrift.RaytraceRequest;
import com.builtbroken.mc.testing.harness.thrift.RaytraceResult;
import com.builtbroken.mc.testing.harness.thrift.ScreenInfo;
import com.builtbroken.mc.testing.harness.thrift.Vec3d;
import com.builtbroken.mc.testing.harness.thrift.WindowFocusState;
import com.builtbroken.mc.testing.harness.thrift.WorldReference;
import com.builtbroken.mc.testing.harness.thrift.WorldSnapshot;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Set;

/**
 * Implementation of the {@link HarnessService} Thrift API. Each call is checked
 * against the {@link EndpointRegistry} first, so a call that cannot work in the
 * current environment is refused with {@link EndpointUnavailable}.
 */
@SuppressWarnings("PMD.DataflowAnomalyAnalysis") // Reports the final locals used to validate requests
public class HarnessServiceHandler implements HarnessService.Iface
{
	/** Phase reported before the harness has recorded any. */
	static final String UNKNOWN_PHASE = "UNKNOWN";
	/** Largest horizontal coordinate Minecraft allows for an entity. */
	private static final double MAX_HORIZONTAL_COORDINATE = 30_000_000;
	private static final int MAX_TURN_TICKS = 200;
	private static final double MAX_PITCH = 90;
	private static final int MAX_SCAN_BLOCKS = 32_768;
	private static final double MAX_TRACE_DISTANCE = 128;

	private final GameLoadState loadState;
	private final GamePhaseTracker phaseTracker;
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
	public boolean isReady() throws EndpointUnavailable
	{
		registry.require(EndpointRegistry.IS_READY, probe.activeEnvironments());
		return loadState.isFullyLoaded();
	}

	@Override
	public GameStatus getStatus() throws EndpointUnavailable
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
	}

	@Override
	public WorldSnapshot getCurrentPlayerWorld() throws EndpointUnavailable
	{
		registry.require(EndpointRegistry.GET_CURRENT_PLAYER_WORLD, probe.activeEnvironments());
		return probe.currentPlayerWorld();
	}

	@Override
	public WorldSnapshot getWorldInfo(String dimensionId) throws EndpointUnavailable
	{
		registry.require(EndpointRegistry.GET_WORLD_INFO, probe.activeEnvironments());
		return probe.worldInfo(dimensionId);
	}

	@Override
	public List<WorldReference> getWorlds() throws EndpointUnavailable
	{
		registry.require(EndpointRegistry.GET_WORLDS, probe.activeEnvironments());
		return probe.worlds();
	}

	@Override
	public boolean setGameRule(String dimensionId, String ruleName, String value) throws EndpointUnavailable
	{
		registry.require(EndpointRegistry.SET_GAME_RULE, probe.activeEnvironments());
		return probe.setGameRule(dimensionId, ruleName, value);
	}

	@Override
	public EntityInfo getEntity(String entity) throws EndpointUnavailable, InvalidWorldRequest
	{
		return probe.entity(requireTarget(EndpointRegistry.GET_ENTITY, entity));
	}

	@Override
	public PlayerInfo getPlayer(String player) throws EndpointUnavailable, InvalidWorldRequest
	{
		return probe.player(requireTarget(EndpointRegistry.GET_PLAYER, player));
	}

	@Override
	public PlayerInfo teleportPlayer(Vec3d position, String player) throws EndpointUnavailable, InvalidWorldRequest
	{
		final String target = requireTarget(EndpointRegistry.TELEPORT_PLAYER, player);
		if (position == null || !isInWorld(position))
		{
			throw new InvalidWorldRequest("The position must be finite and within " + MAX_HORIZONTAL_COORDINATE
					+ " blocks of the origin horizontally");
		}
		return probe.teleportPlayer(position, target);
	}

	@Override
	public PlayerAim getPlayerAim(String player) throws EndpointUnavailable, InvalidWorldRequest
	{
		return probe.playerAim(requireTarget(EndpointRegistry.GET_PLAYER_AIM, player));
	}

	@Override
	public PlayerAim setPlayerAim(AimRequest request) throws EndpointUnavailable, InvalidWorldRequest
	{
		final String player = requireTarget(EndpointRegistry.SET_PLAYER_AIM,
				request == null ? null : request.getPlayer());
		if (request == null || !Double.isFinite(request.getYaw()) || !(Math.abs(request.getPitch()) <= MAX_PITCH))
		{
			throw new InvalidWorldRequest("Yaw must be finite and pitch between -90 and 90");
		}
		final AimAngles angles = new AimAngles(request.getYaw(), request.getPitch());
		return probe.turnPlayer(eye -> angles, requireTurnTicks(request.getDurationTicks()), player);
	}

	@Override
	public PlayerAim aimAt(AimAtRequest request) throws EndpointUnavailable, InvalidWorldRequest
	{
		final String player = requireTarget(EndpointRegistry.AIM_AT, request == null ? null : request.getPlayer());
		if (request == null || request.getTarget() == null || !isInWorld(request.getTarget()))
		{
			throw new InvalidWorldRequest("The target must be finite and within " + MAX_HORIZONTAL_COORDINATE
					+ " blocks of the origin horizontally");
		}
		final Vec3d target = request.getTarget();
		return probe.turnPlayer(eye -> AimAngles.towards(eye, target), requireTurnTicks(request.getDurationTicks()),
				player);
	}

	@Override
	public BlockInfo getBlock(BlockQuery query) throws EndpointUnavailable, InvalidWorldRequest
	{
		if (query == null)
		{
			throw new InvalidWorldRequest("A query is required");
		}
		final WorldTarget target = requireWorld(EndpointRegistry.GET_BLOCK, query.getPlayer(), query.getDimensionId());
		requireBlockPosition(query.getPosition());
		return probe.block(query.getPosition(), target);
	}

	@Override
	public BlockScanResult scanBlocks(BlockScanRequest request) throws EndpointUnavailable, InvalidWorldRequest
	{
		if (request == null)
		{
			throw new InvalidWorldRequest("A request is required");
		}
		final WorldTarget target = requireWorld(EndpointRegistry.SCAN_BLOCKS, request.getPlayer(),
				request.getDimensionId());
		requireBlockPosition(request.getStart());
		requireBlockPosition(request.getEnd());
		requireScanSize(request.getStart(), request.getEnd());
		if (request.isSetMaxResults() && (request.getMaxResults() < 1 || request.getMaxResults() > MAX_SCAN_BLOCKS))
		{
			throw new InvalidWorldRequest("maxResults must be between 1 and " + MAX_SCAN_BLOCKS);
		}
		return probe.scanBlocks(request, target);
	}

	@Override
	public RaytraceResult raytrace(RaytraceRequest request) throws EndpointUnavailable, InvalidWorldRequest
	{
		final String player = requireTarget(EndpointRegistry.RAYTRACE, request == null ? null : request.getPlayer());
		if (request == null)
		{
			throw new InvalidWorldRequest("A request is required");
		}
		if (request.isSetYaw() && !Double.isFinite(request.getYaw())
				|| request.isSetPitch() && !(Math.abs(request.getPitch()) <= MAX_PITCH))
		{
			throw new InvalidWorldRequest("Yaw must be finite and pitch between -90 and 90");
		}
		if (request.isSetDistance() && !(request.getDistance() > 0 && request.getDistance() <= MAX_TRACE_DISTANCE))
		{
			throw new InvalidWorldRequest("distance must be above 0 and at most " + MAX_TRACE_DISTANCE);
		}
		return probe.raytrace(request, player);
	}

	private static void requireScanSize(BlockPosition start, BlockPosition end) throws InvalidWorldRequest
	{
		// Each side is checked first, so that the product cannot overflow
		final long width = Math.abs((long) start.getX() - end.getX()) + 1;
		final long height = Math.abs((long) start.getY() - end.getY()) + 1;
		final long depth = Math.abs((long) start.getZ() - end.getZ()) + 1;
		if (width > MAX_SCAN_BLOCKS || height > MAX_SCAN_BLOCKS || depth > MAX_SCAN_BLOCKS
				|| width * height > MAX_SCAN_BLOCKS || width * height * depth > MAX_SCAN_BLOCKS)
		{
			throw new InvalidWorldRequest("A scan can cover at most " + MAX_SCAN_BLOCKS + " positions");
		}
	}

	private WorldTarget requireWorld(String endpoint, String player, String dimensionId)
			throws EndpointUnavailable, InvalidWorldRequest
	{
		if (isBlank(dimensionId))
		{
			return new WorldTarget(requireTarget(endpoint, player), null);
		}
		if (!isBlank(player))
		{
			throw new InvalidWorldRequest("Give a player or a dimensionId, not both");
		}
		return new WorldTarget(null, requireTarget(endpoint, dimensionId));
	}

	private static void requireBlockPosition(BlockPosition position) throws InvalidWorldRequest
	{
		if (position == null || Math.abs((double) position.getX()) > MAX_HORIZONTAL_COORDINATE
				|| Math.abs((double) position.getZ()) > MAX_HORIZONTAL_COORDINATE)
		{
			throw new InvalidWorldRequest("A block position within " + MAX_HORIZONTAL_COORDINATE
					+ " blocks of the origin horizontally is required");
		}
	}

	private static int requireTurnTicks(int durationTicks) throws InvalidWorldRequest
	{
		if (durationTicks < 0 || durationTicks > MAX_TURN_TICKS)
		{
			throw new InvalidWorldRequest("durationTicks must be between 0 and " + MAX_TURN_TICKS);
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
	private String requireTarget(String endpoint, String target) throws EndpointUnavailable
	{
		final Set<HarnessEnvironment> active = probe.activeEnvironments();
		registry.require(endpoint, active);
		if (isBlank(target))
		{
			if (!active.contains(HarnessEnvironment.CLIENT))
			{
				throw new EndpointUnavailable(endpoint,
						"Without a player or entity " + endpoint + " reads the local player, which needs a CLIENT");
			}
			return null;
		}
		if (!active.contains(HarnessEnvironment.LAN_SERVER) && !active.contains(HarnessEnvironment.DEDICATED_SERVER))
		{
			throw new EndpointUnavailable(endpoint,
					"A named player, entity or dimension is read from the server, which needs a LAN_SERVER or DEDICATED_SERVER");
		}
		return target.trim();
	}

	private static boolean isBlank(String value)
	{
		return value == null || value.trim().isEmpty();
	}

	@Override
	public ScreenInfo getScreen() throws EndpointUnavailable
	{
		registry.require(EndpointRegistry.GET_SCREEN, probe.activeEnvironments());
		return new ScreenInfo().setScreen(probe.currentScreen()).setElements(probe.currentScreenUIItems());
	}

	@Override
	public ContainerSlots getContainerSlots() throws EndpointUnavailable, InvalidContainerRequest
	{
		registry.require(EndpointRegistry.GET_CONTAINER_SLOTS, probe.activeEnvironments());
		return probe.currentContainerSlots();
	}

	@Override
	public MousePosition getMousePosition() throws EndpointUnavailable
	{
		registry.require(EndpointRegistry.GET_MOUSE_POSITION, probe.activeEnvironments());
		return probe.currentMousePosition();
	}

	@Override
	public void setMousePosition(double x, double y) throws EndpointUnavailable
	{
		registry.require(EndpointRegistry.SET_MOUSE_POSITION, probe.activeEnvironments());
		probe.setMousePosition(x, y);
	}

	@Override
	public void scrollMouseWheel(double horizontal, double vertical) throws EndpointUnavailable, InvalidMouseScroll
	{
		registry.require(EndpointRegistry.SCROLL_MOUSE_WHEEL, probe.activeEnvironments());
		if (!Double.isFinite(horizontal) || !Double.isFinite(vertical))
		{
			throw invalidMouseScroll(horizontal, vertical);
		}
		probe.scrollMouseWheel(horizontal, vertical);
	}

	@Override
	public MouseButtonResult sendMouseButtonEvent(int button, MouseButtonAction action, MousePosition expectedPosition)
			throws EndpointUnavailable, MousePositionMismatch, InvalidMouseButton
	{
		registry.require(EndpointRegistry.SEND_MOUSE_BUTTON_EVENT, probe.activeEnvironments());
		try
		{
			return probe.sendMouseButtonEvent(button, action, expectedPosition);
		} catch (IllegalArgumentException e)
		{
			throw invalidMouseButton(button, e);
		}
	}

	@Override
	public MouseButtonResult clickMouseButton(int button, MousePosition expectedPosition)
			throws EndpointUnavailable, MousePositionMismatch, InvalidMouseButton
	{
		registry.require(EndpointRegistry.CLICK_MOUSE_BUTTON, probe.activeEnvironments());
		try
		{
			return probe.clickMouseButton(button, expectedPosition);
		} catch (IllegalArgumentException e)
		{
			throw invalidMouseButton(button, e);
		}
	}

	@Override
	public void sendKeyEvent(int key, KeyAction action, int modifiers) throws EndpointUnavailable, InvalidKeyboardInput
	{
		registry.require(EndpointRegistry.SEND_KEY_EVENT, probe.activeEnvironments());
		try
		{
			probe.sendKeyEvent(key, action, modifiers);
		} catch (IllegalArgumentException e)
		{
			throw invalidKeyboardInput(e);
		}
	}

	@Override
	public void clickKey(int key, int modifiers) throws EndpointUnavailable, InvalidKeyboardInput
	{
		registry.require(EndpointRegistry.CLICK_KEY, probe.activeEnvironments());
		try
		{
			probe.clickKey(key, modifiers);
		} catch (IllegalArgumentException e)
		{
			throw invalidKeyboardInput(e);
		}
	}

	@Override
	public void typeText(String text) throws EndpointUnavailable, InvalidKeyboardInput
	{
		registry.require(EndpointRegistry.TYPE_TEXT, probe.activeEnvironments());
		try
		{
			probe.typeText(text);
		} catch (IllegalArgumentException e)
		{
			throw invalidKeyboardInput(e);
		}
	}

	@Override
	public WindowFocusState getWindowFocus() throws EndpointUnavailable
	{
		registry.require(EndpointRegistry.GET_WINDOW_FOCUS, probe.activeEnvironments());
		return probe.windowFocus();
	}

	@Override
	public WindowFocusState setWindowFocus(boolean focused) throws EndpointUnavailable
	{
		registry.require(EndpointRegistry.SET_WINDOW_FOCUS, probe.activeEnvironments());
		return probe.setWindowFocus(focused);
	}

	@Override
	public WindowFocusState clearWindowFocus() throws EndpointUnavailable
	{
		registry.require(EndpointRegistry.CLEAR_WINDOW_FOCUS, probe.activeEnvironments());
		return probe.clearWindowFocus();
	}

	private static InvalidMouseButton invalidMouseButton(int button, IllegalArgumentException cause)
	{
		final InvalidMouseButton invalidButton = new InvalidMouseButton().setButton(button)
				.setReason(cause.getMessage());
		invalidButton.initCause(cause);
		return invalidButton;
	}

	private static InvalidMouseScroll invalidMouseScroll(double horizontal, double vertical)
	{
		return new InvalidMouseScroll().setHorizontal(horizontal).setVertical(vertical)
				.setReason("Mouse scroll offsets must be finite");
	}

	private static InvalidKeyboardInput invalidKeyboardInput(IllegalArgumentException cause)
	{
		final InvalidKeyboardInput invalidInput = new InvalidKeyboardInput().setReason(cause.getMessage());
		invalidInput.initCause(cause);
		return invalidInput;
	}

	@Override
	public ByteBuffer takeScreenshot() throws EndpointUnavailable
	{
		registry.require(EndpointRegistry.TAKE_SCREENSHOT, probe.activeEnvironments());
		return ByteBuffer.wrap(probe.takeScreenshot());
	}

	@Override
	public ByteBuffer takeScreenshotRegion(int startX, int startY, int endX, int endY)
			throws EndpointUnavailable, InvalidScreenshotRegion
	{
		registry.require(EndpointRegistry.TAKE_SCREENSHOT_REGION, probe.activeEnvironments());
		if (startX < 0 || startY < 0 || endX <= startX || endY <= startY)
		{
			throw invalidScreenshotRegion("Coordinates must define a non-empty rectangle with non-negative origin");
		}
		try
		{
			return ByteBuffer.wrap(probe.takeScreenshotRegion(startX, startY, endX, endY));
		} catch (IllegalArgumentException e)
		{
			final InvalidScreenshotRegion invalidRegion = invalidScreenshotRegion(e.getMessage());
			invalidRegion.initCause(e);
			throw invalidRegion;
		}
	}

	private static InvalidScreenshotRegion invalidScreenshotRegion(String reason)
	{
		return new InvalidScreenshotRegion().setReason(reason);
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
