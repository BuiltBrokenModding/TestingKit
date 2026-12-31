package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.BlockInfo;
import com.builtbroken.mc.testing.harness.thrift.BlockPosition;
import com.builtbroken.mc.testing.harness.thrift.BlockScanRequest;
import com.builtbroken.mc.testing.harness.thrift.BlockScanResult;
import com.builtbroken.mc.testing.harness.thrift.ContainerSlots;
import com.builtbroken.mc.testing.harness.thrift.EntityInfo;
import com.builtbroken.mc.testing.harness.thrift.InvalidContainerRequest;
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
import com.builtbroken.mc.testing.harness.thrift.ScreenElement;
import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import com.builtbroken.mc.testing.harness.thrift.Vec3d;
import com.builtbroken.mc.testing.harness.thrift.WindowFocusState;
import com.builtbroken.mc.testing.harness.thrift.WorldReference;
import com.builtbroken.mc.testing.harness.thrift.WorldSnapshot;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.dimension.DimensionType;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModLoader;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.progress.StartupMessageManager;
import net.minecraftforge.fml.server.ServerModLoader;
import net.minecraftforge.fml.server.ServerLifecycleHooks;
import org.apache.commons.lang3.tuple.Pair;

/**
 * {@link EnvironmentProbe} backed by the running Forge and Minecraft instance.
 */
@SuppressWarnings("PMD.CloseResource") // Minecraft and Forge own the server and its worlds.
public class ForgeEnvironmentProbe implements EnvironmentProbe
{
	private static final int SERVER_THREAD_TIMEOUT_SECONDS = 10;
	private static final String NO_ONLINE_PLAYER = "No online player matches ";
	/**
	 * A dedicated server is only {@code DEDICATED_SERVER}. A client is always
	 * {@code CLIENT}, and also {@code LAN_SERVER} while it hosts an integrated
	 * server.
	 */
	@Override
	public Set<HarnessEnvironment> activeEnvironments()
	{
		if (FMLEnvironment.dist != Dist.CLIENT)
		{
			return EnumSet.of(HarnessEnvironment.DEDICATED_SERVER);
		}
		final Set<HarnessEnvironment> active = EnumSet.of(HarnessEnvironment.CLIENT);
		if (DistExecutor.runForDist(() -> () -> ClientLoadCheck.isIntegratedServerRunning(), () -> () -> false))
		{
			active.add(HarnessEnvironment.LAN_SERVER);
		}
		return active;
	}

	@Override
	public WorldSnapshot currentPlayerWorld()
	{
		return DistExecutor.runForDist(() -> () -> ClientLoadCheck.currentPlayerWorld(),
				() -> () -> WorldSnapshotFactory.unloaded(null));
	}

	@Override
	public WorldSnapshot worldInfo(String dimensionId)
	{
		final MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
		if (server == null)
		{
			return WorldSnapshotFactory.unloaded(dimensionId);
		}
		return callOnServerThread(server, () -> worldInfo(server, dimensionId));
	}

	private static WorldSnapshot worldInfo(MinecraftServer server, String dimensionId)
	{
		for (ServerWorld world : server.getWorlds())
		{
			if (dimensionId != null && dimensionId.equals(WorldSnapshotFactory.dimensionId(world)))
			{
				return WorldSnapshotFactory.fromWorld(world);
			}
		}
		return WorldSnapshotFactory.unloaded(dimensionId);
	}

	@Override
	public boolean setGameRule(String dimensionId, String ruleName, String value)
	{
		final MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
		if (server == null)
		{
			return false;
		}
		return callOnServerThread(server, () -> setGameRule(server, dimensionId, ruleName, value));
	}

	private static boolean setGameRule(MinecraftServer server, String dimensionId, String ruleName, String value)
	{
		if (dimensionId == null)
		{
			return false;
		}
		for (ServerWorld world : server.getWorlds())
		{
			if (dimensionId.equals(WorldSnapshotFactory.dimensionId(world)))
			{
				return GameRuleUpdater.set(world.getGameRules(), ruleName, value);
			}
		}
		return false;
	}

