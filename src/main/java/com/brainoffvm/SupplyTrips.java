package com.brainoffvm;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.stream.Collectors;

/** How many games you play before you go and restock, whether that is every time or once prayer gets low. */
class SupplyTrips
{
	private static final int TRIPS = 5;
	private static final int ENOUGH_TRIPS = 2;
	/** More than this does not fit in an inventory. */
	private static final int MOST_GAMES = 4;

	private final Deque<Integer> trips = new ArrayDeque<>();
	private int games;

	void gamePlayed()
	{
		games++;
	}

	/** Returns whether this ended a trip. Before the first game it is still the same restocking. */
	boolean restocked()
	{
		if (games == 0)
		{
			return false;
		}
		trips.addLast(games);
		while (trips.size() > TRIPS)
		{
			trips.removeFirst();
		}
		games = 0;
		return true;
	}

	/** Games the supplies still have to last for, at least the next one. */
	int getGamesToGo()
	{
		if (trips.size() < ENOUGH_TRIPS)
		{
			return 1;
		}
		int usual = (int) Math.ceil(trips.stream().mapToInt(t -> t).average().orElse(1));
		return Math.max(1, Math.min(MOST_GAMES, usual) - games);
	}

	String save()
	{
		return games + ";" + trips.stream().map(String::valueOf).collect(Collectors.joining(","));
	}

	/** Leaves it empty when the text is missing or damaged. */
	void load(String text)
	{
		trips.clear();
		games = 0;
		if (text == null || !text.matches("\\d{1,3};(\\d{1,3}(,\\d{1,3})*)?"))
		{
			return;
		}
		String[] parts = text.split(";");
		games = Integer.parseInt(parts[0]);
		for (String trip : parts.length > 1 ? parts[1].split(",") : new String[0])
		{
			trips.addLast(Integer.parseInt(trip));
		}
	}
}
