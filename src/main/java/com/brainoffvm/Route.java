package com.brainoffvm;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.Value;
import net.runelite.api.coords.LocalPoint;

/** The walk to the current target, and the first lava gap on it. */
@Value
class Route
{
	static final Route NONE = new Route(null, Collections.emptyList(), null, 0, Collections.emptyList(),
		Collections.emptyList(), Collections.emptySet());

	/** What the walk leads to, or a gas hole when one is on the way. */
	Target click;
	List<LocalPoint> tiles;
	/** Where to stand to throw water, or null when nothing needs hardening. */
	LocalPoint stand;
	/** Number of the marked gap in the quick lap, or 0 when it is not approached from its marked side. */
	int crossingNumber;
	/** Lava to harden, in order. Its size is the number of throws for the whole walk. */
	List<LocalPoint> lava;
	/** Places to throw from, in order. */
	List<LocalPoint> stands;
	/** Places to throw from that one click takes you to facing the right way. */
	Set<LocalPoint> easyStands;

	/** Ready to throw: on the tile for it and with no step left to make to face the lava. */
	boolean isAtLava()
	{
		return stand != null && tiles.size() > 1 && lava.contains(tiles.get(1));
	}

	/** Where to stop before the first throw, to step from there and face the lava, or null when that is not needed. */
	LocalPoint getTurn()
	{
		if (stand == null)
		{
			return null;
		}
		Map.Entry<LocalPoint, String> first = getPivots().entrySet().stream().findFirst().orElse(null);
		// Later throws have their own, which can wait.
		return first == null || first.getValue().isEmpty() || tiles.indexOf(first.getKey()) > tiles.indexOf(lava.get(0))
			? null : first.getKey();
	}

	/** The way to face to throw, or an empty string. */
	String getFacing()
	{
		if (stand == null || lava.isEmpty())
		{
			return "";
		}
		return direction(stand, lava.get(0));
	}

	/**
	 * The tile to click before each throw. When running straight to the throwing tile would leave you facing the wrong
	 * way, it is a tile to stop on first, with the way to step from there. Otherwise it is the throwing tile itself,
	 * with nothing more to say about it.
	 */
	Map<LocalPoint, String> getPivots()
	{
		Map<LocalPoint, String> pivots = new LinkedHashMap<>();
		for (int i = 1; i < tiles.size(); i++)
		{
			if (!lava.contains(tiles.get(i)) || lava.contains(tiles.get(i - 1)))
			{
				continue;
			}
			if (easyStands.contains(tiles.get(i - 1)))
			{
				pivots.put(tiles.get(i - 1), "");
				continue;
			}
			String facing = direction(tiles.get(i - 1), tiles.get(i));
			int turn = i - 1;
			while (turn > 0 && facing.equals(direction(tiles.get(turn - 1), tiles.get(turn))))
			{
				turn--;
			}
			if (turn > 0 && turn < i - 1)
			{
				pivots.put(tiles.get(turn), facing);
			}
		}
		return pivots;
	}

	/** Diagonals come out as two words, so they never match the way to throw. */
	private static String direction(LocalPoint from, LocalPoint to)
	{
		int dx = to.getSceneX() - from.getSceneX();
		int dy = to.getSceneY() - from.getSceneY();
		String northSouth = dy > 0 ? "north" : dy < 0 ? "south" : "";
		String eastWest = dx > 0 ? "east" : dx < 0 ? "west" : "";
		return northSouth.isEmpty() || eastWest.isEmpty() ? northSouth + eastWest : northSouth + " " + eastWest;
	}

	int getThrowsTotal()
	{
		return lava.size();
	}
}
