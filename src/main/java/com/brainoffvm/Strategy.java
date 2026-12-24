package com.brainoffvm;

import lombok.Value;

/**
 * What the full game planner goes after, besides keeping the mine from erupting. Neither starts with a trip to vent A:
 * over thousands of simulated games the boulder time it costs was worth more than what it tells.
 */
@Value
class Strategy
{
	/** Every point there is time for. */
	static final Strategy POINTS = new Strategy(true, true);
	/** About as many points with a quarter fewer trips, as they come from the boulders instead. */
	static final Strategy RELAXED = new Strategy(false, false);

	/** Go to A when the vents are rolled again at five minutes. */
	boolean resetCheck;
	/** Before the last boulder, change chamber B and check vents for as long as that pays. */
	boolean extras;
}
