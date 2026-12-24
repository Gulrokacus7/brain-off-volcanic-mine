package com.brainoffvm;

import java.util.function.Predicate;
import lombok.RequiredArgsConstructor;

/**
 * Decides the next step of a full ten minute solo game: check B, mine three boulders, check and fix A
 * just after the five minute reset, change B on reaching and on leaving the fourth boulder, cap, then finish the last one.
 * In between it only sends you to a chamber when the forecast says the mine would otherwise erupt. With the small
 * vessel it leaves out the trips to A for the reset and to C, which cost more water than they are worth.
 */
@RequiredArgsConstructor
final class FullPlanner
{
	private static final int RESET = VentTracker.RESET_TICKS;
	/** Being at vent A for the reset itself gains nothing, and every second at the third boulder does. */
	private static final int RESET_TRIP = 5;
	/** With less than this until the reset, going to another boulder first only leaves time for a few hits. */
	private static final int EARLY_BEFORE_RESET = 25;
	/** With this long until the reset, some of the fourth boulder can be mined first. */
	private static final int FOURTH_BEFORE_RESET = 85;
	private static final int RESET_TRIP_FROM_FOURTH = 35;
	/** After this it is too late for vent A to be worth it. */
	private static final int LAST_CHECK_A = 390;

	/** Just enough time to finish the last boulder for its 100 points. */
	private static final int LAST_BOULDER_MIN = seconds(160);
	private static final int LAST_BOULDER_MAX = seconds(163);
	private static final int TIME_FOR_B = seconds(165);
	private static final int TIME_FOR_C = seconds(175);
	private static final int LAST_CAP = seconds(70);
	/** Before it is time to leave. The walk to the last boulder takes half of this. */
	private static final int WORTH_LAST_BOULDER = 55;
	private static final int LAST_FIX = seconds(110);
	/** Capping and vent checks once everything is mined. */
	private static final int SPARE_MARGIN = seconds(25);

	/** Rough ticks from each boulder to each chamber, by vent and stage. */
	private static final int[][] TRAVEL = {
		{44, 38, 32, 34, 60, 60},
		{47, 40, 33, 8, 25, 25},
		{43, 45, 48, 40, 50, 50},
	};
	private static final double LIKELY = 0.7;
	/**
	 * With the small vessel every trip costs water that is needed later, so small risks are not worth one. Running down
	 * the stability before the reset is, because that ends the game soon after it.
	 */
	private static final double SMALL_ACT = 0.4;
	private static final double SMALL_LIKELY = 0.6;
	private static final int NEAR = seconds(55);
	private static final int FLOAT_TICKS = 15;

	private final FullState s;
	private final Outlook outlook;
	private final Plan last;

	static Plan next(FullState state, Outlook outlook, Plan last)
	{
		FullPlanner planner = new FullPlanner(state, outlook, last);
		return planner.withinWater(planner.plan());
	}

	/** Whether the player has now been told that a boulder comes next, which holds until they are mining it. */
	static boolean promise(FullState state, Step step, Step following)
	{
		boolean toBoulder = step == Step.MINE_BOULDER || step == Step.WAIT_BOULDER;
		if (following != null)
		{
			return following == Step.WAIT_BOULDER || following == Step.MINE_BOULDER;
		}
		return state.isBoulderPromised() && toBoulder && state.getHits() == 0;
	}

	/**
	 * What {@link #next} will say once the current boulder has broken.
	 *
	 * @param nextTicks how long the boulder after it takes to mine
	 * @param affordable as in the state, but with the boulder at its next stop
	 */
	static Plan afterBreak(FullState state, Outlook outlook, Plan last, int nextTicks, Predicate<Step> affordable)
	{
		int wait = state.getTicksToBreak();
		return next(state.toBuilder().stage(state.getStage() + 1).boulderReady(false).hits(0).ticksToBreak(nextTicks)
			.ticksLeft(Math.max(1, state.getTicksLeft() - wait)).affordable(affordable).build(),
			new LaterOutlook(outlook, wait), last);
	}

	/** What {@link #next} will say when it is time to stop mining before the boulder has broken. */
	static Plan afterMining(FullState state, Outlook outlook, Plan last, int wait)
	{
		return next(state.toBuilder().ticksLeft(Math.max(1, state.getTicksLeft() - wait))
			.ticksToBreak(Math.max(1, state.getTicksToBreak() - wait)).build(), new LaterOutlook(outlook, wait), last);
	}

