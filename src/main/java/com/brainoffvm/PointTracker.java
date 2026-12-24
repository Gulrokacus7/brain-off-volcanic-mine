package com.brainoffvm;

import lombok.Getter;

/** Works out how often the player has capped and which vents they have checked, from the points total. */
@Getter
class PointTracker
{
	private static final int ACTION_POINTS = 50;

	private int points = -1;
	private int caps;
	private boolean ventBChecked;
	private boolean ventCChecked;

	void reset()
	{
		points = -1;
		caps = 0;
		ventBChecked = false;
		ventCChecked = false;
	}

	/** A vent reads above 100 until it has been inspected. Checks are remembered through the five minute reset. */
	void update(int newPoints, int ventB, int ventC, boolean nearChamber)
	{
		ventBChecked |= isKnown(ventB);
		ventCChecked |= isKnown(ventC);

		if (points < 0)
		{
			// First look at this game. Anything beyond the vent checks must be caps if we joined part way.
			int vents = (ventBChecked ? 1 : 0) + (ventCChecked ? 1 : 0);
			addCaps(newPoints / ACTION_POINTS - vents);
		}
		else if (nearChamber)
		{
			addCaps((newPoints - points) / ACTION_POINTS);
		}
		points = newPoints;
	}

	private void addCaps(int amount)
	{
		caps = Math.min(LapPlanner.MAX_CAPS, caps + Math.max(0, amount));
	}

	private static boolean isKnown(int vent)
	{
		return vent >= 0 && vent <= 100;
	}
}
