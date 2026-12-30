package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.InvalidWorldRequest;
import com.builtbroken.mc.testing.harness.thrift.PlayerAim;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.minecraft.util.math.MathHelper;

/**
 * Turns players' views over one or more game ticks. Each side of the game has
 * its own controller, and every method except {@link #await} must be called on
 * that side's game thread.
 */
final class AimController
{
	private static final long MILLIS_PER_TICK = 50;
	private static final long TIMEOUT_MARGIN_MILLIS = 10_000;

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
			previous.fail("A newer aim request for this player replaced this one");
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
			// Also drops turns that failed or that the waiting caller gave up on
			if (turn.result.isDone())
			{
				iterator.remove();
			}
		}
	}

	/** Blocks until the turn finishes. Must not be called on a game thread. */
	static PlayerAim await(CompletableFuture<PlayerAim> turn, int durationTicks) throws InvalidWorldRequest
	{
		try
		{
			return turn.get(durationTicks * MILLIS_PER_TICK + TIMEOUT_MARGIN_MILLIS, TimeUnit.MILLISECONDS);
		} catch (InterruptedException e)
		{
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Interrupted while waiting for the player to turn", e);
		} catch (ExecutionException e)
		{
			final Throwable cause = e.getCause();
			if (cause instanceof InvalidWorldRequest)
			{
				throw (InvalidWorldRequest) cause;
			}
			throw new IllegalStateException("Unable to turn the player", e);
		} catch (TimeoutException e)
		{
			turn.cancel(false);
			final InvalidWorldRequest invalid = new InvalidWorldRequest(
					"The player did not finish turning; the game may be paused");
			invalid.initCause(e);
			throw invalid;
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
				fail("The player left before the turn finished");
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

		private void fail(String reason)
		{
			result.completeExceptionally(new InvalidWorldRequest(reason));
		}
	}
}
