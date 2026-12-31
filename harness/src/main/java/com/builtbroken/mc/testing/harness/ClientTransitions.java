package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.InputResult;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.DownloadTerrainScreen;

/**
 * Waits for the client's screen or world to change, looked at once per client
 * tick. Must only be referenced on the physical client.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
// Minecraft is a process-wide client singleton; the screen is read before and
// after the wait
@SuppressWarnings(
{"PMD.CloseResource", "PMD.DataflowAnomalyAnalysis"})
final class ClientTransitions
{
	static CompletableFuture<InputResult> screen(String screen, long timeoutMillis)
	{
		final String awaited = screen == null ? "" : screen;
		return await(() -> awaited.equals(ClientLoadCheck.currentScreenName()), timeoutMillis,
				"the screen " + (awaited.isEmpty() ? "was not closed" : awaited + " did not open"));
	}

	static CompletableFuture<InputResult> world(boolean loaded, long timeoutMillis)
	{
		return loaded
				? await(ClientTransitions::inWorld, timeoutMillis, "no world was loaded")
				: await(() -> Minecraft.getInstance().world == null, timeoutMillis, "the world was not unloaded");
	}

	/** A player exists before the terrain around it has arrived. */
	private static boolean inWorld()
	{
		final Minecraft minecraft = Minecraft.getInstance();
		return minecraft.world != null && minecraft.player != null
				&& !(minecraft.currentScreen instanceof DownloadTerrainScreen);
	}

	private static CompletableFuture<InputResult> await(BooleanSupplier condition, long timeoutMillis, String failure)
	{
		final String before = ClientLoadCheck.currentScreenName();
		return ClientTickWaits.CONDITIONS.await(condition, TimeUnit.MILLISECONDS.toNanos(timeoutMillis),
				() -> HarnessErrors.refusal(harnessConstants.ERROR_OPERATION_TIMEOUT,
						failure + " within " + timeoutMillis + " ms", "screen", ClientLoadCheck.currentScreenName()))
				.thenApply(done -> new InputResult(before, ClientLoadCheck.currentScreenName()));
	}
}