	@Override
	public List<WorldReference> worlds()
	{
		final MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
		if (server == null)
		{
			return Collections.emptyList();
		}
		return callOnServerThread(server, () -> worlds(server));
	}

	private static List<WorldReference> worlds(MinecraftServer server)
	{
		final Map<String, Boolean> dimensions = new TreeMap<>();
		for (DimensionType dimensionType : DimensionType.getAll())
		{
			final String dimensionId = WorldSnapshotFactory.dimensionId(dimensionType);
			if (dimensionId != null)
			{
				dimensions.put(dimensionId, false);
			}
		}
		for (ServerWorld world : server.getWorlds())
		{
			final String dimensionId = WorldSnapshotFactory.dimensionId(world);
			if (dimensionId != null)
			{
				dimensions.put(dimensionId, true);
			}
		}
		final List<WorldReference> worlds = new ArrayList<>();
		for (Map.Entry<String, Boolean> dimension : dimensions.entrySet())
		{
			worlds.add(new WorldReference().setDimensionId(dimension.getKey()).setLoaded(dimension.getValue()));
		}
		return worlds;
	}

	@Override
	public EntityInfo entity(String entity) throws InvalidWorldRequest
	{
		if (entity == null)
		{
			return requireLocalPlayer(
					DistExecutor.runForDist(() -> () -> ClientEntityAccess.localEntity(), () -> () -> null));
		}
		return requireFound(onServer(server -> ServerEntityAccess.entity(server, entity)),
				"No loaded entity or online player matches " + entity);
	}

	@Override
	public PlayerInfo player(String player) throws InvalidWorldRequest
	{
		if (player == null)
		{
			return localPlayer();
		}
		return requireFound(onServer(server -> ServerEntityAccess.player(server, player)), NO_ONLINE_PLAYER + player);
	}

	@Override
	public PlayerInfo teleportPlayer(Vec3d position, String player) throws InvalidWorldRequest
	{
		final String target = player == null ? localPlayer().getEntity().getUuid() : player;
		final PlayerInfo moved = requireFound(onServer(server -> ServerEntityAccess.teleport(server, position, target)),
				NO_ONLINE_PLAYER + target);
		if (player == null && FMLEnvironment.dist == Dist.CLIENT)
		{
			ClientEntityAccess.awaitArrival(position);
		}
		return moved;
	}

	@Override
	public PlayerAim playerAim(String player) throws InvalidWorldRequest
	{
		if (player == null)
		{
			return requireLocalPlayer(
					DistExecutor.runForDist(() -> () -> ClientEntityAccess.localAim(), () -> () -> null));
		}
		return requireFound(onServer(server -> ServerEntityAccess.aim(server, player)), NO_ONLINE_PLAYER + player);
	}

	@Override
	public PlayerAim turnPlayer(Function<Vec3d, AimAngles> target, int durationTicks, String player)
			throws InvalidWorldRequest
	{
		final CompletableFuture<PlayerAim> turn;
		if (player == null)
		{
			turn = requireLocalPlayer(
					DistExecutor.runForDist(() -> () -> ClientAimAccess.turn(target, durationTicks), () -> () -> null));
		} else
		{
			turn = requireFound(onServer(server -> ServerAimAccess.turn(server, player, target, durationTicks)),
					NO_ONLINE_PLAYER + player);
		}
		return AimController.await(turn, durationTicks);
	}

	@Override
	public BlockInfo block(BlockPosition position, WorldTarget target) throws InvalidWorldRequest
	{
		return readWorld(target, world -> BlockInspector.describe(world, toBlockPos(position)));
	}

	@Override
	public BlockScanResult scanBlocks(BlockScanRequest request, WorldTarget target) throws InvalidWorldRequest
	{
		return readWorld(target, world -> BlockScanner.scan(world, request));
	}

