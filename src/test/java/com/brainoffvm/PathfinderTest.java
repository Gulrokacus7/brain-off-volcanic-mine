package com.brainoffvm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.api.CollisionDataFlag;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

public class PathfinderTest
{
	/** The move that goes south. */
	private static final int SOUTH = 2;
	private static final int WEST = 0;
	private static final Set<Integer> NO_LAVA = Collections.emptySet();

	/** Rows are listed north first. '#' is blocked, '~' is lava that can be hardened. */
	private static int[][] map(Set<Integer> lava, String... rows)
	{
		int[][] flags = new int[rows[0].length()][rows.length];
		for (int row = 0; row < rows.length; row++)
		{
			int y = rows.length - 1 - row;
			for (int x = 0; x < rows[row].length(); x++)
			{
				char c = rows[row].charAt(x);
				if (c != '.')
				{
					flags[x][y] = CollisionDataFlag.BLOCK_MOVEMENT_OBJECT;
				}
				if (c == '~')
				{
					lava.add(Pathfinder.pack(x, y));
				}
			}
		}
		return flags;
	}

	private static int t(int x, int y)
	{
		return Pathfinder.pack(x, y);
	}

	@Test
	public void crossesLavaOnlyWhenAllowed()
	{
		Set<Integer> lava = new HashSet<>();
		int[][] flags = map(lava, "...", "#~#", "...");
		Set<Integer> goal = Collections.singleton(t(1, 2));
		assertTrue(Pathfinder.find(flags, t(1, 0), goal, NO_LAVA, Pathfinder.NOWHERE).isEmpty());
		assertEquals(Arrays.asList(t(1, 0), t(1, 1), t(1, 2)), Pathfinder.find(flags, t(1, 0), goal, lava, Pathfinder.NOWHERE));
	}

	/** Water is thrown straight ahead, so lava is never entered or left at an angle. */
	@Test
	public void lavaIsCrossedInAStraightLine()
	{
		Set<Integer> lava = new HashSet<>();
		int[][] flags = map(lava, "...", "#~#", "...");
		List<Integer> path = Pathfinder.find(flags, t(0, 0), Collections.singleton(t(2, 2)), lava, Pathfinder.NOWHERE);
		assertEquals(Arrays.asList(t(0, 0), t(1, 0), t(1, 1), t(1, 2), t(2, 2)), path);
	}

	/** The last step before the lava is in the direction of the throw, so there is no need to turn. */
	@Test
	public void arrivesFacingTheThrow()
	{
		Set<Integer> lava = new HashSet<>();
		int[][] flags = map(lava, "....", "~~~~", "....", "....", "....");
		List<Integer> path = cheapest(flags, t(0, 1), t(3, 4), lava, Collections.emptyMap());
		int first = path.indexOf(path.stream().filter(lava::contains).findFirst().get());
		assertEquals(Pathfinder.x(path.get(first)), Pathfinder.x(path.get(first - 1)));
		assertEquals(Pathfinder.x(path.get(first)), Pathfinder.x(path.get(first - 2)));
	}

	/** Along a wide goal any spot is as good, but the one already on screen must stay put as you walk to it. */
	@Test
	public void crossingDoesNotMoveWhileYouApproach()
	{
		Set<Integer> lava = new HashSet<>();
		int[][] flags = map(lava, "..........", "~~~~~~~~~~", "..........", "..........", "..........", "..........");
		Set<Integer> goals = new HashSet<>();
		for (int x = 0; x < 10; x++)
		{
			goals.add(t(x, 5));
		}
		List<Integer> first = follow(flags, t(2, 0), goals, lava, NO_LAVA);
		int crossing = first.stream().filter(lava::contains).findFirst().get();
		for (int wander : new int[]{t(3, 1), t(4, 2), t(5, 2), t(5, 3)})
		{
			List<Integer> again = follow(flags, wander, goals, lava, new HashSet<>(first));
			assertTrue("from " + Pathfinder.x(wander), again.contains(crossing));
		}
		assertFalse("far away it is better to change", follow(flags, t(9, 3), Collections.singleton(t(9, 5)), lava,
			new HashSet<>(Arrays.asList(t(0, 3), t(0, 4), t(0, 5)))).contains(t(0, 4)));
	}

