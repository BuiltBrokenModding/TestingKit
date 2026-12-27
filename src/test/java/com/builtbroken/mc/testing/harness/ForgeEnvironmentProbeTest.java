package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.builtbroken.mc.testing.harness.thrift.StartupMessage;
import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.fml.loading.progress.StartupMessageManager;
import org.junit.jupiter.api.Test;

class ForgeEnvironmentProbeTest
{
	@Test
	void reportsTheMessagesForgeRecorded()
	{
		// Arrange
		final String message = "probe-test-reported-" + System.nanoTime();
		StartupMessageManager.addModMessage(message);

		// Act
		final List<String> texts = startupMessageTexts();

		// Assert
		assertTrue(texts.contains(message), "A message recorded by Forge must be reported");
	}

	@Test
	void returnsOlderMessagesBeforeNewerOnes() throws InterruptedException
	{
		// Arrange - two Forge startup messages recorded a moment apart
		final String first = "probe-test-first-" + System.nanoTime();
		final String second = "probe-test-second-" + System.nanoTime();
		StartupMessageManager.addModMessage(first);
		Thread.sleep(20);
		StartupMessageManager.addModMessage(second);

		// Act
		final List<String> texts = startupMessageTexts();

		// Assert
		assertTrue(texts.indexOf(first) < texts.indexOf(second), "Older message must come before the newer one");
	}

	@Test
	void sortsMessagesFromLargestAgeToSmallest()
	{
		// Arrange
		StartupMessageManager.addModMessage("probe-test-age");

		// Act
		final List<StartupMessage> messages = new ForgeEnvironmentProbe().startupMessages();

		// Assert
		for (int i = 1; i < messages.size(); i++)
		{
			assertTrue(messages.get(i - 1).getAgeMillis() >= messages.get(i).getAgeMillis(),
					"Messages must be sorted from largest age to smallest");
		}
	}

	private static List<String> startupMessageTexts()
	{
		final List<String> texts = new ArrayList<>();
		for (StartupMessage message : new ForgeEnvironmentProbe().startupMessages())
		{
			texts.add(message.getText());
		}
		return texts;
	}
}
