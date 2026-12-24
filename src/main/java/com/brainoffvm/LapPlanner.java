package com.brainoffvm;

/**
 * Decides the next step from the current state alone. It keeps no memory of earlier steps, so doing things out
 * of order, falling in the lava or switching the plugin on mid-game all recover by themselves.
 */
final class LapPlanner
{
	/** Blocking and mining a chamber give 50 points each, up to 300. */
	static final int MAX_CAPS = 6;

	private LapPlanner()
	{
	}

	static Step next(LapState s)
	{
		if (s.getPhase() == Phase.OUTSIDE)
		{
			return Step.ENTER;
		}
		if (s.getPhase() == Phase.LOBBY)
		{
			return Step.GO_TO_STAIRS;
		}

		boolean ventsDone = s.isVentBChecked() && s.isVentCChecked();
		if (s.isMustLeave() || (ventsDone && s.getCaps() >= MAX_CAPS))
		{
			return s.isUpperFloor() ? Step.EXIT : Step.CLIMB_UP;
		}
		if (s.isUpperFloor())
		{
			return Step.CLIMB_DOWN;
		}

		if (!ventsDone)
		{
			// Taking a rock on the way out means it has respawned by the time we are back.
			if (s.isOnStartPlatform() && s.getRocks() == 0 && s.isRockAvailable()
				&& s.getFreeSlots() > 0 && rocksNeeded(s) > 0)
			{
				return Step.TAKE_ROCK;
			}
			return s.isVentBChecked() ? Step.CHECK_VENT_C : Step.CHECK_VENT_B;
		}

		// The respawn only starts once the rock is taken, so pick it up before doing anything else.
		if (s.isRockAvailable() && s.getRocks() < rocksNeeded(s) && s.getFreeSlots() > 0)
		{
			return Step.TAKE_ROCK;
		}
		if (s.isChamberBlocked())
		{
			return Step.MINE_CHAMBER;
		}
		if (s.getRocks() > 0)
		{
			return Step.BLOCK_CHAMBER;
		}
		return s.getFreeSlots() > 0 ? Step.WAIT_ROCK : Step.FREE_SLOT;
	}

	/** The step after the current one, assuming the current one goes to plan. Null when the lap is over. */
	static Step afterNext(LapState s)
	{
		Step current = next(s);
		LapState.LapStateBuilder b = s.toBuilder();
		switch (current)
		{
			case GO_TO_STAIRS:
				return Step.CLIMB_DOWN;
			case CLIMB_DOWN:
				b.upperFloor(false).onStartPlatform(true);
				break;
			case TAKE_ROCK:
				b.rocks(s.getRocks() + 1).rockAvailable(false).freeSlots(s.getFreeSlots() - 1);
				break;
			case WAIT_ROCK:
				b.rockAvailable(true);
				break;
			case FREE_SLOT:
				b.freeSlots(1);
				break;
			case CHECK_VENT_B:
				b.ventBChecked(true).onStartPlatform(false);
				break;
			case CHECK_VENT_C:
				b.ventCChecked(true).onStartPlatform(false);
				break;
			case BLOCK_CHAMBER:
				b.caps(s.getCaps() + 1).chamberBlocked(true).rocks(s.getRocks() - 1)
					.freeSlots(s.getFreeSlots() + 1);
				break;
			case MINE_CHAMBER:
				b.caps(s.getCaps() + 1).chamberBlocked(false);
				break;
			case CLIMB_UP:
				return Step.EXIT;
			default:
				return null;
		}
		return next(b.build());
	}

	/** Rocks still to be placed: the remaining caps alternate between blocking and mining. */
	static int rocksNeeded(LapState s)
	{
		int remaining = Math.max(0, MAX_CAPS - s.getCaps());
		return s.isChamberBlocked() ? remaining / 2 : (remaining + 1) / 2;
	}
}
