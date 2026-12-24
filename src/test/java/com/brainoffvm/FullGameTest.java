package com.brainoffvm;

import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Scanner;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;
import org.junit.Test;

/**
 * Plays whole games against the planner, using the game's vent and stability rules. Walking times and throws are those
 * of the real routes, worked out on the map of the mine and listed in routes.txt.
 */
public class FullGameTest
{
	private static final int GAMES = Integer.getInteger("games", 200);
	/** How much each boulder stage is worth per hit, from its chance of ore. */
	private static final double[] WORTH = {1 / 20.0, 1 / 12.0, 1 / 8.0, 1 / 5.0, 1 / 3.0};
	/** By throw cost, starting tile and place. */
	private static final Map<String, Leg> LEGS = readLegs();
	private static Strategy strategy = Strategy.POINTS;
	private static final int START_TILE = 6702;
	/** Average seen in real games at the third and fourth boulder. */
	private static final int POINTS_PER_ORE = 45;
	/** Throws that go the wrong way or have to be done again. */
	private static final double WASTED = 0.1;

	/** Things players do that the plugin did not ask for. */
	private enum Mistake
	{
		NONE,
		/** Blocks or opens a chamber that was fine. */
		WRONG_CHAMBER,
		/** Runs off to somewhere else in the mine. */
		WRONG_WAY,
		/** Does nothing for 25 seconds. */
		SLOW,
		/** Throws three times at the wrong tiles. */
		SPILL,
		/** Drops the rocks for the chambers. */
		LOST_ROCK,
		/** Has no free slot. */
		FULL_BAG,
	}

	private static class Leg
	{
		final int end;
		final int tiles;
		final int thrown;
		final int holes;

		Leg(int end, int tiles, int thrown, int holes)
		{
			this.end = end;
			this.tiles = tiles;
			this.thrown = thrown;
			this.holes = holes;
		}
	}

	private static Map<String, Leg> readLegs()
	{
		Map<String, Leg> legs = new HashMap<>();
		try (Scanner in = new Scanner(FullGameTest.class.getResourceAsStream("routes.txt"), "UTF-8"))
		{
			while (in.hasNext())
			{
				legs.put(in.next() + " " + in.next() + " " + in.next(),
					new Leg(in.nextInt(), in.nextInt(), in.nextInt(), in.nextInt()));
			}
		}
		return legs;
	}

	private static FullState mining(int ticksLeft, int stage, int toBreak, boolean small)
	{
		return FullState.builder().phase(Phase.GAME).ticksLeft(ticksLeft).leaveTicks(67).riskLimit(0.04).stage(stage)
			.boulderReady(true).hits(3).ticksToBreak(toBreak).vents(new int[]{50, 50, 50}).flips(new int[3]).caps(0)
			.rockAvailable(new boolean[]{true, true, true}).freeSlots(5).smallVessel(small).affordable(step -> true)
			.strategy(Strategy.POINTS).build();
	}

	@Test
	public void countdownEndsWhenItIsTimeToMove()
	{
		Outlook calm = new Outlook()
		{
			@Override
			public double risk(int... flips)
			{
				return 0;
			}

			@Override
			public double riskWithin(int ticks, int... flips)
			{
				return 0;
			}

			@Override
			public double trouble(int... flips)
			{
				return 0;
			}
		};
		assertEquals("the boulder breaks first", 40, FullPlanner.ticksToMove(mining(800, 2, 40, false)));
		for (int stage : new int[]{2, 3, 4})
		{
			countDown(calm, 620, stage, false);
		}
		countDown(calm, 130, 5, false);
		countDown(calm, 130, 5, true);
	}

