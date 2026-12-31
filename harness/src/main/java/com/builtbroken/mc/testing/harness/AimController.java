package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.PlayerAim;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.util.math.MathHelper;

/**
 * Turns players' views over one or more game ticks. Each side of the game has
 * its own controller, and every method must be called on that side's game
 * thread.
 */
final class AimController
{

	/** The view being turned. */
	interface Subject
	{
		boolean isAvailable();

		float yaw();

		float pitch();

		void look(float yaw, float pitch);

		PlayerAim aim();
	}

	private final Map<Object, Turn> turns = new HashMap<>();

	/**
	 * @param key
	 *            identifies the player; a new turn replaces an unfinished one with
	 *            the same key
	 * @param durationTicks
	 *            ticks to turn over; 0 turns within a single tick
	 * @return completed with the player's aim after the last step's tick has ended
	 */
	CompletableFuture<PlayerAim> start(Object key, Subject subject, AimAngles target, int durationTicks)
	{
		final Turn turn = new Turn(subject, target, Math.max(1, durationTicks));
		final Turn previous = turns.put(key, turn);
		if (previous != null)
		{
			previous.fail(harnessConstants.ERROR_OPERATION_CANCELLED,
					"A newer aim request for this player replaced this one");
		}
		return turn.result;
	}

	void onTickStart()
	{
		turns.values().forEach(Turn::step);
	}

	void onTickEnd()
	{
		final Iterator<Turn> iterator = turns.values().iterator();
		while (iterator.hasNext())
		{
			final Turn turn = iterator.next();
			if (turn.elapsed >= turn.duration && !turn.result.isDone())
			{
				turn.result.complete(turn.subject.aim());
			}
			// Also drops turns that failed or that were cancelled
			if (turn.result.isDone())
			{
				iterator.remove();
			}
		}
	}

	private static final class Turn
	{
		private final Subject subject;
		private final AimAngles target;
		private final int duration;
		private final CompletableFuture<PlayerAim> result = new CompletableFuture<>();
		private int elapsed;
		private float startYaw;
		private float startPitch;

		private Turn(Subject subject, AimAngles target, int duration)
		{
			this.subject = subject;
			this.target = target;
			this.duration = duration;
		}

		private void step()
		{
			if (result.isDone() || elapsed >= duration)
			{
				return;
			}
			if (!subject.isAvailable())
			{
				fail(harnessConstants.ERROR_PLAYER_NOT_FOUND, "The player left before the turn finished");
				return;
			}
			if (elapsed == 0)
			{
				startYaw = subject.yaw();
				startPitch = subject.pitch();
			}
			elapsed++;
			final float fraction = (float) elapsed / duration;
			final float yawChange = MathHelper.wrapDegrees((float) target.getYaw() - startYaw);
			final float pitchChange = (float) target.getPitch() - startPitch;
			subject.look(startYaw + yawChange * fraction, startPitch + pitchChange * fraction);
		}

		private void fail(String key, String reason)
		{
			result.completeExceptionally(HarnessErrors.refusal(key, reason));
		}
	}
}