	private static List<Integer> follow(int[][] flags, int from, Set<Integer> goals, Set<Integer> lava,
		Set<Integer> shown)
	{
		return Pathfinder.findCheapest(flags, from, goals, lava, Collections.emptyMap(), Collections.emptyMap(),
			Pathfinder.THROW_COST, shown, Collections.emptySet(), Pathfinder.NOWHERE);
	}

	@Test
	public void walksStraightRatherThanZigzag()
	{
		int[][] flags = map(new HashSet<>(), "......", "......", "......");
		assertTrue(cheapest(flags, t(0, 1), t(5, 1), NO_LAVA, Collections.emptyMap()).stream()
			.allMatch(tile -> Pathfinder.y(tile) == 1));
	}

	@Test
	public void facesTheLavaToThrowAt()
	{
		LocalPoint stand = point(10, 10);
		Route route = new Route(null, Arrays.asList(point(8, 9), point(9, 10), stand, point(11, 10)), stand, 0,
			Collections.singletonList(point(11, 10)), Collections.singletonList(stand), Collections.emptySet());
		assertEquals("east", route.getFacing());
	}

	@Test
	public void pivotIsWhereTheRunUpStarts()
	{
		LocalPoint stand = point(10, 10);
		LocalPoint lava = point(11, 10);
		assertEquals(Collections.singletonMap(point(8, 10), "east"),
			throwFrom(stand, lava, point(6, 8), point(7, 9), point(8, 10), point(9, 10), stand, lava).getPivots());
		assertTrue("already lined up",
			throwFrom(stand, lava, point(8, 10), point(9, 10), stand, lava).getPivots().isEmpty());
		assertTrue("no room for a run-up",
			throwFrom(stand, lava, point(8, 8), point(9, 9), stand, lava).getPivots().isEmpty());
	}

	@Test
	public void dotIsOnTheThrowingTileWhenOneClickIsEnough()
	{
		LocalPoint stand = point(10, 10);
		LocalPoint lava = point(11, 10);
		Route route = new Route(null, Arrays.asList(point(6, 8), point(7, 9), point(8, 10), point(9, 10), stand, lava),
			stand, 0, Collections.singletonList(lava), Collections.singletonList(stand),
			Collections.singleton(stand));
		assertEquals(Collections.singletonMap(stand, ""), route.getPivots());
	}

	@Test
	public void knowsWhichWayAClickLeavesYouFacing()
	{
		int[][] flags = map(new HashSet<>(), "......", "......", "......", "......");
		assertTrue("straight run", Pathfinder.arrivesFacing(flags, t(0, 1), t(4, 1), t(5, 1)));
		assertTrue("one step", Pathfinder.arrivesFacing(flags, t(3, 1), t(4, 1), t(5, 1)));
		assertFalse("already there", Pathfinder.arrivesFacing(flags, t(4, 1), t(4, 1), t(5, 1)));
		assertFalse("comes from the side", Pathfinder.arrivesFacing(flags, t(4, 3), t(4, 1), t(5, 1)));
		assertFalse("diagonal", Pathfinder.arrivesFacing(flags, t(2, 3), t(4, 1), t(5, 1)));
	}

	/** Mining from the end of a hardened strip, with a wide bank to walk back to. */
	@Test
	public void turnsOnSolidGroundRatherThanOnHardenedLava()
	{
		Set<Integer> lava = new HashSet<>();
		int[][] flags = map(lava, ".....", ".....", ".....", "~~~~~", "~~~~~", "~~~~~");
		Set<Integer> hardened = new HashSet<>(Arrays.asList(t(1, 1), t(1, 2)));
		lava.removeAll(hardened);
		hardened.forEach(tile -> flags[Pathfinder.x(tile)][Pathfinder.y(tile)] = 0);
		List<Integer> path = Pathfinder.findCheapest(flags, t(1, 1), Collections.singleton(t(2, 1)), lava,
			Collections.emptyMap(), Collections.emptyMap(), Pathfinder.THROW_COST, Collections.emptySet(), hardened, SOUTH);
		assertEquals("throws along the column beside it", Arrays.asList(t(2, 2), t(2, 1)),
			path.stream().filter(lava::contains).collect(Collectors.toList()));
		int first = path.indexOf(t(2, 2));
		assertEquals("from the bank", t(2, 3), (int) path.get(first - 1));

		assertEquals("straight on needs no turn", Arrays.asList(t(1, 1), t(1, 0)),
			Pathfinder.findCheapest(flags, t(1, 1), Collections.singleton(t(1, 0)), lava, Collections.emptyMap(),
				Collections.emptyMap(), Pathfinder.THROW_COST, Collections.emptySet(), hardened, SOUTH));
	}