	/** Mines a boulder that never breaks until told to go, and checks the countdown against that all the way. */
	private static void countDown(Outlook outlook, int from, int stage, boolean small)
	{
		int end = from - FullPlanner.ticksToMove(mining(from, stage, 1000, small));
		Plan plan = new Plan(Step.MINE_BOULDER, null, 0, stage == 5, false, null);
		for (int t = from; t > end; t--)
		{
			FullState state = mining(t, stage, 1000, small);
			assertEquals("counts down evenly", t - end, FullPlanner.ticksToMove(state));
			plan = FullPlanner.next(state, outlook, plan);
			assertEquals("still mining stage " + stage + " at " + t, Step.MINE_BOULDER, plan.getStep());
		}
		int ahead = 10;
		assertNotEquals("shown in advance", Step.MINE_BOULDER,
			FullPlanner.afterMining(mining(end + ahead, stage, 1000, small), outlook, plan, ahead).getStep());
		assertNotEquals("time to go from stage " + stage, Step.MINE_BOULDER,
			FullPlanner.next(mining(end, stage, 1000, small), outlook, plan).getStep());
	}

	private static class Game
	{
		final Random random;
		final double ticksPerHit;
		/** Ticks the shown clock is behind the real one. */
		final int clockError;
		int tile = START_TILE;
		int ticksLeft = 1000;
		int water;
		final boolean small;
		boolean stranded;
		int v;
		int chambers;
		int stability = 50;
		int points;
		int caps;
		int rocks;
		int stage = 1;
		int hits;
		int floatUntil = Integer.MAX_VALUE;
		final int[] shown = {127, 127, 127};
		final int[] rockBack = {9999, 9999, 9999};
		boolean out;
		boolean erupted;
		int leftAt;
		int trips;
		int detours;
		/** Times it went back to vent A after having called it fine. */
		int turnedBack;
		double ore;
		/** Ticks spent mining a boulder. */
		int mined;
		final List<String> log = new ArrayList<>();
		Mistake mistake = Mistake.NONE;
		int mistakes;
		int busyUntil = Integer.MAX_VALUE;
		int freeSlots = 5;
		int guessedFor;
		Step tripStep;
		Step tripGuess;
		Step firstGuess;
		int guesses;
		int wrongGuesses;

		Game(long seed, double ticksPerHit, int clockError, int water)
		{
			this.water = water;
			small = water < 70;
			random = new Random(seed);
			this.ticksPerHit = ticksPerHit;
			this.clockError = clockError;
			v = VentModel.pack(roll(30, 70), roll(30, 70), roll(30, 70));
			chambers = random.nextInt(8);
		}

		int roll(int min, int max)
		{
			return min + random.nextInt(max - min + 1);
		}

