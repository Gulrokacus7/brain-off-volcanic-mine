package com.brainoffvm;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

public class WorkTrackerTest
{
	private static final WorldPoint HERE = new WorldPoint(3806, 10199, 1);
	private static final WorldPoint THERE = new WorldPoint(3805, 10199, 1);

	private final WorkTracker work = new WorkTracker();

	@Test
	public void miningCountsUntilYouWalkOff()
	{
		tick(HERE, true, 3);
		assertTrue(work.isSettled());
		tick(HERE, false, 2);
		assertTrue("between swings", work.isSettled());
		tick(HERE, true, 1);
		tick(THERE, false, 1);
		assertFalse(work.isBusy());
	}

	@Test
	public void aThrowIsNotMining()
	{
		tick(HERE, true, 2);
		tick(HERE, false, 1);
		assertTrue(work.isBusy());
		assertFalse(work.isSettled());
	}

	@Test
	public void stopsWhenTheRockIsGone()
	{
		tick(HERE, true, 10);
		tick(HERE, false, 4);
		assertFalse(work.isBusy());
	}

	private void tick(WorldPoint place, boolean animating, int times)
	{
		for (int i = 0; i < times; i++)
		{
			work.tick(place, animating);
		}
	}
}