	@Override
	public RaytraceResult raytrace(RaytraceRequest request, String player) throws InvalidWorldRequest
	{
		if (player == null)
		{
			return requireLocalPlayer(
					DistExecutor.runForDist(() -> () -> ClientEntityAccess.raytrace(request), () -> () -> null));
		}
		return requireFound(onServer(server -> ServerEntityAccess.raytrace(server, player, request)),
				NO_ONLINE_PLAYER + player);
	}

	private static BlockPos toBlockPos(BlockPosition position)
	{
		return new BlockPos(position.getX(), position.getY(), position.getZ());
	}

	private static <T> T readWorld(WorldTarget target, Function<World, T> read) throws InvalidWorldRequest
	{
		if (target.getPlayer() == null && target.getDimensionId() == null)
		{
			return requireLocalPlayer(
					DistExecutor.runForDist(() -> () -> ClientEntityAccess.readWorld(read), () -> () -> null));
		}
		return requireFound(onServer(server -> ServerEntityAccess.readWorld(server, target, read)),
				target.getPlayer() == null
						? "No loaded dimension matches " + target.getDimensionId()
						: NO_ONLINE_PLAYER + target.getPlayer());
	}

	private static PlayerInfo localPlayer() throws InvalidWorldRequest
	{
		return requireLocalPlayer(
				DistExecutor.runForDist(() -> () -> ClientEntityAccess.localPlayer(), () -> () -> null));
	}

	private static <T> T requireLocalPlayer(T player) throws InvalidWorldRequest
	{
		return requireFound(player, "There is no local player because no world is loaded");
	}

	private static <T> T requireFound(T result, String reason) throws InvalidWorldRequest
	{
		if (result == null)
		{
			throw new InvalidWorldRequest(reason);
		}
		return result;
	}

	private static <T> T onServer(Function<MinecraftServer, T> operation) throws InvalidWorldRequest
	{
		final MinecraftServer server = requireFound(ServerLifecycleHooks.getCurrentServer(), "No server is running");
		return callOnServerThread(server, () -> operation.apply(server));
	}

	private static <T> T callOnServerThread(MinecraftServer server, Supplier<T> operation)
	{
		if (server.isOnExecutionThread())
		{
			return operation.get();
		}
		final FutureTask<T> task = new FutureTask<>(operation::get);
		server.execute(task);
		try
		{
			return task.get(SERVER_THREAD_TIMEOUT_SECONDS, TimeUnit.SECONDS);
		} catch (InterruptedException e)
		{
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Interrupted while waiting for the Minecraft server thread", e);
		} catch (ExecutionException e)
		{
			final Throwable cause = e.getCause();
			if (cause instanceof RuntimeException)
			{
				throw (RuntimeException) cause;
			}
			if (cause instanceof Error)
			{
				throw (Error) cause;
			}
			throw new IllegalStateException("Unable to run the request on the Minecraft server thread", e);
		} catch (TimeoutException e)
		{
			throw new IllegalStateException("Timed out waiting for the Minecraft server thread", e);
		}
	}

	@Override
	public String side()
	{
		return FMLEnvironment.dist == Dist.CLIENT ? "CLIENT" : "DEDICATED_SERVER";
	}

	@Override
	public String currentScreen()
	{
		return DistExecutor.runForDist(() -> () -> ClientLoadCheck.currentScreenName(), () -> () -> "");
	}

	@Override
	public List<ScreenElement> currentScreenUIItems()
	{
		return DistExecutor.runForDist(() -> () -> ClientLoadCheck.currentScreenUIItems(),
				() -> () -> Collections.emptyList());
	}

	@Override
	public ContainerSlots currentContainerSlots() throws InvalidContainerRequest
	{
		final Optional<ContainerSlots> slots = DistExecutor
				.runForDist(() -> () -> ClientContainerSlotCheck.currentContainerSlots(), () -> () -> Optional.empty());
		if (!slots.isPresent())
		{
			throw new InvalidContainerRequest("No active client container screen is available");
		}
		return slots.get();
	}

