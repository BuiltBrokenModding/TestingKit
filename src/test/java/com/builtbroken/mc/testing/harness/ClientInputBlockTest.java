package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Client OS input blocking")
class ClientInputBlockTest
{
	@Test
	@DisplayName("is requested by a true setting")
	void trueRequestsBlocking()
	{
		// Act
		final List<Boolean> results = Arrays.asList(ClientInputBlock.isRequested("true"),
				ClientInputBlock.isRequested(" TRUE "));

		// Assert
		assertEquals(Arrays.asList(true, true), results,
				"A true setting must request blocking, ignoring case and surrounding whitespace");
	}

	@Test
	@DisplayName("is not requested by missing or other settings")
	void otherSettingsDoNotRequestBlocking()
	{
		// Act
		final List<Boolean> results = Arrays.asList(ClientInputBlock.isRequested(null),
				ClientInputBlock.isRequested(""), ClientInputBlock.isRequested("false"),
				ClientInputBlock.isRequested("yes"));

		// Assert
		assertEquals(Arrays.asList(false, false, false, false), results,
				"Only a true setting may request blocking, so manual runs keep OS input");
	}

	@Test
	@DisplayName("only blocks a window handle once")
	void doesNotRepeatBlockingForTheSameWindow()
	{
		// Arrange
		final ClientInputBlock.WindowTracker tracker = new ClientInputBlock.WindowTracker();

		// Act
		final List<Boolean> results = Arrays.asList(tracker.shouldBlock(10L), tracker.shouldBlock(10L),
				tracker.shouldBlock(11L));

		// Assert
		assertEquals(Arrays.asList(true, false, true), results,
				"A window must be blocked once, and a new window handle must be blocked again");
	}
}
