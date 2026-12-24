package com.brainoffvm;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import net.runelite.api.coords.WorldPoint;

/** The lava gaps on the way to the vents, numbered in the order they are met. Template coordinates. */
@Getter
enum Crossing
{
	FIRST(1, 3816, 10180, 0, 1, 1),
	SECOND(2, 3816, 10194, 0, 1, 2),
	THIRD(3, 3816, 10198, 0, 1, 1),
	FOURTH(4, 3822, 10194, 1, 0, 2);

	private static final int PLANE = 1;

	private final int number;
	private final WorldPoint stand;
	private final List<WorldPoint> lava = new ArrayList<>();

	Crossing(int number, int x, int y, int dx, int dy, int tiles)
	{
		this.number = number;
		this.stand = new WorldPoint(x, y, PLANE);
		for (int i = 1; i <= tiles; i++)
		{
			lava.add(new WorldPoint(x + dx * i, y + dy * i, PLANE));
		}
	}
}
