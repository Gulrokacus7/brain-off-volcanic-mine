package com.brainoffvm;

import lombok.Value;

/** What to do now, and what to remember for the next tick so a trip is not abandoned half way. */
@Value
class Plan
{
	static final Plan START = new Plan(Step.CLIMB_DOWN_WEST, null, 0, false, false, null);

	Step step;
	/** Chamber on the way to being changed. */
	Vent fixing;
	/** How often it had been changed when the trip began. */
	int fixingFrom;
	/** Heading to the last boulder, so no more detours. */
	boolean lastBoulder;
	boolean leaving;
	/** Why, for the panel. */
	String reason;
}