		void play()
		{
			VentTracker tracker = new VentTracker();
			BoulderTracker boulder = new BoulderTracker();
			boulder.objectSeen(ObjectID.FOSSIL_MINING_BOULDER_ATTACHED);
			Plan plan = Plan.START;
			Step doing = null;
			int arrive = 0;
			int target = 0;
			boolean upper = false;
			boolean promised = false;
			// Its own dice, so that the same seed is the same mine with and without mistakes.
			Random slips = new Random(random.nextLong());
			for (int t = 1000; t > 0 && !out; t--)
			{
				world(t);
				if (stability <= 0)
				{
					erupted = true;
					log.add(t + " ERUPTED " + plan);
					return;
				}
				if (t == floatUntil)
				{
					boulder.objectSeen(ObjectID.FOSSIL_MINING_BOULDER_ATTACHED + stage - 1);
					floatUntil = Integer.MAX_VALUE;
				}
				if (mistake != Mistake.NONE && t < 990 && t > 80 && slips.nextInt(910) < mistakes)
				{
					log.add(t + " MISTAKE " + mistake + ", water " + water);
					if (blunder(slips, t))
					{
						doing = null;
					}
				}
				int clock = t + clockError;
				ticksLeft = clock;
				tracker.tick(clock, stability, chambers, shown(0), shown(1), shown(2));
				Outlook outlook = new Forecast(tracker.getModel(), chambers, stability, clock);
				FullState state = FullState.builder().phase(Phase.GAME).upperFloor(upper).ticksLeft(clock)
					.leaveTicks(67).riskLimit(0.04).stage(boulder.getStage()).boulderReady(boulder.isReady())
					.hits(boulder.getHits()).ticksToBreak(boulder.getTicksToBreak())
					.vents(new int[]{shown(0), shown(1), shown(2)}).chambers(chambers).flips(tracker.getFlips())
					.caps(caps).rocks(rocks).freeSlots(freeSlots).smallVessel(small).affordable(this::isAffordable)
					.rockAvailable(new boolean[]{t <= rock(0), t <= rock(1), t <= rock(2)}).boulderPromised(promised).strategy(strategy).build();
				plan = FullPlanner.next(state, outlook, plan);
				Step step = plan.getStep();
				if (tripStep != null && step != tripStep && !tripStep.getTargets().equals(step.getTargets()))
				{
					guesses++;
					if (!same(tripGuess, step))
					{
						wrongGuesses++;
						log.add(t + " EXPECTED " + tripGuess + " NOT " + step + " after " + tripStep);
					}
				}
				Step trip = plan.getFixing() == null ? null : FullPlanner.afterTrip(state, new Forecast(tracker.getModel(),
					chambers ^ plan.getFixing().getBit(), stability, clock), plan);
				tripStep = trip == null ? null : step;
				tripGuess = trip;
				Step following = trip;
				if (step == Step.MINE_BOULDER && boulder.isReady() && boulder.getTicksToBreak() <= 25)
				{
					Step guess = guess(state, outlook, plan, boulder);
					following = guess;
					if (guessedFor != stage)
					{
						guessedFor = stage;
						firstGuess = guess;
					}
				}
				else if (guessedFor > 0 && stage == guessedFor + 1)
				{
					guessedFor = 0;
					guesses++;
					if (!same(firstGuess, step))
					{
						wrongGuesses++;
						log.add(t + " EXPECTED " + firstGuess + " NOT " + step + " " + plan.getReason());
					}
				}
				promised = FullPlanner.promise(state, step, following);
				if (t > busyUntil)
				{
					continue;
				}
				busyUntil = Integer.MAX_VALUE;
				if (step != doing)
				{
					boolean toA = plan.getFixing() == Vent.A && !(plan.getReason() + "").matches(".*(eruption|Stability).*");
					boolean atA = doing == null || doing == Step.CHECK_A || doing == Step.TAKE_ROCK_A
						|| doing == Step.WAIT_ROCK_A || doing == Step.BLOCK_A || doing == Step.MINE_A || doing == Step.FREE_SLOT;
					if (toA && doing == Step.BLOCK_A)
					{
						log.add(t + " LOST THE ROCK AT A");
					}
					turnedBack += toA && !atA ? 1 : 0;
					log.add(t + " " + step + " w" + water + " " + stability + "% " + plan.getReason());
					trips++;
					if (doing == Step.MINE_BOULDER && boulder.isReady() && !plan.isLeaving() && t != 500)
					{
						detours++;
					}
					doing = step;
					arrive = t - walk(step);
					if (water < 0)
					{
						stranded = true;
						log.add(t + " NO WATER");
						return;
					}
				}
				if (t > arrive)
				{
					continue;
				}
				act(step, t, boulder);
			}
		}

		/** What the preview shows for once this boulder breaks. */
		Step guess(FullState state, Outlook outlook, Plan plan, BoulderTracker boulder)
		{
			if (Boolean.getBoolean("oldGuess"))
			{
				return FullPlanner.next(state.toBuilder().stage(boulder.getStage() + 1).boulderReady(false).hits(0)
					.ticksLeft(Math.max(1, state.getTicksLeft() - boulder.getTicksToBreak())).build(), outlook, plan).getStep();
			}
			return FullPlanner.afterBreak(state, outlook, plan, boulder.getTicksForNext(), this::isAffordable).getStep();
		}

		static boolean same(Step a, Step b)
		{
			return a == b || isBoulder(a) && isBoulder(b);
		}

		static boolean isBoulder(Step step)
		{
			return step == Step.MINE_BOULDER || step == Step.WAIT_BOULDER;
		}

