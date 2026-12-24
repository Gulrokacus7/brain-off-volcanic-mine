package com.brainoffvm;

/**
 * Turns a guess that changes with every hit into seconds that pass evenly. It runs on the clock, a little faster or
 * slower while it is off, and only jumps when the guess is far from what it shows.
 */
class Countdown
{
	private static final int SOUND_FROM = 3;
	/** Going back up to this many seconds is a new count, with its own sounds. */
	private static final int START_OVER = 6;
	private static final double FAR_OFF = 15;
	/** Seconds to make up for being off by, at most this much faster or slower. */
	private static final double CATCH_UP = 12;
	private static final double MOST_OFF_PACE = 0.2;
	/** Stays on the last second until it really is over. */
	private static final double LAST = 0.05;

	private boolean running;
	private double left;
	private double pace = 1;
	private long before;
	private int sounded = START_OVER;

	/** @param ticks the latest guess, or less than 0 when there is nothing to count */
	void guess(int ticks, long millis)
	{
		if (ticks < 0)
		{
			running = false;
			sounded = START_OVER;
			return;
		}
		double seconds = ticks * BrainOffVmPlugin.TICK_SECONDS;
		if (!running || Math.abs(left - seconds) > FAR_OFF)
		{
			running = true;
			left = Math.max(LAST, seconds);
			before = millis;
			pace = 1;
			return;
		}
		pass(millis);
		pace = 1 + Math.max(-MOST_OFF_PACE, Math.min(MOST_OFF_PACE, (left - seconds) / CATCH_UP));
	}

	/** Returns whether to make a sound, for each of the last three seconds. */
	boolean advance(long millis)
	{
		if (!running)
		{
			return false;
		}
		pass(millis);
		int seconds = getSeconds();
		if (seconds >= START_OVER)
		{
			sounded = START_OVER;
		}
		if (seconds > SOUND_FROM || seconds >= sounded)
		{
			return false;
		}
		sounded = seconds;
		return true;
	}

	private void pass(long millis)
	{
		left = Math.max(LAST, left - Math.max(0, millis - before) / 1000.0 * pace);
		before = millis;
	}

	/** What to show, or -1 for nothing. */
	int getSeconds()
	{
		return running ? (int) Math.ceil(left) : -1;
	}
}