	/**
	 * What {@link #next} will say after taking a rock or changing a chamber, or null when it is neither.
	 *
	 * @param changed the outlook with the chamber changed
	 */
	static Step afterTrip(FullState state, Outlook changed, Plan last)
	{
		Vent vent = last.getFixing();
		if (vent == null)
		{
			return null;
		}
		Step step = last.getStep();
		boolean blocked = (state.getChambers() & vent.getBit()) != 0;
		if (step == vent.getTakeRock() || step == vent.getWaitRock())
		{
			return blocked ? vent.getMine() : vent.getBlock();
		}
		if (step != vent.getBlock() && step != vent.getMine())
		{
			return null;
		}
		int[] flips = state.getFlips().clone();
		flips[vent.ordinal()]++;
		return next(state.toBuilder().chambers(state.getChambers() ^ vent.getBit()).flips(flips).caps(state.getCaps() + 1)
			.rocks(state.getRocks() - (step == vent.getBlock() ? 1 : 0)).build(), changed, last).getStep();
	}

	/** Swaps a trip there is no water for with mining, or with leaving when that is out of reach too. */
	private Plan withinWater(Plan plan)
	{
		if (plan.isLeaving() || s.isUpperFloor() || s.getPhase() != Phase.GAME
			|| s.getAffordable().test(plan.getStep()))
		{
			return plan;
		}
		boolean safe = outlook.riskWithin(NEAR) <= s.getRiskLimit();
		if (safe && s.getStage() <= BoulderTracker.STAGES && s.getAffordable().test(mineStep()))
		{
			return new Plan(mineStep(), null, 0, last.isLastBoulder(), false, "Saving water");
		}
		return leave("Only enough water to get out");
	}

	private static int seconds(int seconds)
	{
		return (int) Math.round(seconds / BrainOffVmPlugin.TICK_SECONDS);
	}

	private Plan plan()
	{
		if (s.getPhase() == Phase.OUTSIDE)
		{
			return new Plan(Step.ENTER, null, 0, false, false, null);
		}
		if (s.getPhase() == Phase.LOBBY)
		{
			return new Plan(Step.GO_TO_WEST_STAIRS, null, 0, false, false, null);
		}
		if (last.isLeaving())
		{
			return leave(last.getReason());
		}
		if (s.getTicksLeft() <= s.getLeaveTicks())
		{
			return leave("Out of time");
		}
		if (outlook.riskWithin(s.getLeaveTicks() + 5, fixUnderWay()) > s.getRiskLimit())
		{
			return leave("The mine is about to erupt");
		}
		if (s.isUpperFloor())
		{
			return step(Step.CLIMB_DOWN_WEST, null);
		}

		Vent fixing = last.getFixing();
		// The count starts over at the reset, which also makes the reason for the trip void.
		if (fixing != null && s.getFlips()[fixing.ordinal()] == last.getFixingFrom() && !crossedReset())
		{
			return change(fixing, last.getFixingFrom(), last.getReason());
		}
		return s.getTicksLeft() > RESET ? firstHalf() : secondHalf();
	}

	private Plan firstHalf()
	{
		int untilReset = s.getTicksLeft() - RESET;
		if (s.getStage() == 1 && s.getHits() == 0 && !known(Vent.B) && untilReset > 250)
		{
			return step(Step.CHECK_B, null);
		}
		Plan fix = urgentFix();
		if (fix != null)
		{
			return fix;
		}
		if (goesToReset(s) && untilReset <= resetTrip(s) || last.getStep() == Step.WAIT_RESET)
		{
			return step(Step.WAIT_RESET, null);
		}
		return mine();
	}

	private static boolean goesToReset(FullState s)
	{
		return !s.isSmallVessel() && s.getStrategy().isResetCheck();
	}

	/** How long before the reset to set off for vent A. */
	private static int resetTrip(FullState s)
	{
		boolean started = s.getHits() > 0 || s.isBoulderReady();
		if (s.getStage() < 4)
		{
			return started ? RESET_TRIP : EARLY_BEFORE_RESET;
		}
		return started ? RESET_TRIP_FROM_FOURTH : FOURTH_BEFORE_RESET;
	}

	/**
	 * How long there is left to mine the current boulder: until it breaks, or before that until the trip to vent A for
	 * the reset or time to get out. A trip because the mine is about to erupt cannot be told in advance.
	 */
	static int ticksToMove(FullState s)
	{
		int ticks = Math.min(s.getTicksToBreak(), s.getTicksLeft() - s.getLeaveTicks());
		if (s.getTicksLeft() > RESET && goesToReset(s))
		{
			ticks = Math.min(ticks, s.getTicksLeft() - RESET - resetTrip(s));
		}
		return Math.max(0, ticks);
	}