		/** Returns whether the player has to walk to the current step again. */
		boolean blunder(Random slips, int t)
		{
			switch (mistake)
			{
				case WRONG_CHAMBER:
					chambers ^= 1 << slips.nextInt(3);
					points += caps < 6 ? 50 : 0;
					caps = Math.min(6, caps + 1);
					return false;
				case WRONG_WAY:
					String[] places = {"VENT_A", "VENT_B", "VENT_C", "ROCK_A", "ROCK_C", "BOULDER_1", "BOULDER_5"};
					Leg leg = leg(tile, places[slips.nextInt(places.length)], 4);
					// Notices half way, or as soon as there is no more water to get there.
					int ticks = leg.tiles / 2 + 5 + leg.thrown;
					if (leg.thrown > water - 3)
					{
						busyUntil = t - 10;
						return true;
					}
					tile = leg.end;
					water -= leg.thrown;
					busyUntil = t - ticks;
					return true;
				case SLOW:
					busyUntil = t - 42;
					return false;
				case SPILL:
					water = Math.max(0, water - 3);
					return false;
				case LOST_ROCK:
					rocks = 0;
					return false;
				default:
					freeSlots = 0;
					return false;
			}
		}

		int rock(int i)
		{
			return rockBack[i];
		}

		int shown(int i)
		{
			return shown[i] == 127 ? 127 : VentModel.value(v, Vent.values()[i]);
		}

		void world(int t)
		{
			if (t == 500)
			{
				v = VentModel.pack(roll(25, 75), roll(25, 75), roll(25, 75));
				shown[0] = shown[1] = shown[2] = 127;
			}
			else if (t < 1000 && t % 10 == 0)
			{
				v = VentModel.move(v, chambers);
			}
			if (t < 1000 && t % 25 == 0 && t >= 75 && random.nextInt(30) != 0)
			{
				stability = Math.min(100, stability + VentModel.stabilityChange(v) + random.nextInt(2));
			}
			if (t == 50)
			{
				stability = 5;
			}
		}

		Leg leg(int from, String place, int cost)
		{
			return LEGS.get(cost + " " + from + " " + place);
		}

		boolean isAffordable(Step step)
		{
			String place = place(step);
			if (place == null)
			{
				return true;
			}
			Leg there = leg(tile, place, RouteFinder.throwCost(water, ticksLeft));
			return water >= BrainOffVmPlugin.SPARE_WATER + there.thrown + leg(there.end, "STAIRS", RouteFinder.SAVING_THROW_COST).thrown;
		}

		/** Ticks to get there, with time to react and to line up each throw. */
		int walk(Step step)
		{
			String place = place(step);
			if (place == null)
			{
				return 1;
			}
			Leg leg = leg(tile, place, step == Step.LEAVE ? RouteFinder.SAVING_THROW_COST : RouteFinder.throwCost(water, ticksLeft));
			tile = leg.end;
			for (int i = 0; i < leg.thrown; i++)
			{
				water -= random.nextDouble() < WASTED ? 2 : 1;
			}
			return leg.tiles <= 3 ? 1 : leg.tiles / 2 + 5 + leg.thrown + 5 * leg.holes + (step == Step.LEAVE ? 20 : 0);
		}

		String place(Step step)
		{
			if (step == Step.MINE_BOULDER || step == Step.WAIT_BOULDER)
			{
				return "BOULDER_" + Math.min(stage, 5);
			}
			if (step == Step.LEAVE)
			{
				return "STAIRS";
			}
			if (step.getTargets().isEmpty() || step == Step.CLIMB_DOWN_WEST)
			{
				return null;
			}
			String name = step.getTargets().get(0).name();
			return name.equals("ROCK") || name.equals("CHAMBER") ? name + "_B" : name;
		}

