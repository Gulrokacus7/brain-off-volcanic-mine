package com.brainoffvm;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.stream.Collectors;

/** What your last few full games really took, so the checklist can ask for that and some to spare. */
class SupplyUse
{
	static final int HEALTH = 0;
	static final int PRAYER = 1;
	static final int STAMINA = 2;
	private static final int KINDS = 3;

	private static final int GAMES = 5;
	/** One easy game says little. */
	private static final int ENOUGH_GAMES = 2;
	private static final int FULL_GAME = 1000;
	/** Leaving sooner than this does not show what a whole game takes. */
	private static final int SHORTEST = 500;
	/** On top of a quarter more: about a piece of food, a dose of prayer and a dose of stamina. */
	private static final int[] SPARE = {20, 30, 2};

	private final Deque<int[]> games = new ArrayDeque<>();
	private int[] used = new int[KINDS];
	private int[] before;

	void start()
	{
		used = new int[KINDS];
		before = null;
	}

	/** Hitpoints and prayer points left, and minutes of stamina carried. Call this every tick. */
	void tick(int health, int prayerPoints, int staminaMinutes)
	{
		int[] now = {health, prayerPoints, staminaMinutes};
		for (int i = 0; before != null && i < KINDS; i++)
		{
			used[i] += Math.max(0, before[i] - now[i]);
		}
		before = now;
	}

	/** Returns whether the game was long enough to go by. */
	boolean finish(int ticks)
	{
		boolean counts = ticks >= SHORTEST && before != null;
		if (counts)
		{
			int length = Math.min(ticks, FULL_GAME);
			games.addLast(Arrays.stream(used).map(u -> (u * FULL_GAME + length - 1) / length).toArray());
			while (games.size() > GAMES)
			{
				games.removeFirst();
			}
		}
		start();
		return counts;
	}

	/**
	 * The most any recent game took with some to spare, or the usual amount until there are a few to go by.
	 *
	 * @param runs games to last for
	 */
	int suggest(int kind, int usual, int runs)
	{
		if (games.size() < ENOUGH_GAMES)
		{
			return usual * runs;
		}
		int most = games.stream().mapToInt(g -> g[kind]).max().orElse(0);
		return (most * 5 + 3) / 4 * runs + SPARE[kind];
	}

	String save()
	{
		return games.stream().map(g -> g[HEALTH] + "," + g[PRAYER] + "," + g[STAMINA]).collect(Collectors.joining(";"));
	}

	/** Skips anything damaged. */
	void load(String text)
	{
		games.clear();
		for (String game : text == null ? new String[0] : text.split(";"))
		{
			if (game.matches("\\d{1,4},\\d{1,4},\\d{1,4}") && games.size() < GAMES)
			{
				games.addLast(Arrays.stream(game.split(",")).mapToInt(Integer::parseInt).toArray());
			}
		}
	}
}
