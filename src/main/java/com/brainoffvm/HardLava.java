package com.brainoffvm;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.runelite.api.coords.WorldPoint;

/** The tiles of lava you hardened, and which of them to get off before they melt. */
class HardLava
{
	/** Lava stays hard for 90 seconds. */
	static final int HARD_TICKS = 150;
	/** It shows as melting for the last few seconds, from about here on, and cannot be hardened again until it is gone. */
	static final int MELTING_TICKS = 138;
	/** Running. */
	private static final int TILES_PER_TICK = 2;
	/** How long before that to say where to go instead. */
	static final int NOTICE_TICKS = 25;

	private final Map<WorldPoint, Integer> hardenedAt = new HashMap<>();
	/** Once a tile is in here it stays, so the advice does not come and go with the guess of when the boulder breaks. */
	private final Set<WorldPoint> unsafe = new HashSet<>();

	/** Returns whether it took a throw. Seeing the same tile again while it is still hard does not count. */
	boolean harden(WorldPoint tile, int tick)
	{
		Integer before = hardenedAt.put(tile, tick);
		unsafe.remove(tile);
		return before == null || tick - before > HARD_TICKS;
	}

	/**
	 * The tiles not to settle on.
	 *
	 * @param stay ticks you still have to be where you are, such as until the boulder breaks
	 */
	Set<WorldPoint> unsafe(int tick, int stay)
	{
		hardenedAt.forEach((tile, since) ->
		{
			int left = since + HARD_TICKS - tick;
			if (left <= 0)
			{
				unsafe.remove(tile);
			}
			else if (left <= NOTICE_TICKS && left < stay)
			{
				unsafe.add(tile);
			}
		});
		return unsafe;
	}

	/**
	 * The tiles that are hard now and will be melting, or gone, once you get to them.
	 *
	 * @param wait ticks before you set off
	 */
	Set<WorldPoint> onArrival(boolean gone, int tick, int wait, WorldPoint from)
	{
		Set<WorldPoint> tiles = new HashSet<>();
		hardenedAt.forEach((tile, since) ->
		{
			int then = tick - since + wait + tile.distanceTo2D(from) / TILES_PER_TICK;
			if (tick - since < HARD_TICKS && (gone ? then >= HARD_TICKS : then >= MELTING_TICKS && then < HARD_TICKS))
			{
				tiles.add(tile);
			}
		});
		return tiles;
	}

	/** You move once the boulder breaks or it is time to leave, so a new tile for after that is a wasted throw. */
	static int stay(int ticksToBreak, int ticksToLeaving)
	{
		return Math.max(0, Math.min(ticksToBreak, ticksToLeaving));
	}

	/** Ticks until this tile melts when it is time to get off it, or -1. */
	int getTicksToMove(WorldPoint tile, int tick)
	{
		return unsafe.contains(tile) ? Math.max(0, hardenedAt.get(tile) + HARD_TICKS - tick) : -1;
	}

	void reset()
	{
		hardenedAt.clear();
		unsafe.clear();
	}
}