		void act(Step step, int t, BoulderTracker boulder)
		{
			switch (step)
			{
				case CHECK_A:
					check(0);
					return;
				case CHECK_B:
					check(1);
					return;
				case CHECK_C:
					check(2);
					return;
				case FREE_SLOT:
					freeSlots = 5;
					return;
				case WAIT_RESET:
				case WAIT_BOULDER:
				case WAIT_ROCK:
				case WAIT_ROCK_A:
				case WAIT_ROCK_C:
					return;
				case MINE_BOULDER:
					mined++;
					if (random.nextDouble() < 1 / ticksPerHit)
					{
						boulder.hit(t);
						ore += WORTH[stage - 1];
						points += 2;
						if (++hits >= (stage == 5 ? 61 : 41))
						{
							hits = 0;
							points += stage == 5 ? 100 : 0;
							boulder.objectGone(ObjectID.FOSSIL_MINING_BOULDER_ATTACHED + stage - 1);
							boulder.npcSeen(NpcID.FOSSIL_MINING_BOULDER_ATTACHED_BREAKING + 2 * (stage - 1));
							stage++;
							floatUntil = stage <= 5 ? t - 12 : Integer.MAX_VALUE;
						}
					}
					return;
				case LEAVE:
					out = true;
					leftAt = t;
					log.add(t + " OUT " + points);
					return;
				default:
					chamber(step, t);
			}
		}

		void check(int vent)
		{
			if (shown[vent] == 127)
			{
				shown[vent] = 0;
				points += 50;
			}
		}

		void chamber(Step step, int t)
		{
			for (Vent vent : Vent.values())
			{
				if (step == vent.getTakeRock())
				{
					rocks++;
					rockBack[vent.ordinal()] = t - 25;
				}
				else if (step == vent.getBlock() || step == vent.getMine())
				{
					assertEquals(step == vent.getMine(), (chambers & vent.getBit()) != 0);
					assertTrue("rounds of " + step, step == vent.getMine() || rocks > 0);
					rocks -= step == vent.getBlock() ? 1 : 0;
					chambers ^= vent.getBit();
					points += caps < 6 ? 50 : 0;
					caps = Math.min(6, caps + 1);
				}
			}
		}
	}

	private static double[] play(double ticksPerHit, int clockError, int water)
	{
		return play(ticksPerHit, clockError, water, Mistake.NONE, 0);
	}

	private static double[] play(double ticksPerHit, int clockError, int water, Mistake mistake, int mistakes)
	{
		int stranded = 0;
		int late = 0;
		int turnedBack = 0;
		int waterLeft = 0;
		int erupted = 0;
		long points = 0;
		int finished = 0;
		int caps = 0;
		int full = 0;
		int trips = 0;
		int detours = 0;
		double ore = 0;
		double squares = 0;
		long walks = 0;
		long mined = 0;
		List<Game> games = IntStream.range(0, GAMES).parallel().mapToObj(seed ->
		{
			Game game = new Game(seed + Integer.getInteger("seed", 0), ticksPerHit, clockError, water);
			game.mistake = mistake;
			game.mistakes = mistakes;
			game.play();
			return game;
		}).collect(Collectors.toList());
		for (int seed = 0; seed < GAMES; seed++)
		{
			Game game = games.get(seed);
			ore += game.ore;
			squares += Math.pow(game.points + POINTS_PER_ORE * game.ore, 2);
			walks += game.trips;
			mined += game.mined;
			if (Boolean.getBoolean("why"))
			{
				String leave = game.log.stream().filter(l -> l.contains(" LEAVE ")).findFirst().orElse("0 none");
				System.out.println("WHY " + water + " " + leave.replaceAll("^\\d+ LEAVE w\\d+ \\d+% ", "") + " stage " + Math.min(5, game.stage));
			}
			assertTrue("never stuck inside: " + game.log, game.out || game.erupted || game.stranded
				|| mistake != Mistake.NONE);
			late += game.out || game.erupted || game.stranded ? 0 : 1;
			stranded += game.stranded ? 1 : 0;
			waterLeft += Math.max(0, game.water);
			erupted += game.erupted ? 1 : 0;
			points += game.points;
			finished += game.stage > 5 ? 1 : 0;
			caps += game.caps;
			full += game.leftAt <= 75 || game.stage > 5 ? 1 : 0;
			trips = Math.max(trips, game.trips);
			detours += game.detours;
			turnedBack += game.turnedBack;
			if (Boolean.getBoolean("showBad") && game.log.stream().anyMatch(l -> l.contains("LOST THE ROCK")))
			{
				System.out.println("LOST " + seed + " " + game.log.subList(0, Math.min(9, game.log.size())));
			}
			if (seed < Integer.getInteger("showGames", 0) || (game.erupted || game.stranded || !game.out)
				&& Boolean.getBoolean("showBad"))
			{
				System.out.println("GAME " + seed + "\n  " + String.join("\n  ", game.log));
			}
		}
		System.out.printf(mistakes + "x " + mistake + ", turned back " + turnedBack + ", water %d (%d left), hit every %.1f, clock %+d: erupted %d/%d, stranded " + stranded + ", too late " + late + ", points %d, last boulder done %d%%, caps %.1f,"
				+ " stayed to the end %d%%, most steps %d, fixes while mining %.2f, ore %.1f, score %.0f, spread %.0f, walks %.1f, mining %.0f%%%n", water, waterLeft / GAMES, ticksPerHit, clockError, erupted, GAMES,
			points / GAMES, finished * 100 / GAMES, (double) caps / GAMES, full * 100 / GAMES, trips,
			(double) detours / GAMES, ore / GAMES, (points + POINTS_PER_ORE * ore) / GAMES,
			Math.sqrt(Math.max(0, squares / GAMES - Math.pow((points + POINTS_PER_ORE * ore) / GAMES, 2))), (double) walks / GAMES,
			mined / 10.0 / GAMES);
		return new double[]{(double) erupted / GAMES, (double) full / GAMES, (double) caps / GAMES,
			(double) stranded / GAMES, turnedBack, (double) walks / GAMES, (points + POINTS_PER_ORE * ore) / GAMES};
	}