	@Override
	public MousePosition currentMousePosition()
	{
		return DistExecutor.runForDist(() -> () -> ClientMouseCheck.currentPosition(),
				() -> () -> new MousePosition().setX(0).setY(0));
	}

	@Override
	public void setMousePosition(double x, double y)
	{
		DistExecutor.runForDist(() -> () ->
		{
			ClientMouseCheck.setPosition(x, y);
			return null;
		}, () -> () -> null);
	}

	@Override
	public void scrollMouseWheel(double horizontal, double vertical)
	{
		if (FMLEnvironment.dist == Dist.CLIENT)
		{
			ClientMouseCheck.scroll(horizontal, vertical);
		}
	}

	@Override
	public MouseButtonResult sendMouseButtonEvent(int button, MouseButtonAction action, MousePosition expected)
			throws MousePositionMismatch
	{
		if (FMLEnvironment.dist != Dist.CLIENT)
		{
			return EnvironmentProbe.super.sendMouseButtonEvent(button, action, expected);
		}
		return ClientMouseCheck.sendButton(button, action, expected);
	}

	@Override
	public MouseButtonResult clickMouseButton(int button, MousePosition expected) throws MousePositionMismatch
	{
		if (FMLEnvironment.dist != Dist.CLIENT)
		{
			return EnvironmentProbe.super.clickMouseButton(button, expected);
		}
		return ClientMouseCheck.click(button, expected);
	}

	@Override
	public void sendKeyEvent(int key, KeyAction action, int modifiers)
	{
		if (FMLEnvironment.dist == Dist.CLIENT)
		{
			ClientKeyboardCheck.sendKey(key, action, modifiers);
		}
	}

	@Override
	public void clickKey(int key, int modifiers)
	{
		if (FMLEnvironment.dist == Dist.CLIENT)
		{
			ClientKeyboardCheck.click(key, modifiers);
		}
	}

	@Override
	public void typeText(String text)
	{
		if (FMLEnvironment.dist == Dist.CLIENT)
		{
			ClientKeyboardCheck.type(text);
		}
	}

	@Override
	public WindowFocusState windowFocus()
	{
		return DistExecutor.runForDist(() -> () -> ClientWindowFocus.state(), () -> () -> new WindowFocusState());
	}

	@Override
	public WindowFocusState setWindowFocus(boolean focused)
	{
		return DistExecutor.runForDist(() -> () -> ClientWindowFocus.set(focused), () -> () -> new WindowFocusState());
	}

	@Override
	public WindowFocusState clearWindowFocus()
	{
		return DistExecutor.runForDist(() -> () -> ClientWindowFocus.clear(), () -> () -> new WindowFocusState());
	}

	@Override
	public byte[] takeScreenshot()
	{
		return DistExecutor.runForDist(() -> () -> ClientScreenshotCheck.capture(), () -> () -> new byte[0]);
	}

	@Override
	public byte[] takeScreenshotRegion(int startX, int startY, int endX, int endY)
	{
		return DistExecutor.runForDist(() -> () -> ClientScreenshotCheck.captureRegion(startX, startY, endX, endY),
				() -> () -> new byte[0]);
	}

	@Override
	public boolean loadingFailed()
	{
		return DistExecutor.runForDist(() -> () -> ClientLoadCheck.hasLoadingErrors(),
				() -> () -> ServerModLoader.hasErrors());
	}

	@Override
	public int loadingWarnings()
	{
		return ModLoader.get().getWarnings().size();
	}

	/**
	 * Forge records these before any mod code runs. Its tracker reports each
	 * message's age, so they are returned oldest (largest age) first.
	 */
	@Override
	public List<StartupMessage> startupMessages()
	{
		final List<StartupMessage> messages = new ArrayList<>();
		for (Pair<Integer, StartupMessageManager.Message> entry : StartupMessageManager.getMessages())
		{
			messages.add(new StartupMessage(entry.getRight().getText(), entry.getLeft()));
		}
		messages.sort(Comparator.comparingLong(StartupMessage::getAgeMillis).reversed());
		return messages;
	}
}
