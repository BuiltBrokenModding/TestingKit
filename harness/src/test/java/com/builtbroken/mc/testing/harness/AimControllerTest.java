package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.builtbroken.mc.testing.harness.thrift.PlayerAim;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Aim controller")
class AimControllerTest
{
	private static final String PLAYER = "Dev";
	private final AimController controller = new AimController();
	private final FakeSubject subject = new FakeSubject();

	@Test
	@DisplayName("a snap is applied and finished within one tick")
	void snapFinishesAfterOneTick() throws Exception
	{
		// Arrange
		final CompletableFuture<PlayerAim> result = controller.start(PLAYER, subject, new AimAngles(40, 20), 0);

		// Act
		tick();

		// Assert
		assertEquals(Arrays.asList(40.0, 20.0), Arrays.asList(result.get().getYaw(), result.get().getPitch()),
				"The requested view must be reported");
	}

	@Test
	@DisplayName("a smooth turn steps the shortest way round")
	void smoothTurnTakesTheShortestWay()
	{
		// Arrange
		subject.currentYaw = 170;
		controller.start(PLAYER, subject, new AimAngles(-170, 40), 4);

		// Act
		for (int tick = 0; tick < 4; tick++)
		{
			tick();
		}

		// Assert
		assertEquals(Arrays.asList(175F, 180F, 185F, 190F), subject.yaws, "Yaw must step over 180 degrees");
	}

	@Test
	@DisplayName("a smooth turn is not finished early")
	void smoothTurnWaitsForTheLastTick()
	{
		// Arrange
		final CompletableFuture<PlayerAim> result = controller.start(PLAYER, subject, new AimAngles(40, 0), 2);

		// Act
		tick();

		// Assert
		assertFalse(result.isDone(), "One of two ticks must not finish the turn");
	}

	@Test
	@DisplayName("a newer turn cancels the older one for the same player")
	@SuppressWarnings("PMD.DataflowAnomalyAnalysis")
	void newerTurnReplacesTheOlder()
	{
		// Arrange
		final CompletableFuture<PlayerAim> older = controller.start(PLAYER, subject, new AimAngles(40, 0), 20);

		// Act
		controller.start(PLAYER, subject, new AimAngles(0, 0), 0);

		// Assert
		assertEquals(harnessConstants.ERROR_OPERATION_CANCELLED, failureKey(older),
				"The older turn must be reported as cancelled");
	}

	@Test
	@DisplayName("a turn fails when its player is gone")
	void missingPlayerFailsTheTurn()
	{
		// Arrange
		final CompletableFuture<PlayerAim> result = controller.start(PLAYER, subject, new AimAngles(40, 0), 5);
		subject.available = false;

		// Act
		tick();

		// Assert
		assertTrue(result.isCompletedExceptionally(), "The turn cannot continue without the player");
	}

	// False positive: the failure is read by the rethrowing lambda.
	@SuppressWarnings("PMD.DataflowAnomalyAnalysis")
	private static String failureKey(CompletableFuture<?> turn)
	{
		final ExecutionException failure = assertThrows(ExecutionException.class, () -> turn.get(1, TimeUnit.SECONDS),
				"The turn must have failed");
		return assertThrows(HarnessRefusal.class, () ->
		{
			throw failure.getCause();
		}, "The turn must fail with a refusal").getError().getKey();
	}

	private void tick()
	{
		controller.onTickStart();
		controller.onTickEnd();
	}

	private static class FakeSubject implements AimController.Subject
	{
		private final List<Float> yaws = new ArrayList<>();
		private boolean available = true;
		private float currentYaw;
		private float currentPitch;

		@Override
		public boolean isAvailable()
		{
			return available;
		}

		@Override
		public float yaw()
		{
			return currentYaw;
		}

		@Override
		public float pitch()
		{
			return currentPitch;
		}

		@Override
		public void look(float newYaw, float newPitch)
		{
			currentYaw = newYaw;
			currentPitch = newPitch;
			yaws.add(newYaw);
		}

		@Override
		public PlayerAim aim()
		{
			return new PlayerAim().setYaw(currentYaw).setPitch(currentPitch);
		}
	}
}