	@Test
	public void survivesFullGames()
	{
		for (int water : new int[]{35, 70})
		{
			for (double ticksPerHit : new double[]{2.9, 3.3, 5})
			{
				double[] result = play(ticksPerHit, 0, water);
				assertTrue("eruptions", result[0] <= 0.01);
				assertTrue("runs out of water", result[3] <= 0.01);
			}
		}
	}

	/** Never going to A must be as safe, and is only worth offering when it means less running. */
	@Test
	public void lessRunningIsAsSafe()
	{
		try
		{
			for (int water : new int[]{35, 70})
			{
				strategy = Strategy.POINTS;
				double[] all = play(3.3, 0, water);
				strategy = Strategy.RELAXED;
				double[] relaxed = play(3.3, 0, water);
				assertTrue("eruptions", relaxed[0] <= 0.01);
				assertTrue("runs out of water", relaxed[3] <= 0.01);
				assertTrue("fewer trips: " + relaxed[5] + " of " + all[5], relaxed[5] < all[5] * 0.9);
				assertTrue("nearly the points: " + relaxed[6] + " of " + all[6], relaxed[6] > all[6] * 0.93);
			}
		}
		finally
		{
			strategy = Strategy.POINTS;
		}
	}

	@Test
	public void recoversFromMistakes()
	{
		String only = System.getProperty("mistake", "");
		for (Mistake mistake : Mistake.values())
		{
			if (!only.isEmpty() && !only.equals(mistake.name()))
			{
				continue;
			}
			for (int water : new int[]{35, 70})
			{
				double[] result = play(3.3, 0, water, mistake, Integer.getInteger("mistakes", 2));
				assertTrue("eruptions with " + mistake, result[0] <= 0.02);
				assertTrue("runs out of water with " + mistake, result[3] <= 0.05);
				assertEquals("changes its mind about vent A", 0, result[4], 0);
			}
		}
	}

	@Test
	public void copesWithAClockThatIsOut()
	{
		for (int error : new int[]{-2, -1, 1, 2})
		{
			assertTrue("clock " + error, play(2.9, error, 70)[0] <= 0.01);
		}
	}