	/** The end of a real game: the last boulder, with solid ground to its south east and the tile you mine from melting. */
	@Test
	public void goesBackToSolidGroundRatherThanFurtherOut()
	{
		Set<Integer> lava = new HashSet<>();
		int[][] flags = map(lava, "~##~~~", "~##~~~", "~~~...", "~~~...", "~~~...");
		int stand = t(2, 2);
		lava.remove(stand);
		flags[2][2] = 0;
		Set<Integer> goals = new HashSet<>(Arrays.asList(t(1, 2), t(3, 3), t(3, 4), t(0, 3), t(0, 4)));
		List<Integer> path = Pathfinder.findCheapest(flags, stand, goals, lava, Collections.emptyMap(),
			Collections.emptyMap(), Pathfinder.THROW_COST, Collections.emptySet(), Collections.singleton(stand), WEST);
		assertEquals(Arrays.asList(stand, t(3, 2), t(3, 1), t(3, 2), t(3, 3)), path);
	}

	@Test
	public void findsGroundNearSomethingPastTheEdgeOfTheMap()
	{
		Set<Integer> lava = new HashSet<>();
		int[][] flags = map(lava, "..~", "...", "...", "...");
		assertEquals(Collections.emptySet(), Pathfinder.around(flags, 1, 9, 5, lava));
		assertEquals(new HashSet<>(Arrays.asList(t(0, 3), t(1, 3))), Pathfinder.around(flags, 1, 9, 6, lava));
	}

	@Test
	public void goesUpTheWestSideToWhatIsNotLoadedYet()
	{
		WorldPoint south = new WorldPoint(3804, 10119, 1);
		WorldPoint hole = Target.HOLE_CENTRE_WEST.getLocation();
		assertEquals(hole, RouteFinder.aim(south, Target.CHAMBER.getLocation()));
		assertEquals(hole, RouteFinder.aim(south, Target.VENT_A.getLocation()));
		assertEquals("level with the stairs", Target.CHAMBER_A.getLocation(),
			RouteFinder.aim(south, Target.CHAMBER_A.getLocation()));
		assertEquals("already up there", Target.CHAMBER.getLocation(),
			RouteFinder.aim(new WorldPoint(3801, 10160, 1), Target.CHAMBER.getLocation()));
	}

	/** On the right tile but facing along the lava: the vessel would do nothing, so the turn has to come first. */
	@Test
	public void turnsBeforeUsingTheVessel()
	{
		LocalPoint stand = point(10, 10);
		LocalPoint back = point(10, 9);
		LocalPoint lava = point(10, 11);
		Route turning = throwFrom(stand, lava, stand, back, stand, lava);
		assertFalse(turning.isAtLava());
		assertEquals(back, turning.getTurn());
		assertEquals("north", turning.getFacing());

		Route stepping = throwFrom(stand, lava, back, stand, lava);
		assertFalse(stepping.isAtLava());
		assertNull(stepping.getTurn());

		Route ready = throwFrom(stand, lava, stand, lava);
		assertTrue(ready.isAtLava());
		assertNull(ready.getTurn());
	}

	@Test
	public void stepsBackToFaceTheLavaFromTheThrowingTile()
	{
		Set<Integer> lava = new HashSet<>();
		int[][] flags = map(lava, "~~~", "...", "...");
		Set<Integer> goal = Collections.singleton(t(1, 2));
		assertEquals(Arrays.asList(t(1, 1), t(1, 2)), Pathfinder.find(flags, t(1, 1), goal, lava, RouteFinder.facing(1024)));
		for (int orientation : new int[]{0, 512, 1536, 1280})
		{
			assertEquals("facing " + orientation, Arrays.asList(t(1, 1), t(1, 0), t(1, 1), t(1, 2)),
				Pathfinder.find(flags, t(1, 1), goal, lava, RouteFinder.facing(orientation)));
		}
	}

