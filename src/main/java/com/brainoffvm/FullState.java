package com.brainoffvm;

import java.util.function.Predicate;
import lombok.Builder;
import lombok.Value;

/** Everything the full game planner needs to know, read once per tick. Arrays are in vent order. */
@Value
@Builder(toBuilder = true)
class FullState
{
	Phase phase;
	boolean upperFloor;
	int ticksLeft;
	int leaveTicks;
	/** Chance of an early eruption that is worth making a trip to a chamber for. */
	double riskLimit;

	/** 1 to 5, or 6 once the boulder is gone. */
	int stage;
	boolean boulderReady;
	int hits;
	int ticksToBreak;

	/** 127 while unchecked. */
	int[] vents;
	int chambers;
	/** Times each chamber was changed this half. */
	int[] flips;
	int caps;
	boolean[] rockAvailable;
	int rocks;
	int freeSlots;
	/** The vessel without the upgrade, which does not hold enough for every trip. */
	boolean smallVessel;
	/** The player has been told that a boulder is next, so only change that when it is dangerous. */
	boolean boulderPromised;
	Strategy strategy;
	/** Whether there is enough water to go and do a step and still get out afterwards. */
	Predicate<Step> affordable;
}