	@Test
	public void modelNeverRulesOutTheTruth()
	{
		for (int seed = 0; seed < 200; seed++)
		{
			Random random = new Random(seed);
			VentTracker tracker = new VentTracker();
			int v = VentModel.pack(30 + random.nextInt(41), 30 + random.nextInt(41), 30 + random.nextInt(41));
			int chambers = random.nextInt(8);
			int stability = 50;
			int changed = 1000;
			for (int t = 1000; t > 505; t--)
			{
				if (t < 1000 && t % 10 == 0)
				{
					v = VentModel.move(v, chambers);
				}
				if (t < 1000 && t % 25 == 0)
				{
					stability = Math.min(100, stability + VentModel.stabilityChange(v) + random.nextInt(2));
					if (stability <= 0)
					{
						break;
					}
				}
				if (random.nextInt(60) == 0 && changed - t > 8)
				{
					changed = t;
					chambers ^= 1 << random.nextInt(3);
				}
				tracker.tick(t, stability, chambers, 127, t < 900 ? VentModel.value(v, Vent.B) : 127, 127);
				if (t % 10 == 5)
				{
					assertTrue("seed " + seed + " at " + t, contains(tracker.getModel(), v));
				}
			}
		}
	}

	private static boolean contains(VentModel model, int v)
	{
		return IntStream.range(0, model.size()).anyMatch(i -> model.get(i) == v);
	}

	@Test
	public void ventRulesMatchTheGuide()
	{
		assertEquals("all at 50", 23, VentModel.stabilityChange(VentModel.pack(50, 50, 50)));
		assertEquals("all at the edge", -25, VentModel.stabilityChange(VentModel.pack(0, 100, 0)));
		assertEquals("A and B hold C still", VentModel.pack(51, 50, 30),
			VentModel.move(VentModel.pack(50, 50, 30), Vent.A.getBit() | Vent.B.getBit()));
		assertEquals(VentModel.pack(28, 28, 28), VentModel.move(VentModel.pack(30, 30, 30), 0));
	}

	@Test
	public void boulderStagesFollowTheIds()
	{
		BoulderTracker b = new BoulderTracker();
		b.objectSeen(ObjectID.FOSSIL_MINING_BOULDER_ATTACHED);
		b.npcSeen(NpcID.FOSSIL_MINING_BOULDER_ATTACHED_BREAKING);
		b.npcSeen(NpcID.FOSSIL_MINING_BOULDER_GIANT_FLOATING);
		assertEquals(2, b.getStage());
		assertFalse(b.isReady());
		b.objectSeen(ObjectID.FOSSIL_MINING_BOULDER_GIANT);
		b.npcSeen(NpcID.FOSSIL_MINE_LAVABEAST);
		assertEquals(2, b.getStage());
		b.objectSeen(ObjectID.FOSSIL_MINING_BOULDER_SMALL);
		b.npcSeen(NpcID.FOSSIL_MINING_BOULDER_SMALL_BREAKING);
		assertEquals(6, b.getStage());
		assertTrue(BoulderTracker.isHitMessage("You chip off a part of the boulder."));
	}

	@Test
	public void everyClickStepPointsSomewhere()
	{
		for (Vent vent : Vent.values())
		{
			for (Step step : new Step[]{vent.getCheck(), vent.getTakeRock(), vent.getBlock(), vent.getMine()})
			{
				assertNotNull(step.getTargets().get(0).getLocation());
			}
		}
	}

	@Test
	public void previewMatchesWhatComesNext()
	{
		for (int water : new int[]{35, 70})
		{
			int guesses = 0;
			int wrong = 0;
			for (int seed = 0; seed < 100; seed++)
			{
				Game game = new Game(seed, 3.3, 0, water);
				game.play();
				guesses += game.guesses;
				wrong += game.wrongGuesses;
				if (Boolean.getBoolean("showGuesses"))
				{
					game.log.stream().filter(l -> l.contains("EXPECTED")).forEach(System.out::println);
				}
			}
			System.out.printf("PREVIEW water %d: %d of %d wrong%n", water, wrong, guesses);
			assertTrue(wrong + " of " + guesses + " previews were wrong", guesses > 100 && wrong * 20 < guesses);
		}
	}
}
