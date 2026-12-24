package com.brainoffvm;

import net.runelite.api.coords.WorldArea;

/**
 * Where the boulder comes to rest at each stage. It can be mined from any side. All were read from the game,
 * and if it ever stops somewhere else, that place is remembered instead.
 */
class BoulderStops
{
	private static final int NUMBERS = 4;

	private final WorldArea[] stops = {
		new WorldArea(3804, 10124, 8, 8, 1),
		new WorldArea(3804, 10133, 8, 8, 1),
		new WorldArea(3805, 10148, 6, 6, 1),
		new WorldArea(3806, 10171, 4, 4, 1),
		new WorldArea(3807, 10200, 2, 2, 1),
	};

	/** Null once the last boulder is gone. */
	WorldArea get(int stage)
	{
		return stage > stops.length ? null : stops[stage - 1];
	}

	/** Returns whether this is news. */
	boolean learn(int stage, int x, int y, int width, int height)
	{
		WorldArea old = stops[stage - 1];
		if (old.getX() == x && old.getY() == y && old.getWidth() == width && old.getHeight() == height)
		{
			return false;
		}
		stops[stage - 1] = new WorldArea(x, y, width, height, old.getPlane());
		return true;
	}

	String save()
	{
		StringBuilder text = new StringBuilder();
		for (WorldArea stop : stops)
		{
			text.append(text.length() == 0 ? "" : ",").append(stop.getX()).append(',').append(stop.getY()).append(',')
				.append(stop.getWidth()).append(',').append(stop.getHeight());
		}
		return text.toString();
	}

	/** Leaves everything as it is when the text is missing or damaged. */
	void load(String text)
	{
		String[] parts = text == null ? new String[0] : text.split(",");
		if (parts.length != stops.length * NUMBERS)
		{
			return;
		}
		int[] numbers = new int[parts.length];
		try
		{
			for (int i = 0; i < parts.length; i++)
			{
				numbers[i] = Integer.parseInt(parts[i]);
			}
		}
		catch (NumberFormatException e)
		{
			return;
		}
		for (int i = 0; i < stops.length; i++)
		{
			int n = i * NUMBERS;
			learn(i + 1, numbers[n], numbers[n + 1], numbers[n + 2], numbers[n + 3]);
		}
	}
}