	@Test
	public void aDiagonalFacesNowhere()
	{
		assertEquals(SOUTH, RouteFinder.facing(0));
		assertEquals(SOUTH, RouteFinder.facing(2047));
		assertEquals(WEST, RouteFinder.facing(512));
		assertEquals(Pathfinder.NOWHERE, RouteFinder.facing(256));
		assertEquals(Pathfinder.NOWHERE, RouteFinder.facing(1792));
	}

	private static Route throwFrom(LocalPoint stand, LocalPoint lava, LocalPoint... tiles)
	{
		return new Route(null, Arrays.asList(tiles), stand, 0, Collections.singletonList(lava),
			Collections.singletonList(stand), Collections.emptySet());
	}

	private static LocalPoint point(int x, int y)
	{
		return new LocalPoint(x * 128 + 64, y * 128 + 64, -1);
	}

	@Test
	public void doesNotCutCorners()
	{
		int[][] flags = map(new HashSet<>(), "...", ".#.", "...");
		assertEquals(5, Pathfinder.find(flags, t(0, 0), Collections.singleton(t(2, 2)), NO_LAVA, Pathfinder.NOWHERE).size());
	}

	@Test
	public void respectsWalls()
	{
		int[][] flags = new int[2][1];
		flags[1][0] = CollisionDataFlag.BLOCK_MOVEMENT_WEST;
		assertTrue(Pathfinder.find(flags, t(0, 0), Collections.singleton(t(1, 0)), NO_LAVA, Pathfinder.NOWHERE).isEmpty());
	}

	@Test
	public void walksRoundRatherThanWasteWater()
	{
		Set<Integer> lava = new HashSet<>();
		int[][] flags = map(lava, "....", ".~~.", ".~~.", "....");
		List<Integer> path = cheapest(flags, t(1, 0), t(1, 3), lava, Collections.emptyMap());
		assertTrue(Collections.disjoint(path, lava));
		lava.clear();
		flags = map(lava, "......", "~~~~~~", "......");
		assertEquals(Arrays.asList(t(2, 0), t(2, 1), t(2, 2)),
			cheapest(flags, t(2, 0), t(2, 2), lava, Collections.emptyMap()));
	}

	@Test
	public void gasHolesBridgeWideLava()
	{
		Set<Integer> lava = new HashSet<>();
		int[][] flags = map(lava, "..~~~~~~~..");
		assertEquals(Arrays.asList(t(0, 0), t(1, 0), t(9, 0), t(10, 0)),
			cheapest(flags, t(0, 0), t(10, 0), lava, Collections.singletonMap(t(1, 0), t(9, 0))));
	}

	private static List<Integer> cheapest(int[][] flags, int from, int to, Set<Integer> lava,
		Map<Integer, Integer> holes)
	{
		return Pathfinder.findCheapest(flags, from, Collections.singleton(to), lava, Collections.emptyMap(), holes,
			Pathfinder.THROW_COST, Collections.emptySet(), Collections.emptySet(), Pathfinder.NOWHERE);
	}

	@Test
	public void aLapNeedsSixThrows()
	{
		assertEquals(6, Arrays.stream(Crossing.values()).mapToInt(c -> c.getLava().size()).sum());
	}

	@Test
	public void spendsWaterWhileThereIsEnoughForTheRest()
	{
		int quick = Pathfinder.THROW_COST;
		assertEquals("a full container at the start", quick, RouteFinder.throwCost(70, 1000));
		assertEquals("a real game: 60 throws with five minutes left", quick, RouteFinder.throwCost(60, 530));
		assertTrue("behind, so walk a little further", RouteFinder.throwCost(40, 900) > quick);
		assertEquals("no use saving it at the end", quick, RouteFinder.throwCost(30, 200));
		assertEquals("keep enough to get out", RouteFinder.SAVING_THROW_COST, RouteFinder.throwCost(5, 10));
	}
}