	private Plan secondHalf()
	{
		boolean fourthStarted = s.getStage() == 4 && flips(Vent.B) > 0;
		if (goesToReset(s) && s.getStage() <= 4 && !fourthStarted && s.getTicksLeft() > LAST_CHECK_A)
		{
			if (!known(Vent.A))
			{
				return step(Step.CHECK_A, null);
			}
			if (last.getStep() == Step.CHECK_A && movingAway(Vent.A) && flips(Vent.A) == 0)
			{
				return change(Vent.A, "A is " + value(Vent.A) + "% and " + direction(Vent.A));
			}
		}
		if (s.getStage() <= 3)
		{
			Plan fix = urgentFix();
			return fix != null ? fix : mine();
		}
		if (s.getStage() == 4)
		{
			// Changing B on arrival and back again on leaving keeps it near where it started: two caps that also
			// make the mine safer, whatever B turns out to be.
			if (flips(Vent.B) == 0 && isSafeToChange(Vent.B, s.getTicksToBreak()))
			{
				return change(Vent.B, "Change B now, and back when this boulder breaks");
			}
			Plan fix = urgentFix();
			return fix != null ? fix : mine();
		}
		if (s.getStage() == 5)
		{
			return last.isLastBoulder() ? mine() : beforeLastBoulder();
		}
		return afterLastBoulder();
	}

	/** The guide's timetable: cap while there is time to spare, then vents, then go for the last boulder. */
	private Plan beforeLastBoulder()
	{
		int ticks = s.getTicksLeft();
		Step previous = last.getStep();
		if (previous == Step.CHECK_C && !known(Vent.C) || previous == Step.CHECK_B && !known(Vent.B))
		{
			return step(previous, last.getReason());
		}
		if (flips(Vent.B) == 1 && s.getHits() == 0 && ticks > LAST_CAP && isSafeToChange(Vent.B, -1)
			&& (s.getCaps() < LapPlanner.MAX_CAPS || outlook.risk() > s.getRiskLimit()))
		{
			return change(Vent.B, "Change B back");
		}
		if (!s.isBoulderReady() && s.getHits() == 0 && ticks - s.getLeaveTicks() < WORTH_LAST_BOULDER)
		{
			// It would be time to leave soon after getting there, and chamber B is right here.
			return afterLastBoulder();
		}
		boolean rush = ticks >= LAST_BOULDER_MIN && ticks <= LAST_BOULDER_MAX;
		if (s.getStrategy().isExtras() && !rush && s.getCaps() < LapPlanner.MAX_CAPS && ticks > LAST_CAP)
		{
			return change(Vent.B, "Cap for points");
		}
		double risk = outlook.risk();
		if (ticks > LAST_FIX && risk > s.getRiskLimit())
		{
			Plan fix = urgentFix();
			if (fix != null)
			{
				return fix;
			}
		}
		if (s.getStrategy().isExtras() && !s.isSmallVessel() && ticks >= TIME_FOR_C && !known(Vent.C))
		{
			return step(Step.CHECK_C, "Time to spare: +50 points");
		}
		if (!known(Vent.B) && !rush && (s.getStrategy().isExtras() && ticks >= TIME_FOR_B || ticks > LAST_FIX && risk > s.getRiskLimit()))
		{
			return step(Step.CHECK_B, ticks >= TIME_FOR_B ? "Time to spare: +50 points" : "To see how safe it is");
		}
		return new Plan(mineStep(), null, 0, true, false, null);
	}

	private Plan afterLastBoulder()
	{
		int spare = s.getTicksLeft() - s.getLeaveTicks();
		if (!known(Vent.B) && spare > 10)
		{
			return step(Step.CHECK_B, "+50 points on the way out");
		}
		if (s.getCaps() < LapPlanner.MAX_CAPS && spare > SPARE_MARGIN)
		{
			return change(Vent.B, "Cap for points");
		}
		return leave("All done");
	}

