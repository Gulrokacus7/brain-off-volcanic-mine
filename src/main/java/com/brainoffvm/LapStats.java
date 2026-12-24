package com.brainoffvm;

import lombok.Getter;
import lombok.Setter;

/** Totals for the laps finished since the plugin was switched on, and the best lap time. */
@Getter
class LapStats
{
	private static final long HOUR_MS = 3_600_000L;

	private int laps;
	private int totalPoints;
	private long startedAt = -1;
	private long lastFinishedAt;
	/** Ticks taken by the last lap, or 0 when it was not timed from the start. */
	private int lastTicks;
	/** Fewest ticks for a lap that collected everything, or 0 when there is none yet. */
	@Setter
	private int bestTicks;

	void lapStarted(long now)
	{
		if (startedAt < 0)
		{
			startedAt = now;
		}
	}

	/**
	 * @param ticks how long the lap took, or 0 if its start was missed
	 * @param complete whether every vent and chamber point was collected
	 * @return true when this is a new best time
	 */
	boolean lapFinished(int points, int ticks, boolean complete, long now)
	{
		laps++;
		totalPoints += points;
		lastFinishedAt = now;
		lastTicks = ticks;
		if (complete && ticks > 0 && (bestTicks <= 0 || ticks < bestTicks))
		{
			bestTicks = ticks;
			return true;
		}
		return false;
	}

	/** Measured up to the last finished lap, so it does not sink while a lap is in progress. */
	int pointsPerHour()
	{
		long elapsed = lastFinishedAt - startedAt;
		return laps == 0 || startedAt < 0 || elapsed <= 0 ? 0 : (int) (totalPoints * HOUR_MS / elapsed);
	}

	void reset()
	{
		laps = 0;
		totalPoints = 0;
		startedAt = -1;
		lastFinishedAt = 0;
		lastTicks = 0;
	}
}
