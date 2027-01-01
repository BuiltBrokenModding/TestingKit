package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.BlockInfo;
import com.builtbroken.mc.testing.harness.thrift.BlockPosition;
import com.builtbroken.mc.testing.harness.thrift.BlockScanRequest;
import com.builtbroken.mc.testing.harness.thrift.BlockScanResult;
import com.builtbroken.mc.testing.harness.thrift.BlockTypeInfo;
import com.builtbroken.mc.testing.harness.thrift.EntityScanRequest;
import com.builtbroken.mc.testing.harness.thrift.EntityScanResult;
import com.builtbroken.mc.testing.harness.thrift.ContainerSlots;
import com.builtbroken.mc.testing.harness.thrift.CreativeTabsInfo;
import com.builtbroken.mc.testing.harness.thrift.EntityInfo;
import com.builtbroken.mc.testing.harness.thrift.EntityTypeInfo;
import com.builtbroken.mc.testing.harness.thrift.GameRuleResult;
import com.builtbroken.mc.testing.harness.thrift.Item;
import com.builtbroken.mc.testing.harness.thrift.ItemStack;
import com.builtbroken.mc.testing.harness.thrift.InputResult;
import com.builtbroken.mc.testing.harness.thrift.KeyAction;
import com.builtbroken.mc.testing.harness.thrift.MouseButtonAction;
import com.builtbroken.mc.testing.harness.thrift.MouseButtonResult;
import com.builtbroken.mc.testing.harness.thrift.MousePosition;
import com.builtbroken.mc.testing.harness.thrift.PlayerAim;
import com.builtbroken.mc.testing.harness.thrift.PlayerInfo;
import com.builtbroken.mc.testing.harness.thrift.RaytraceRequest;
import com.builtbroken.mc.testing.harness.thrift.RaytraceResult;
import com.builtbroken.mc.testing.harness.thrift.ScreenElement;
import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import com.builtbroken.mc.testing.harness.thrift.TileEntityInfo;
import com.builtbroken.mc.testing.harness.thrift.Vec3d;
import com.builtbroken.mc.testing.harness.thrift.WindowFocusState;
import com.builtbroken.mc.testing.harness.thrift.WorldReference;
import com.builtbroken.mc.testing.harness.thrift.WorldSnapshot;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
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
import java.util.concurrent.FutureTask;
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
	public CompletableFuture<GameRuleResult> setGameRule(String dimensionId, String ruleName, String value)
	{
		final MinecraftServer server = currentServer();
		return GameThreadTasks.submit(server, () -> setGameRule(server, dimensionId, ruleName, value));
	}

	private static GameRuleResult setGameRule(MinecraftServer server, String dimensionId, String ruleName, String value)
	{
		if (dimensionId == null)
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_REQUEST_INVALID, "A dimensionId is required");
		}
		for (ServerWorld world : server.getWorlds())
		{
			if (dimensionId.equals(WorldSnapshotFactory.dimensionId(world)))
			{
				return GameRuleUpdater.set(world.getGameRules(), ruleName, value);
			}
		}
		throw dimensionNotAvailable(dimensionId);
	}

	private static HarnessRefusal dimensionNotAvailable(String dimensionId)
	{
		for (DimensionType dimensionType : DimensionType.getAll())
		{
			if (dimensionId.equals(WorldSnapshotFactory.dimensionId(dimensionType)))
			{
				return HarnessErrors.refusal(harnessConstants.ERROR_DIMENSION_NOT_LOADED, dimensionId, "dimensionId",
						dimensionId);
			}
		}
		return HarnessErrors.refusal(harnessConstants.ERROR_DIMENSION_UNKNOWN, dimensionId, "dimensionId", dimensionId);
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
	public EntityInfo entity(String entity)
	{
		if (entity == null)
		{
			return requireLocalPlayer(
					DistExecutor.runForDist(() -> () -> ClientEntityAccess.localEntity(), () -> () -> null));
		}
		final EntityInfo found = onServer(server -> ServerEntityAccess.entity(server, entity));
		if (found == null)
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_ENTITY_NOT_FOUND, entity, "entity", entity);
		}
		return found;
	}

	@Override
	public PlayerInfo player(String player)
	{
		if (player == null)
		{
			return localPlayer();
		}
		return requirePlayer(onServer(server -> ServerEntityAccess.player(server, player)), player);
	}

	@Override
	@SuppressWarnings("PMD.DataflowAnomalyAnalysis") // Reports the final local the server task uses
	public CompletableFuture<PlayerInfo> teleportPlayer(Vec3d position, String player)
	{
		final String target = player == null ? localPlayer().getEntity().getUuid() : player;
		final MinecraftServer server = currentServer();
		return GameThreadTasks.submitAsync(server, () ->
		{
			final PlayerInfo moved = requirePlayer(ServerEntityAccess.teleport(server, position, target), target);
			if (player != null || FMLEnvironment.dist != Dist.CLIENT)
			{
				return CompletableFuture.completedFuture(moved);
			}
			return DistExecutor.runForDist(() -> () -> ClientEntityAccess.arrival(position),
					() -> () -> CompletableFuture.<Void>completedFuture(null)).thenApply(arrived -> moved);
		});
	}

	@Override
	public PlayerAim playerAim(String player)
	{
		if (player == null)
		{
			return requireLocalPlayer(
					DistExecutor.runForDist(() -> () -> ClientEntityAccess.localAim(), () -> () -> null));
		}
		return requirePlayer(onServer(server -> ServerEntityAccess.aim(server, player)), player);
	}

	@Override
	public CompletableFuture<PlayerAim> turnPlayer(Function<Vec3d, AimAngles> target, int durationTicks, String player)
	{
		if (player == null)
		{
			requireClient();
			return DistExecutor.runForDist(() -> () -> ClientAimAccess.turn(target, durationTicks), () -> () -> null);
		}
		final MinecraftServer server = currentServer();
		return GameThreadTasks.submitAsync(server,
				() -> requirePlayer(ServerAimAccess.turn(server, player, target, durationTicks), player));
	}

	@Override
	public BlockInfo block(BlockPosition position, WorldTarget target)
	{
		return readWorld(target, world ->
		{
			final BlockPos pos = toBlockPos(position);
			final BlockInfo info = BlockInspector.describe(world, pos);
			TileEntityInspector.addTileEntity(info, world, pos);
			return info;
		});
	}

	@Override
	public BlockTypeInfo blockInfo(String key)
	{
		return DistExecutor.runForDist(() -> () -> ClientEntityAccess.blockInfo(key),
				() -> () -> onServer(server -> new BlockTypeInfoInspector().lookup(key)));
	}

	@Override
	public List<BlockTypeInfo> registeredBlocks()
	{
		return DistExecutor.runForDist(() -> () -> ClientEntityAccess.registeredBlocks(),
				() -> () -> onServer(server -> new BlockCatalogInspector().all()));
	}

	@Override
	public EntityTypeInfo entityTypeInfo(String key)
	{
		return DistExecutor.runForDist(() -> () -> ClientEntityAccess.entityTypeInfo(key),
				() -> () -> onServer(server -> new EntityTypeInfoInspector().lookup(key)));
	}

	@Override
	public List<EntityTypeInfo> registeredEntityTypes()
	{
		return DistExecutor.runForDist(() -> () -> ClientEntityAccess.registeredEntityTypes(),
				() -> () -> onServer(server -> new EntityTypeCatalogInspector().all()));
	}

	@Override
	public TileEntityInfo tileEntity(BlockPosition position, WorldTarget target)
	{
		return readWorld(target, world -> TileEntityInspector.read(world, toBlockPos(position)));
	}

	@Override
	public ItemStack itemStack(int slot, String player)
	{
		if (player == null)
		{
			return requireLocalPlayer(
					DistExecutor.runForDist(() -> () -> ClientEntityAccess.itemStack(slot), () -> () -> null));
		}
		return requirePlayer(onServer(server -> ServerEntityAccess.itemStack(server, player, slot)), player);
	}

	@Override
	public Item itemInfo(String key)
	{
		return DistExecutor.runForDist(() -> () -> ClientEntityAccess.itemInfo(key),
				() -> () -> onServer(server -> new ItemInfoInspector().lookup(key)));
	}

	@Override
	public List<Item> registeredItems()
	{
		return DistExecutor.runForDist(() -> () -> ClientEntityAccess.registeredItems(),
				() -> () -> onServer(server -> new ItemCatalogInspector().all()));
	}

	@Override
	public BlockScanResult scanBlocks(BlockScanRequest request, WorldTarget target)
	{
		return readWorld(target, world -> BlockScanner.scan(world, request));
	}

	@Override
	public EntityScanResult scanEntities(EntityScanRequest request, WorldTarget target)
	{
		return readWorld(target, world -> EntityScanner.scan(world, request, EntityInfoFactory::fromEntity));
	}

	@Override
	public RaytraceResult raytrace(RaytraceRequest request, String player)
	{
		if (player == null)
		{
			return requireLocalPlayer(
					DistExecutor.runForDist(() -> () -> ClientEntityAccess.raytrace(request), () -> () -> null));
		}
		return requirePlayer(onServer(server -> ServerEntityAccess.raytrace(server, player, request)), player);
	}

	private static BlockPos toBlockPos(BlockPosition position)
	{
		return new BlockPos(position.getX(), position.getY(), position.getZ());
	}

	private static <T> T readWorld(WorldTarget target, Function<World, T> read)
	{
		if (target.getPlayer() == null && target.getDimensionId() == null)
		{
			return requireLocalPlayer(
					DistExecutor.runForDist(() -> () -> ClientEntityAccess.readWorld(read), () -> () -> null));
		}
		final T result = onServer(server -> ServerEntityAccess.readWorld(server, target, read));
		if (result != null)
		{
			return result;
		}
		if (target.getPlayer() == null)
		{
			throw dimensionNotAvailable(target.getDimensionId());
		}
		throw playerNotFound(target.getPlayer());
	}

	private static PlayerInfo localPlayer()
	{
		return requireLocalPlayer(
				DistExecutor.runForDist(() -> () -> ClientEntityAccess.localPlayer(), () -> () -> null));
	}

	private static <T> T requireLocalPlayer(T player)
	{
		if (player == null)
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_WORLD_NOT_LOADED, "There is no local player");
		}
		return player;
	}

	private static <T> T requirePlayer(T result, String player)
	{
		if (result == null)
		{
			throw playerNotFound(player);
		}
		return result;
	}

	private static HarnessRefusal playerNotFound(String player)
	{
		return HarnessErrors.refusal(harnessConstants.ERROR_PLAYER_NOT_FOUND, player, "player", player);
	}

	private static MinecraftServer currentServer()
	{
		final MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
		if (server == null)
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_SERVER_NOT_RUNNING);
		}
		return server;
	}

	private static <T> T onServer(Function<MinecraftServer, T> operation)
	{
		final MinecraftServer server = currentServer();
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
		return GameThreadTasks.await(task, SERVER_THREAD_TIMEOUT_SECONDS, "server");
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
	public CreativeTabsInfo currentCreativeTabs()
	{
		return DistExecutor.runForDist(() -> () -> ClientLoadCheck.currentCreativeTabs(), () -> () ->
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT);
		});
	}

	@Override
	public ContainerSlots currentContainerSlots()
	{
		final Optional<ContainerSlots> slots = DistExecutor
				.runForDist(() -> () -> ClientContainerSlotCheck.currentContainerSlots(), () -> () -> Optional.empty());
		if (!slots.isPresent())
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_SCREEN_NO_CONTAINER);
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
	public CompletableFuture<MousePosition> setMousePosition(double x, double y)
	{
		requireClient();
		return ClientMouseCheck.setPosition(x, y);
	}

	@Override
	public CompletableFuture<InputResult> scrollMouseWheel(double horizontal, double vertical)
	{
		requireClient();
		return ClientMouseCheck.scroll(horizontal, vertical);
	}

	@Override
	public CompletableFuture<MouseButtonResult> sendMouseButtonEvent(int button, MouseButtonAction action,
			MousePosition expected)
	{
		requireClient();
		return ClientMouseCheck.sendButton(button, action, expected);
	}

	@Override
	public CompletableFuture<MouseButtonResult> clickMouseButton(int button, MousePosition expected)
	{
		requireClient();
		return ClientMouseCheck.click(button, expected);
	}

	@Override
	public CompletableFuture<InputResult> sendKeyEvent(int key, KeyAction action, int modifiers)
	{
		requireClient();
		return ClientKeyboardCheck.sendKey(key, action, modifiers);
	}

	@Override
	public CompletableFuture<InputResult> clickKey(int key, int modifiers)
	{
		requireClient();
		return ClientKeyboardCheck.click(key, modifiers);
	}

	@Override
	public CompletableFuture<InputResult> typeText(String text)
	{
		requireClient();
		return ClientKeyboardCheck.type(text);
	}

	@Override
	public CompletableFuture<InputResult> awaitScreen(String screen, long timeoutMillis)
	{
		requireClient();
		return DistExecutor.runForDist(() -> () -> ClientTransitions.screen(screen, timeoutMillis), () -> () -> null);
	}

	@Override
	public CompletableFuture<InputResult> awaitWorld(boolean loaded, long timeoutMillis)
	{
		requireClient();
		return DistExecutor.runForDist(() -> () -> ClientTransitions.world(loaded, timeoutMillis), () -> () -> null);
	}

	private static void requireClient()
	{
		if (FMLEnvironment.dist != Dist.CLIENT)
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT);
		}
	}

	@Override
	public WindowFocusState windowFocus()
	{
		return DistExecutor.runForDist(() -> () -> ClientWindowFocus.state(), () -> () -> new WindowFocusState());
	}

	@Override
	public CompletableFuture<WindowFocusState> setWindowFocus(boolean focused)
	{
		requireClient();
		return DistExecutor.runForDist(() -> () -> ClientWindowFocus.set(focused), () -> () -> null);
	}

	@Override
	public CompletableFuture<WindowFocusState> clearWindowFocus()
	{
		requireClient();
		return DistExecutor.runForDist(() -> () -> ClientWindowFocus.clear(), () -> () -> null);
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