	/**
	 * A trip to a chamber, but only if the mine would otherwise erupt, the trip would help, and it cannot wait until
	 * the boulder breaks.
	 */
	private Plan urgentFix()
	{
		double limit = s.isSmallVessel() ? Math.max(s.getRiskLimit(), SMALL_ACT) : s.getRiskLimit();
		double risk = danger();
		// Unchecked vents make the outlook vague, and it clears up by itself, so only act on what is likely or near.
		if (risk <= limit
			|| (s.isBoulderPromised() || risk < (s.isSmallVessel() ? SMALL_LIKELY : LIKELY))
			&& outlook.riskWithin(NEAR) <= s.getRiskLimit())
		{
			return null;
		}
		int stage = Math.min(s.getStage(), BoulderTracker.STAGES + 1) - 1;
		int breaks = s.getTicksToBreak() + (s.isBoulderReady() ? 0 : FLOAT_TICKS);
		if (s.getStage() <= BoulderTracker.STAGES)
		{
			for (Vent vent : Vent.values())
			{
				if (danger(vent.ordinal(), breaks + TRAVEL[vent.ordinal()][stage]) <= limit)
				{
					return null;
				}
			}
		}
		Vent best = null;
		double lowest = risk * 0.5;
		for (Vent vent : Vent.values())
		{
			if (vent == Vent.A && s.getStage() == BoulderTracker.STAGES)
			{
				// Too far from the last boulder. Mining until it gets dangerous is worth more.
				continue;
			}
			double after = danger(vent.ordinal(), TRAVEL[vent.ordinal()][stage]);
			if (after < lowest)
			{
				lowest = after;
				best = vent;
			}
		}
		return best == null ? null : change(best, outlook.risk() > s.getRiskLimit()
			? Math.round(outlook.risk() * 100) + "% chance of an early eruption" : "Stability would be too low at 5:00");
	}

	private double danger(int... flips)
	{
		return s.isSmallVessel() ? outlook.trouble(flips) : outlook.risk(flips);
	}

	private boolean isSafeToChange(Vent vent, int changeBackIn)
	{
		int v = vent.ordinal();
		double after = changeBackIn < 0 ? outlook.risk(v, 5) : outlook.risk(v, 5, v, 5 + changeBackIn);
		return after <= Math.max(s.getRiskLimit(), outlook.risk() + 0.02);
	}

	private Plan change(Vent vent, String reason)
	{
		return change(vent, flips(vent), reason);
	}

	/** Blocks an open chamber or mines a blocked one. */
	private Plan change(Vent vent, int from, String reason)
	{
		Step step;
		if (isBlocked(vent))
		{
			// The rock takes 15 seconds to come back, so pick it up first if it will be needed again.
			boolean again = vent == Vent.B && s.getTicksLeft() <= RESET && s.getCaps() + 1 < LapPlanner.MAX_CAPS;
			step = again && s.getRocks() == 0 && canTakeRock(vent) ? vent.getTakeRock() : vent.getMine();
		}
		else if (s.getRocks() > 0)
		{
			step = vent.getBlock();
		}
		else if (s.getFreeSlots() == 0)
		{
			step = Step.FREE_SLOT;
		}
		else
		{
			step = s.getRockAvailable()[vent.ordinal()] ? vent.getTakeRock() : vent.getWaitRock();
		}
		return new Plan(step, vent, from, last.isLastBoulder(), false, reason);
	}

	private boolean canTakeRock(Vent vent)
	{
		return s.getFreeSlots() > 0 && s.getRockAvailable()[vent.ordinal()];
	}

	private Plan mine()
	{
		return step(mineStep(), null);
	}

	private Step mineStep()
	{
		return s.isBoulderReady() ? Step.MINE_BOULDER : Step.WAIT_BOULDER;
	}

	private Plan leave(String reason)
	{
		return new Plan(s.isUpperFloor() ? Step.EXIT : Step.LEAVE, null, 0, true, true, reason);
	}

	private Plan step(Step step, String reason)
	{
		return new Plan(step, null, 0, last.isLastBoulder(), false, reason);
	}

	/** The change in progress, as the forecast wants it. */
	private int[] fixUnderWay()
	{
		return last.getFixing() == null ? new int[0] : new int[]{last.getFixing().ordinal(), 15};
	}

	private boolean crossedReset()
	{
		return s.getTicksLeft() == RESET;
	}

	private boolean known(Vent vent)
	{
		return Vent.isKnown(value(vent));
	}

	private int value(Vent vent)
	{
		return s.getVents()[vent.ordinal()];
	}

	private int flips(Vent vent)
	{
		return s.getFlips()[vent.ordinal()];
	}

	private boolean isBlocked(Vent vent)
	{
		return (s.getChambers() & vent.getBit()) != 0;
	}

	private String direction(Vent vent)
	{
		return isBlocked(vent) ? "rising" : "falling";
	}

	/**
	 * Close to 50 either way is as good as it gets. Otherwise blocked should mean low, and open high. Only ask this
	 * right after the check: the vent keeps drifting, and turning back for it later costs more than it is worth.
	 */
	private boolean movingAway(Vent vent)
	{
		int value = value(vent);
		return isBlocked(vent) ? value > 53 : value < 47;
	}
}
