package com.brainoffvm;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.api.coords.WorldPoint;

/**
 * Lava the game does not let you harden, because the boulder has to get past. Only the part north of the last stop has
 * been seen to refuse, and the narrow part south of it is left alone to be safe. Others are remembered as they turn up.
 */
class Channel
{
	private static final int PLANE = 1;
	private static final int WEST = 3807;
	private static final int EAST = 3808;
	private static final int[][] NARROW = {{10192, 10198}, {10204, 10206}};

	private final Set<WorldPoint> learned = new LinkedHashSet<>();

	static boolean isRefusal(String message)
	{
		return message.contains("unwise to block the channel");
	}

	Set<WorldPoint> getTiles()
	{
		Set<WorldPoint> tiles = new LinkedHashSet<>(learned);
		for (int[] part : NARROW)
		{
			for (int y = part[0]; y <= part[1]; y++)
			{
				tiles.add(new WorldPoint(WEST, y, PLANE));
				tiles.add(new WorldPoint(EAST, y, PLANE));
			}
		}
		return tiles;
	}

	/** Returns whether this is news. */
	boolean learn(WorldPoint tile)
	{
		return !getTiles().contains(tile) && learned.add(tile);
	}

	String save()
	{
		return learned.stream().map(t -> t.getX() + "," + t.getY()).collect(Collectors.joining(";"));
	}

	/** Skips anything damaged. */
	void load(String text)
	{
		learned.clear();
		for (String tile : text == null ? new String[0] : text.split(";"))
		{
			if (tile.matches("\\d{4},\\d{5}"))
			{
				String[] xy = tile.split(",");
				learned.add(new WorldPoint(Integer.parseInt(xy[0]), Integer.parseInt(xy[1]), PLANE));
			}
		}
	}
}
