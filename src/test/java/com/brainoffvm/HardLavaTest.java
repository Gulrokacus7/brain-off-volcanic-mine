package com.brainoffvm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

public class HardLavaTest
{
	private static final WorldPoint TILE = new WorldPoint(3806, 10199, 1);
	private static final WorldPoint OTHER = new WorldPoint(3805, 10199, 1);
	private static final int LONG = 1000;

	private final HardLava lava = new HardLava();

	@Test
	public void warnsInTimeToMove()
	{
		assertTrue(lava.harden(TILE, 100));
		assertTrue(lava.unsafe(224, LONG).isEmpty());
		assertEquals(-1, lava.getTicksToMove(TILE, 224));
		assertTrue(lava.unsafe(225, LONG).contains(TILE));
		assertEquals(25, lava.getTicksToMove(TILE, 225));
		assertEquals(-1, lava.getTicksToMove(OTHER, 225));
	}

	@Test
	public void staysQuietWhenTheBoulderBreaksFirst()
	{
		lava.harden(TILE, 100);
		assertTrue(lava.unsafe(230, 15).isEmpty());
		assertTrue("the boulder is taking longer", lava.unsafe(232, 40).contains(TILE));
		assertTrue("does not change its mind", lava.unsafe(233, 5).contains(TILE));
	}

	@Test
	public void forgetsOnceMeltedOrHardenedAgain()
	{
		lava.harden(TILE, 100);
		lava.harden(OTHER, 100);
		assertEquals(2, lava.unsafe(240, LONG).size());
		assertFalse("still hard, so no water used", lava.harden(OTHER, 240));
		assertEquals(1, lava.unsafe(241, LONG).size());
		assertTrue(lava.unsafe(250, LONG).isEmpty());
		assertTrue(lava.harden(TILE, 251));
		lava.reset();
		assertTrue(lava.unsafe(390, LONG).isEmpty());
	}

	@Test
	public void noNewTileRightBeforeLeaving()
	{
		// A real game: 43 seconds left, leaving at 40, the boulder needs 35 more and the tile melts in 15.
		HardLava lava = new HardLava();
		WorldPoint tile = new WorldPoint(3807, 10190, 1);
		lava.harden(tile, 0);
		for (int tick = HardLava.HARD_TICKS - 25, toLeaving = 5; tick < HardLava.HARD_TICKS; tick++, toLeaving--)
		{
			lava.unsafe(tick, HardLava.stay(58, toLeaving));
			assertEquals(-1, lava.getTicksToMove(tile, tick));
		}
		lava.unsafe(HardLava.HARD_TICKS - 25, HardLava.stay(58, 200));
		assertEquals("plenty of time left, so it is worth it", 25, lava.getTicksToMove(tile, HardLava.HARD_TICKS - 25));
	}

	@Test
	public void previewKnowsThePlatformWillBeGone()
	{
		// A real game: hardened on the way to the first boulder, which broke just as it melted.
		HardLava lava = new HardLava();
		WorldPoint platform = new WorldPoint(3806, 10116, 1);
		WorldPoint boulder = new WorldPoint(3816, 10117, 1);
		lava.harden(platform, 0);
		assertTrue(lava.onArrival(true, 125, 23, boulder).contains(platform));
		assertFalse(lava.onArrival(false, 125, 23, boulder).contains(platform));
		assertTrue("still there but melting", lava.onArrival(false, 125, 12, boulder).contains(platform));
		assertFalse(lava.onArrival(true, 125, 12, boulder).contains(platform));
		assertTrue("solid when setting off soon", lava.onArrival(false, 100, 10, boulder).isEmpty());
		assertTrue("already gone, so it is plain lava", lava.onArrival(true, 151, 10, boulder).isEmpty());
	}
}
