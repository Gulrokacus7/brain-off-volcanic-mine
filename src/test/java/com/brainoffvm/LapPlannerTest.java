package com.brainoffvm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class LapPlannerTest
{
	private static LapState.LapStateBuilder start()
	{
		return LapState.builder().phase(Phase.GAME).upperFloor(true).rockAvailable(true).freeSlots(10);
	}

	/** Plays a whole lap by obeying the planner. The rock comes back whenever it is waited for. */
	private static List<Step> play(LapState state)
	{
		List<Step> steps = new ArrayList<>();
		for (int i = 0; i < 40; i++)
		{
			Step step = LapPlanner.next(state);
			steps.add(step);
			if (step == Step.EXIT)
			{
				return steps;
			}
			LapState.LapStateBuilder b = state.toBuilder();
			switch (step)
			{
				case CLIMB_DOWN:
					b.upperFloor(false).onStartPlatform(true);
					break;
				case CLIMB_UP:
					b.upperFloor(true).onStartPlatform(false);
					break;
				case TAKE_ROCK:
					b.rocks(state.getRocks() + 1).rockAvailable(false).freeSlots(state.getFreeSlots() - 1);
					break;
				case WAIT_ROCK:
					b.rockAvailable(true);
					break;
				case CHECK_VENT_B:
					b.ventBChecked(true).onStartPlatform(false).rockAvailable(true);
					break;
				case CHECK_VENT_C:
					b.ventCChecked(true).onStartPlatform(false).rockAvailable(true);
					break;
				case BLOCK_CHAMBER:
					assertTrue("blocked twice", !state.isChamberBlocked());
					b.rocks(state.getRocks() - 1).freeSlots(state.getFreeSlots() + 1)
						.chamberBlocked(true).caps(state.getCaps() + 1);
					break;
				case MINE_CHAMBER:
					assertTrue("mined while open", state.isChamberBlocked());
					b.chamberBlocked(false).caps(state.getCaps() + 1);
					break;
				default:
					throw new AssertionError("Unexpected " + step);
			}
			state = b.build();
		}
		throw new AssertionError("Lap never finished: " + steps);
	}

	/** The order used in the reference video. */
	@Test
	public void lapMatchesTheVideo()
	{
		assertEquals(Arrays.asList(
			Step.CLIMB_DOWN, Step.TAKE_ROCK, Step.CHECK_VENT_B, Step.CHECK_VENT_C, Step.TAKE_ROCK,
			Step.BLOCK_CHAMBER, Step.MINE_CHAMBER, Step.BLOCK_CHAMBER, Step.MINE_CHAMBER,
			Step.WAIT_ROCK, Step.TAKE_ROCK, Step.BLOCK_CHAMBER, Step.MINE_CHAMBER,
			Step.CLIMB_UP, Step.EXIT), play(start().build()));
	}

	@Test
	public void lapFinishesWhenChamberStartsBlocked()
	{
		List<Step> steps = play(start().chamberBlocked(true).build());
		assertEquals(3, steps.stream().filter(s -> s == Step.MINE_CHAMBER).count());
		assertEquals(3, steps.stream().filter(s -> s == Step.BLOCK_CHAMBER).count());
	}

	@Test
	public void lapFinishesWithOneFreeSlot()
	{
		assertTrue(play(start().freeSlots(1).build()).contains(Step.EXIT));
	}

	@Test
	public void previewAgreesWithWhatHappens()
	{
		LapState s = start().upperFloor(false).onStartPlatform(true).ventBChecked(true).ventCChecked(true)
			.rockAvailable(false).rocks(1).build();
		assertEquals(Step.BLOCK_CHAMBER, LapPlanner.next(s));
		assertEquals(Step.MINE_CHAMBER, LapPlanner.afterNext(s));
	}

	@Test
	public void missedRockDoesNotSendYouBackFromTheVents()
	{
		LapState s = start().upperFloor(false).onStartPlatform(false).ventBChecked(true).build();
		assertEquals(Step.CHECK_VENT_C, LapPlanner.next(s));
	}

	@Test
	public void fullInventoryAsksForSpaceOnlyWhenStuck()
	{
		LapState.LapStateBuilder s = start().upperFloor(false).onStartPlatform(true).freeSlots(0);
		assertEquals(Step.CHECK_VENT_B, LapPlanner.next(s.build()));
		s.ventBChecked(true).ventCChecked(true);
		assertEquals(Step.FREE_SLOT, LapPlanner.next(s.build()));
		assertEquals(Step.MINE_CHAMBER, LapPlanner.next(s.chamberBlocked(true).build()));
	}

	@Test
	public void leavingOverridesEverything()
	{
		LapState s = start().upperFloor(false).mustLeave(true).build();
		assertEquals(Step.CLIMB_UP, LapPlanner.next(s));
		assertEquals(Step.EXIT, LapPlanner.next(s.toBuilder().upperFloor(true).build()));
	}

	/** Prayer hints are not allowed in combat, so nothing on the lower floor may count as safe. */
	@Test
	public void prayerReminderIsNeverShownNearTheBeasts()
	{
		for (Step step : Step.values())
		{
			assertEquals(step.name(), step == Step.EXIT || step == Step.ENTER, BrainOffVmPlugin.isSafeStep(step));
		}
	}

	@Test
	public void lobbyWaitsAtTheStairs()
	{
		assertEquals(Step.GO_TO_STAIRS, LapPlanner.next(start().phase(Phase.LOBBY).build()));
	}
}
