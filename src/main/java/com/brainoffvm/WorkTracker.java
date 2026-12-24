package com.brainoffvm;

import net.runelite.api.coords.WorldPoint;

/** Whether you are standing still and busy, which beside a rock means mining it. */
class WorkTracker
{
	/** Throwing water is over sooner than this. */
	private static final int SETTLED_TICKS = 3;
	/** Mining can look idle for a moment between swings. */
	private static final int IDLE_TICKS = 3;

	private WorldPoint place;
	private int busy;
	private int idle;

	void tick(WorldPoint now, boolean animating)
	{
		if (!now.equals(place))
		{
			place = now;
			busy = 0;
			idle = 0;
		}
		if (animating)
		{
			busy++;
			idle = 0;
		}
		else if (++idle > IDLE_TICKS)
		{
			busy = 0;
		}
	}

	boolean isBusy()
	{
		return busy > 0;
	}

	/** Busy for long enough that it cannot be anything but mining. */
	boolean isSettled()
	{
		return busy >= SETTLED_TICKS;
	}
}
