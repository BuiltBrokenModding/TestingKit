package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.KeyAction;
import com.builtbroken.mc.testing.harness.thrift.MouseButtonAction;
import com.builtbroken.mc.testing.harness.thrift.MouseButtonResult;
import com.builtbroken.mc.testing.harness.thrift.MousePosition;
import com.builtbroken.mc.testing.harness.thrift.MousePositionMismatch;
import com.builtbroken.mc.testing.harness.thrift.ScreenElement;
import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import com.builtbroken.mc.testing.harness.thrift.WindowFocusState;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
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
