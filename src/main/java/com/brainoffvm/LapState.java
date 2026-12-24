package com.brainoffvm;

import lombok.Builder;
import lombok.Value;

/** Everything the planner needs to know, read from the game once per tick. */
@Value
@Builder(toBuilder = true)
class LapState
{
	Phase phase;
	boolean upperFloor;
	/** On the platform with the staircase, rock and chamber. */
	boolean onStartPlatform;
	boolean ventBChecked;
	boolean ventCChecked;
	/** Times this player has blocked or unblocked a chamber this game. */
	int caps;
	boolean chamberBlocked;
	int rocks;
	boolean rockAvailable;
	int freeSlots;
	/** Too little time or stability left to carry on. */
	boolean mustLeave;
}
