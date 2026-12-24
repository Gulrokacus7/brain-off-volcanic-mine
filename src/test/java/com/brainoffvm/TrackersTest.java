package com.brainoffvm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.util.stream.Collectors;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ObjectID;
import org.junit.Test;

public class TrackersTest
{
	private static final int UNKNOWN = 127;

	/** Points as shown on the HUD in the reference video. */
	@Test
	public void rangeLineRunsAroundTheOutsideOfTheLastTile()
	{
		int[][] corners = RangeOverlay.corners(6464, 6464, 12);
		assertEquals("12 tiles each side and your own", 25 * 128, corners[1][0] - corners[0][0]);
		assertEquals(25 * 128, corners[2][1] - corners[1][1]);
		assertEquals("on the edge of a tile", 0, corners[0][0] % 128);
	}

	@Test
	public void remembersWhereTheBoulderStops()
	{
		BoulderStops stops = new BoulderStops();
		assertTrue(stops.learn(3, 3809, 10147, 7, 7));
		assertFalse(stops.learn(3, 3809, 10147, 7, 7));
		BoulderStops next = new BoulderStops();
		next.load(null);
		next.load("nonsense");
		next.load(stops.save().replaceFirst("7", "x"));
		assertEquals("damaged text changes nothing", 3805, next.get(3).getX());
		next.load(stops.save());
		assertEquals(stops.save(), next.save());
		assertEquals(3809, next.get(3).getX());
		assertEquals(null, next.get(6));
	}

	@Test
	public void countsTheVideoLap()
	{
		PointTracker t = new PointTracker();
		t.update(0, UNKNOWN, UNKNOWN, false);
		t.update(3, UNKNOWN, UNKNOWN, false);
		t.update(6, UNKNOWN, UNKNOWN, false);
		t.update(56, 28, UNKNOWN, false);
		assertTrue(t.isVentBChecked());
		assertFalse(t.isVentCChecked());
		t.update(58, 28, UNKNOWN, false);
		t.update(108, 27, 26, false);
		assertEquals(0, t.getCaps());
		for (int points : new int[]{158, 208, 258, 308, 358, 408})
		{
			t.update(points, 27, 26, true);
		}
		assertEquals(6, t.getCaps());
		assertEquals(408, t.getPoints());
	}

	private static String describe(SupplyCheck check, Mode mode, int freeSlots, boolean inside)
	{
		return check.list(mode, freeSlots, inside, new SupplyUse(), 1).stream()
			.map(l -> l.getName() + " " + l.getHave() + "/" + l.getWant() + (l.isEnough() ? "" : l.isRequired() ? "!" : "?"))
			.collect(Collectors.joining(", "));
	}

	@Test
	public void checklistComparesWithTheSuggestedSetup()
	{
		assertEquals("Pickaxe 0/1!, Free slots 1/2!, Numulite 0/30?, Food 0/3?, Prayer doses 0/4?, Stamina doses 0/2?",
			describe(new SupplyCheck(), Mode.QUICK_LAP, 1, false));

		SupplyCheck check = new SupplyCheck();
		check.item("Crystal pickaxe", null);
		check.item("Shark", new String[]{"Eat", null, null, null, "Drop"});
		check.item("Saradomin brew(4)", new String[]{"Drink"});
		check.item("Super restore(3)", new String[]{"Drink"});
		check.item("Stamina potion(1)", new String[]{"Drink"});
		check.item("Extended stamina potion(1)", new String[]{"Drink"});
		check.setPrayerLevel(70);
		check.setMaxHealth(99);
		check.setHealthNow(99);
		check.setPrayerPoints(11);
		check.setVessel(true);
		assertEquals("Pickaxe 1/1, Free slots 2/2, Heat-proof vessel 1/1, Food 5/12?, Prayer doses 3/7?,"
			+ " Stamina doses 2/4?", describe(check, Mode.FULL_GAME, 2, true));
		assertTrue(describe(check, Mode.QUICK_LAP, 2, false).contains("Numulite"));
		check.setPermanentAccess(true);
		assertFalse(describe(check, Mode.QUICK_LAP, 2, false).contains("Numulite"));
	}

	@Test
	public void goingBackInWithoutPayingMeansPermanentAccess()
	{
		AccessTracker access = new AccessTracker();
		access.carrying(100);
		// The first visit may have been paid for before we were watching.
		assertFalse(access.gameStarted());
		access.leftMine();
		access.carrying(100);
		assertTrue(access.gameStarted());

		access.leftMine();
		access.carrying(70);
		assertFalse(access.gameStarted());
		access.leftMine();
		assertEquals(false, access.message("Should you leave, Pete would expect payment again."));
		assertFalse(access.gameStarted());
		// Hopping worlds inside the mine is not a new visit.
		access.reset();
		assertFalse(access.gameStarted());
		assertEquals(true, access.message("You can now enter the Volcanic Mine. Pete will not ask you for payment again."));
		assertNull(access.message("You mine some ore."));
	}

	@Test
	public void joiningPartWayRecoversCaps()
	{
		PointTracker t = new PointTracker();
		t.update(258, 27, 26, true);
		assertEquals(3, t.getCaps());
	}

