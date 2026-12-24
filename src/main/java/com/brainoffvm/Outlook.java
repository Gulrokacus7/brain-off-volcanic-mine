package com.brainoffvm;

/** Chance of an early eruption, given chambers to change later: pairs of vent number and ticks from now. */
interface Outlook
{
	/** Until the vents are next rolled, or the end of the game. */
	double risk(int... flips);

	double riskWithin(int ticks, int... flips);

	/**
	 * Like {@link #risk}, but also counts getting to the vent reset with little stability left, which nothing can make up
	 * for afterwards. From 0, fine, to 1, erupted.
	 */
	double trouble(int... flips);
}
