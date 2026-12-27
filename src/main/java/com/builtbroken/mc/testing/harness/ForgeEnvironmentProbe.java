package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModLoader;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.progress.StartupMessageManager;
import net.minecraftforge.fml.server.ServerModLoader;
import org.apache.commons.lang3.tuple.Pair;

/**
 * {@link EnvironmentProbe} backed by the running Forge and Minecraft instance.
 */
public class ForgeEnvironmentProbe implements EnvironmentProbe
{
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