	@Test
	public void ventChecksSurviveTheReset()
	{
		PointTracker t = new PointTracker();
		t.update(108, 27, 26, false);
		t.update(108, UNKNOWN, UNKNOWN, false);
		assertTrue(t.isVentBChecked() && t.isVentCChecked());
	}

	@Test
	public void targetsAreToldApartByPosition()
	{
		int vent = ObjectID.FOSSIL_VOLCANO_HOTSPOT;
		assertEquals(Target.VENT_B, Target.of(vent, new WorldPoint(3816, 10202, 1)));
		assertEquals(Target.VENT_C, Target.of(vent, new WorldPoint(3828, 10194, 1)));
		assertNull("a vent that does nothing", Target.of(vent, new WorldPoint(3789, 10206, 1)));
		assertEquals(Target.CHAMBER_A,
			Target.of(ObjectID.FOSSIL_VOLCANO_CHAMBER, new WorldPoint(3785, 10156, 1)));
		assertEquals("centre of a 2x2 object", Target.CHAMBER,
			Target.of(ObjectID.FOSSIL_VOLCANO_CHAMBER_BLOCKED, new WorldPoint(3814, 10173, 1)));
		assertEquals(Target.STAIRS_DOWN_WEST,
			Target.of(ObjectID.FOSSIL_VOLCANO_STAIRCASE_TOP, new WorldPoint(3802, 10159, 3)));
	}

	@Test
	public void bestLapOnlyCountsFullTimedLaps()
	{
		LapStats s = new LapStats();
		assertFalse("start was missed", s.lapFinished(406, 0, true, 1));
		assertFalse("left early", s.lapFinished(108, 60, false, 2));
		assertTrue(s.lapFinished(406, 180, true, 3));
		assertFalse(s.lapFinished(406, 190, true, 4));
		assertEquals(190, s.getLastTicks());
		assertEquals(180, s.getBestTicks());
		assertEquals("1:48", StatusOverlay.clock(180));
	}

	@Test
	public void pointsPerHourUsesFinishedLaps()
	{
		LapStats s = new LapStats();
		assertEquals(0, s.pointsPerHour());
		s.lapStarted(0);
		s.lapFinished(408, 150, true, 120_000);
		s.lapStarted(125_000);
		assertEquals(12_240, s.pointsPerHour());
	}

	/** Boulders with lucky and unlucky hits, watched twenty times a second. */
	@Test
	public void countdownPassesEvenly()
	{
		java.util.Random random = new java.util.Random(7);
		int jumps = 0;
		for (int game = 0; game < 200; game++)
		{
			BoulderTracker boulder = new BoulderTracker();
			Countdown countdown = new Countdown();
			StringBuilder heard = new StringBuilder();
			int shown = -1;
			long since = 0;
			for (int tick = 1; boulder.getHits() < 41; tick++)
			{
				if (tick % 3 == 0 && random.nextInt(10) < 9)
				{
					boulder.hit(tick);
				}
				countdown.guess(boulder.getTicksToBreak(tick), tick * 600L);
				for (long now = tick * 600L; now < (tick + 1) * 600L; now += 50)
				{
					if (countdown.advance(now))
					{
						heard.append(countdown.getSeconds());
					}
					int seconds = countdown.getSeconds();
					if (seconds == shown)
					{
						continue;
					}
					if (shown > 0 && since > 0)
					{
						if (seconds != shown - 1)
						{
							jumps++;
						}
						else
						{
							assertTrue("a second lasted " + (now - since) + " ms", now - since >= 750 && now - since <= 1350);
						}
					}
					since = shown > 0 && seconds == shown - 1 ? now : 0;
					shown = seconds;
				}
			}
			assertTrue("sounds: " + heard, "321".startsWith(heard.toString()));
		}
		assertTrue("jumps in 200 boulders: " + jumps, jumps <= 20);
	}

	@Test
	public void countdownStartsAgainForTheNextBoulder()
	{
		Countdown countdown = new Countdown();
		assertEquals("nothing to show", -1, countdown.getSeconds());
		for (int boulder = 0; boulder < 2; boulder++)
		{
			countdown.guess(20, 0);
			assertEquals(12, countdown.getSeconds());
			int sounds = 0;
			for (int now = 0; now < 20000; now += 20)
			{
				sounds += countdown.advance(now) ? 1 : 0;
			}
			assertEquals(3, sounds);
			assertEquals("waits on the last second", 1, countdown.getSeconds());
			countdown.guess(-1, 20000);
			assertEquals(-1, countdown.getSeconds());
		}
	}

	@Test
	public void boulderTimeRunsDownBetweenHits()
	{
		BoulderTracker boulder = new BoulderTracker();
		int tick = 100;
		boulder.hit(tick);
		while (boulder.getHitsLeft() > 1)
		{
			int before = boulder.getTicksToBreak(tick);
			assertTrue("goes down while waiting for a hit", boulder.getTicksToBreak(tick + 2) < before);
			assertTrue("stops when no hit comes", boulder.getTicksToBreak(tick + 50) > 1);
			tick += 3;
			boulder.hit(tick);
			assertTrue("never back up after a hit", boulder.getTicksToBreak(tick) <= before);
		}
		assertEquals(3, boulder.getTicksToBreak(tick));
		assertEquals(1, boulder.getTicksToBreak(tick + 2));
		assertEquals("waits for it to break", 1, boulder.getTicksToBreak(tick + 20));
	}
}
