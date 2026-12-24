package com.brainoffvm;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.RequiredArgsConstructor;
import net.runelite.api.Client;
import net.runelite.api.CollisionData;
import net.runelite.api.GameObject;
import net.runelite.api.Perspective;
import net.runelite.api.Point;
import net.runelite.api.Tile;
import net.runelite.api.TileObject;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ObjectID;

/** Reads the scene and works out how to walk to an object. */
@Singleton
class RouteFinder
{
	private static final int LOWER_PLANE = 1;
	/** Steps, in tiles, to look for ground near something that is not loaded. */
	private static final int AROUND = 8;
	/** How far off straight still counts, where a diagonal is 256. */
	private static final int STRAIGHT = 128;
	private static final int SOUTH_OF_HOLE = 12;
	/** The move for each way the player can face, from south to east. */
	private static final int[] FACING_MOVES = {2, 0, 3, 1};
	private static final int MELTING_COST = 30;
	/** Throws left below which walking round is better than crossing. Getting out takes about five. */
	private static final int LOW_WATER = 12;
	static final int SAVING_THROW_COST = 60;
	/** Going the quickest way every time can run even the larger vessel dry, so only while there is this much left. */
	private static final int CAREFUL_THROW_COST = 8;
	private static final int BUDGET_BASE = 15;
	private static final int BUDGET_PER_GAME = 50;
	private static final int FULL_GAME = 1000;
	/** How far you can walk before the water check is done again, in the units of LocalPoint. */
	private static final int SAME_PLACE = 12 * Perspective.LOCAL_TILE_SIZE;
	private static final Target[][] HOLES = {
		{Target.HOLE_WEST, Target.HOLE_WEST_INNER},
		{Target.HOLE_CENTRE_WEST, Target.HOLE_CENTRE_EAST},
		{Target.HOLE_EAST_INNER, Target.HOLE_EAST},
	};

	private final Client client;

	/** Kept because the overlays ask every frame. Good until the scene reloads. */
	private final Map<WorldPoint, LocalPoint> locals = new HashMap<>();

	/** The tiles of the last route and what it led to, so that it does not jump about while you follow it. */
	private final Set<Integer> shown = new HashSet<>();
	private String shownFor = "";
	private final Set<Integer> previewed = new HashSet<>();
	private String previewedFor = "";

	/** Everything below stands until something in the mine changes, so nothing is worked out twice. */
	private Lava lavaNow;
	/** Hardened lava that will melt before you are done there. */
	private Set<WorldPoint> unsafe = Collections.emptySet();
	/** Hardened lava that will be melting, or gone, by the trip being previewed. */
	private final Set<WorldPoint> meltingThen = new HashSet<>();
	private final Set<WorldPoint> goneThen = new HashSet<>();
	/** Lava the game does not let you harden. */
	private Set<WorldPoint> refused = Collections.emptySet();
	private String routeFor = "";
	private Route route = Route.NONE;
	private String nextRouteFor = "";
	private Route nextRoute = Route.NONE;
	private final Map<String, WaterCheck> waterChecks = new HashMap<>();

	@Inject
	RouteFinder(Client client)
	{
		this.client = client;
	}

	/** Lava hardened or melted, or something else appeared or went. */
	void mineChanged()
	{
		lavaNow = null;
		routeFor = "";
		nextRouteFor = "";
		waterChecks.clear();
	}

	void setRefused(Set<WorldPoint> tiles)
	{
		refused = tiles;
		mineChanged();
	}

	/** The lava the player is facing, or null. */
	WorldPoint lavaAhead()
	{
		WorldView view = client.getTopLevelWorldView();
		LocalPoint from = playerTile(view);
		if (from == null)
		{
			return null;
		}
		// South, west, north and east, 512 apart.
		int facing = orientation();
		LocalPoint ahead = from.dx(facing == 1 ? -Perspective.LOCAL_TILE_SIZE : facing == 3 ? Perspective.LOCAL_TILE_SIZE : 0)
			.dy(facing == 0 ? -Perspective.LOCAL_TILE_SIZE : facing == 2 ? Perspective.LOCAL_TILE_SIZE : 0);
		return ahead.isInScene() && isLava(view, ahead) ? WorldPoint.fromLocalInstance(client, ahead, view.getPlane()) : null;
	}

	private int orientation()
	{
		return (client.getLocalPlayer().getOrientation() + 256) / 512 % 4;
	}

	/** The straight move the player faces, or nowhere when that is at an angle, as after a diagonal step. */
	private int facing()
	{
		return facing(client.getLocalPlayer().getOrientation());
	}

	static int facing(int orientation)
	{
		int off = (orientation + 256) % 512 - 256;
		return Math.abs(off) > STRAIGHT ? Pathfinder.NOWHERE : FACING_MOVES[(orientation + 256) / 512 % 4];
	}

	void setUnsafe(Set<WorldPoint> tiles)
	{
		if (!tiles.equals(unsafe))
		{
			unsafe = new HashSet<>(tiles);
			routeFor = "";
			nextRouteFor = "";
		}
	}

	void sceneChanged()
	{
		mineChanged();
		locals.clear();
		shown.clear();
		previewed.clear();
	}

	/** The quick lap: only the marked gaps are crossed. */
	Route find(Target target, TileObject object)
	{
		WorldView view = client.getTopLevelWorldView();
		int[][] flags = flags(view);
		LocalPoint from = playerTile(view);
		if (object == null || flags == null || from == null || object.getPlane() != view.getPlane())
		{
			return Route.NONE;
		}
		int start = Pathfinder.pack(from.getSceneX(), from.getSceneY());
		String key = "lap " + target + " " + start + " facing " + facing();
		if (key.equals(routeFor))
		{
			return route;
		}
		routeFor = key;
		Set<Integer> goals = tilesBeside(object);

		// Prefer a way that needs no water, such as the tiles hardened on the way out.
		List<Integer> path = Pathfinder.find(flags, start, goals, Collections.emptySet(), facing());
		Set<Integer> lava = Collections.emptySet();
		if (path.isEmpty())
		{
			lava = crossableLava(view);
			path = Pathfinder.find(flags, start, goals, lava, facing());
		}
		route = describe(view, flags, target, path, lava);
		return route;
	}

	/**
	 * The full game: any lava may be crossed, and gas holes used, whichever is quickest.
	 *
	 * @param objects what is loaded, used for the size of the target and to see which gas holes there are
	 * @param place somewhere to go when there is no object to click, or null
	 * @param name tells whether this is the same trip as last time
	 */
	Route findAnywhere(List<Target> targets, Map<Target, TileObject> objects, WorldArea place, int throwCost,
		String name, Set<WorldPoint> melting, Set<WorldPoint> gone)
	{
		if (!name.equals(shownFor))
		{
			shown.clear();
			shownFor = name;
			if (name.equals(previewedFor))
			{
				shown.addAll(previewed);
			}
		}
		String key = key(name, throwCost) + melting + gone;
		if (!key.equals(routeFor))
		{
			route = find(targets, objects, place, throwCost, shown, melting, gone);
			routeFor = key;
		}
		return route;
	}

	/**
	 * The trip after this one. It will keep to the same way once it starts.
	 *
	 * @param melting hardened lava that will be melting by the time you get there
	 * @param gone hardened lava that will have to be hardened again
	 */
	Route preview(List<Target> targets, Map<Target, TileObject> objects, WorldArea place, int throwCost, String name,
		Set<WorldPoint> melting, Set<WorldPoint> gone)
	{
		if (!name.equals(previewedFor))
		{
			previewed.clear();
			previewedFor = name;
			meltingThen.clear();
			goneThen.clear();
		}
		// Only ever added to, so the way does not change back and forth with the guess of when you will set off.
		meltingThen.addAll(melting);
		goneThen.addAll(gone);
		String key = key(name, throwCost) + meltingThen + goneThen;
		if (!key.equals(nextRouteFor))
		{
			nextRoute = find(targets, objects, place, throwCost, previewed, meltingThen, goneThen);
			nextRouteFor = key;
		}
		return nextRoute;
	}

	private String key(String name, int throwCost)
	{
		LocalPoint from = playerTile(client.getTopLevelWorldView());
		return name + " from " + from + " at " + throwCost + " facing " + facing();
	}

	/** @param before the tiles of this route when it was last worked out, which are updated */
	private Route find(List<Target> targets, Map<Target, TileObject> objects, WorldArea place, int throwCost,
		Set<Integer> before, Set<WorldPoint> melting, Set<WorldPoint> gone)
	{
		Mine mine = readMine(objects);
		if (mine == null)
		{
			return Route.NONE;
		}
		for (int tile : pack(mine.view, melting))
		{
			mine.melting.putIfAbsent(tile, MELTING_COST);
		}
		for (int tile : pack(mine.view, gone))
		{
			mine.hardened.remove(tile);
			mine.melting.remove(tile);
			mine.lava.add(tile);
		}
		Map<Integer, Target> goals = goals(mine, targets, objects, place, throwCost);
		List<Integer> path = mine.path(mine.start, goals.keySet(), throwCost, before);
		before.clear();
		if (path.isEmpty())
		{
			return Route.NONE;
		}
		before.addAll(path);
		Target click = goals.get(path.get(path.size() - 1));
		for (int i = 1; i < path.size(); i++)
		{
			if (mine.isJump(path.get(i - 1), path.get(i)))
			{
				click = mine.holeAt.get(path.get(i - 1));
				path = path.subList(0, i);
				break;
			}
		}
		return describe(mine.view, mine.flags, click, path, mine.lava);
	}

	private static Set<Integer> pack(WorldView view, Set<WorldPoint> tiles)
	{
		Set<Integer> packed = new HashSet<>();
		for (WorldPoint tile : tiles)
		{
			LocalPoint local = tile.getPlane() == view.getPlane() ? LocalPoint.fromWorld(view, tile) : null;
			if (local != null)
			{
				packed.add(Pathfinder.pack(local.getSceneX(), local.getSceneY()));
			}
		}
		return packed;
	}

	/**
	 * Throws needed to get to the target and from there back up the stairs, by when all hardened lava has melted.
	 * Walking uses no water, so the answer stands until the lava changes or you are somewhere else altogether.
	 */
	int waterNeeded(List<Target> targets, Map<Target, TileObject> objects, WorldArea place, int throwCost, String name)
	{
		LocalPoint from = playerTile(client.getTopLevelWorldView());
		if (from == null)
		{
			return 0;
		}
		String key = name + " at " + throwCost;
		WaterCheck known = waterChecks.get(key);
		if (known == null || known.from.distanceTo(from) > SAME_PLACE)
		{
			known = new WaterCheck(from, countWater(targets, objects, place, throwCost));
			waterChecks.put(key, known);
		}
		return known.needed;
	}

	private int countWater(List<Target> targets, Map<Target, TileObject> objects, WorldArea place, int throwCost)
	{
		Mine mine = readMine(objects);
		if (mine == null)
		{
			return 0;
		}
		List<Integer> there = mine.path(mine.start, goals(mine, targets, objects, place, throwCost).keySet(), throwCost,
			shown);
		int end = there.isEmpty() ? mine.start : there.get(there.size() - 1);
		int needed = mine.countThrows(there);
		mine.lava.addAll(mine.hardened);
		mine.melting.clear();
		Set<Integer> stairs = goals(mine, Step.LEAVE.getTargets(), objects, null).keySet();
		return needed + mine.countThrows(mine.path(end, stairs, SAVING_THROW_COST, Collections.emptySet()));
	}

	/** How far to walk round to save a throw. */
	static int throwCost(int waterLeft, int ticksLeft)
	{
		if (waterLeft < LOW_WATER)
		{
			return SAVING_THROW_COST;
		}
		return waterLeft >= BUDGET_BASE + ticksLeft * BUDGET_PER_GAME / FULL_GAME ? Pathfinder.THROW_COST : CAREFUL_THROW_COST;
	}

	/** Tiles to be on to click one of the targets, or to be beside the place. */
	private Map<Integer, Target> goals(Mine mine, List<Target> targets, Map<Target, TileObject> objects, WorldArea place)
	{
		Map<Integer, Target> goals = new HashMap<>();
		for (Target target : targets)
		{
			TileObject object = objects.get(target);
			if (object != null && object.getPlane() == mine.view.getPlane())
			{
				tilesBeside(object).forEach(tile -> goals.putIfAbsent(tile, target));
			}
		}
		LocalPoint corner = place == null ? null : toLocal(place.toWorldPoint());
		if (corner != null)
		{
			tilesBeside(corner.getSceneX(), corner.getSceneY(), corner.getSceneX() + place.getWidth() - 1,
				corner.getSceneY() + place.getHeight() - 1).forEach(tile -> goals.put(tile, Target.NONE));
		}
		// On hardened lava about to drop you in, being next to the target is not good enough.
		goals.keySet().removeAll(mine.melting.keySet());
		for (WorldPoint tile : unsafe)
		{
			LocalPoint local = LocalPoint.fromWorld(mine.view, tile);
			if (local != null)
			{
				goals.remove(Pathfinder.pack(local.getSceneX(), local.getSceneY()));
			}
		}
		return goals;
	}

	/** What to walk to, or tiles on the way there when it is not loaded. */
	private Map<Integer, Target> goals(Mine mine, List<Target> targets, Map<Target, TileObject> objects, WorldArea place,
		int throwCost)
	{
		boolean loaded = place != null || targets.stream().anyMatch(target -> objects.get(target) != null);
		return loaded ? goals(mine, targets, objects, place) : towards(mine, targets, throwCost);
	}

	/**
	 * The way to something the game has not loaded yet: as close to it as the loaded map goes. The rest follows when
	 * more is loaded on the way there.
	 */
	private Map<Integer, Target> towards(Mine mine, List<Target> targets, int throwCost)
	{
		LocalPoint player = playerTile(mine.view);
		WorldPoint here = WorldPoint.fromLocalInstance(client, player, mine.view.getPlane());
		Target nearest = null;
		for (Target target : targets)
		{
			if (target.getLocation() != null && target.getLocation().getPlane() == here.getPlane()
				&& (nearest == null || here.distanceTo2D(target.getLocation()) < here.distanceTo2D(nearest.getLocation())))
			{
				nearest = target;
			}
		}
		if (nearest == null)
		{
			return Collections.emptyMap();
		}
		WorldPoint aim = aim(here, nearest.getLocation());
		int x = player.getSceneX() + aim.getX() - here.getX();
		int y = player.getSceneY() + aim.getY() - here.getY();
		Set<Integer> notSolid = new HashSet<>(mine.lava);
		notSolid.addAll(mine.hardened);
		// No use once it is no closer than where you are.
		for (int radius = AROUND; radius < here.distanceTo2D(aim); radius += AROUND)
		{
			Set<Integer> tiles = Pathfinder.around(mine.flags, x, y, radius, notSolid);
			if (!mine.path(mine.start, tiles, throwCost, Collections.emptySet()).isEmpty())
			{
				Map<Integer, Target> goals = new HashMap<>();
				for (int tile : tiles)
				{
					goals.put(tile, nearest);
				}
				return goals;
			}
		}
		return Collections.emptyMap();
	}

	/** From the first boulders, the quickest way to anything in the north is up the west side to the middle gas hole. */
	static WorldPoint aim(WorldPoint from, WorldPoint to)
	{
		WorldPoint hole = Target.HOLE_CENTRE_WEST.getLocation();
		return from.getY() < hole.getY() - SOUTH_OF_HOLE && to.getY() >= hole.getY() ? hole : to;
	}

	private Mine readMine(Map<Target, TileObject> objects)
	{
		WorldView view = client.getTopLevelWorldView();
		int[][] flags = flags(view);
		LocalPoint from = playerTile(view);
		if (flags == null || from == null)
		{
			return null;
		}
		Mine mine = new Mine(view, flags, Pathfinder.pack(from.getSceneX(), from.getSceneY()), facing());
		if (lavaNow == null || lavaNow.plane != view.getPlane())
		{
			lavaNow = scanLava(view);
			for (WorldPoint tile : view.getPlane() == LOWER_PLANE ? refused : Collections.<WorldPoint>emptySet())
			{
				LocalPoint local = toLocal(tile);
				if (local != null)
				{
					lavaNow.lava.remove(Pathfinder.pack(local.getSceneX(), local.getSceneY()));
				}
			}
		}
		mine.lava.addAll(lavaNow.lava);
		mine.hardened.addAll(lavaNow.hardened);
		mine.melting.putAll(lavaNow.melting);
		if (view.getPlane() == LOWER_PLANE)
		{
			for (Target[] pair : HOLES)
			{
				link(flags, objects.get(pair[0]), objects.get(pair[1]), pair[0], mine.holes, mine.holeAt);
				link(flags, objects.get(pair[1]), objects.get(pair[0]), pair[1], mine.holes, mine.holeAt);
			}
		}
		return mine;
	}

	@RequiredArgsConstructor
	private static class WaterCheck
	{
		final LocalPoint from;
		final int needed;
	}

	@RequiredArgsConstructor
	private static class Lava
	{
		final int plane;
		final Set<Integer> lava = new HashSet<>();
		final Set<Integer> hardened = new HashSet<>();
		final Map<Integer, Integer> melting = new HashMap<>();
	}

	/** The floor as it is this tick. */
	@RequiredArgsConstructor
	private static class Mine
	{
		final WorldView view;
		final int[][] flags;
		final int start;
		final int startFacing;
		final Set<Integer> lava = new HashSet<>();
		final Set<Integer> hardened = new HashSet<>();
		/** Hardened lava in its last seconds, with what it costs to step on. */
		final Map<Integer, Integer> melting = new HashMap<>();
		final Map<Integer, Integer> holes = new HashMap<>();
		final Map<Integer, Target> holeAt = new HashMap<>();

		List<Integer> path(int from, Set<Integer> goals, int throwCost, Set<Integer> shown)
		{
			return goals.isEmpty() ? Collections.emptyList()
				: Pathfinder.findCheapest(flags, from, goals, lava, melting, holes, throwCost, shown, hardened,
				from == start ? startFacing : Pathfinder.NOWHERE);
		}

		/** Anything that is not the next tile over was a jump. */
		boolean isJump(int from, int to)
		{
			return holes.containsKey(from) && holes.get(from) == to && !adjacent(from, to);
		}

		int countThrows(List<Integer> path)
		{
			return (int) path.stream().skip(1).filter(lava::contains).count();
		}
	}

	private static boolean adjacent(int a, int b)
	{
		return Math.abs(Pathfinder.x(a) - Pathfinder.x(b)) <= 1 && Math.abs(Pathfinder.y(a) - Pathfinder.y(b)) <= 1;
	}

	/** Lets the walk go from beside one hole to beside the other. */
	private static void link(int[][] flags, TileObject from, TileObject to, Target target,
		Map<Integer, Integer> holes, Map<Integer, Target> holeAt)
	{
		if (from == null || to == null)
		{
			return;
		}
		for (int landing : tilesBeside(to))
		{
			if (Pathfinder.isWalkable(flags, landing))
			{
				for (int tile : tilesBeside(from))
				{
					holes.put(tile, landing);
					holeAt.put(tile, target);
				}
				return;
			}
		}
	}

	private static int[][] flags(WorldView view)
	{
		CollisionData[] maps = view.getCollisionMaps();
		return maps == null || maps[view.getPlane()] == null ? null : maps[view.getPlane()].getFlags();
	}

	/** The server's position for the player, which is ahead of the animation while they run. */
	private LocalPoint playerTile(WorldView view)
	{
		return LocalPoint.fromWorld(view, client.getLocalPlayer().getWorldLocation());
	}

	/** Close enough to use it. */
	boolean isBeside(TileObject object)
	{
		LocalPoint from = playerTile(client.getTopLevelWorldView());
		return object != null && from != null && object.getPlane() == client.getTopLevelWorldView().getPlane()
			&& tilesBeside(object).contains(Pathfinder.pack(from.getSceneX(), from.getSceneY()));
	}

	private Route describe(WorldView view, int[][] flags, Target click, List<Integer> path, Set<Integer> lava)
	{
		if (path.isEmpty())
		{
			return Route.NONE;
		}
		List<LocalPoint> tiles = new ArrayList<>();
		List<LocalPoint> throwsAt = new ArrayList<>();
		List<LocalPoint> stands = new ArrayList<>();
		Set<LocalPoint> easyStands = new HashSet<>();
		int landed = path.get(0);
		for (int i = 0; i < path.size(); i++)
		{
			int tile = path.get(i);
			LocalPoint local = LocalPoint.fromScene(Pathfinder.x(tile), Pathfinder.y(tile), view);
			if (i > 0 && lava.contains(tile))
			{
				if (!lava.contains(path.get(i - 1)) || i == 1)
				{
					stands.add(tiles.get(i - 1));
					if (Pathfinder.arrivesFacing(flags, landed, path.get(i - 1), tile))
					{
						easyStands.add(tiles.get(i - 1));
					}
				}
				throwsAt.add(local);
			}
			if (i > 0 && !lava.contains(tile) && lava.contains(path.get(i - 1)))
			{
				landed = tile;
			}
			tiles.add(local);
		}
		if (stands.isEmpty())
		{
			return new Route(click, tiles, null, 0, throwsAt, stands, easyStands);
		}
		LocalPoint stand = stands.get(0);
		return new Route(click, tiles, stand, numberAt(stand), throwsAt, stands, easyStands);
	}

	private int numberAt(LocalPoint stand)
	{
		for (Crossing crossing : Crossing.values())
		{
			if (stand.equals(toLocal(crossing.getStand())))
			{
				return crossing.getNumber();
			}
		}
		return 0;
	}

	private Set<Integer> crossableLava(WorldView view)
	{
		Set<Integer> lava = new HashSet<>();
		for (Crossing crossing : Crossing.values())
		{
			for (WorldPoint point : crossing.getLava())
			{
				LocalPoint local = toLocal(point);
				if (local != null && isLava(view, local))
				{
					lava.add(Pathfinder.pack(local.getSceneX(), local.getSceneY()));
				}
			}
		}
		return lava;
	}

	private static Lava scanLava(WorldView view)
	{
		Lava found = new Lava(view.getPlane());
		Tile[][] tiles = view.getScene().getTiles()[view.getPlane()];
		for (int x = 0; x < tiles.length; x++)
		{
			for (int y = 0; y < tiles[x].length; y++)
			{
				if (has(tiles[x][y], ObjectID.FOSSIL_VOLCANO_PRESTEPPING))
				{
					found.lava.add(Pathfinder.pack(x, y));
				}
				else if (has(tiles[x][y], ObjectID.FOSSIL_VOLCANO_STEPPING))
				{
					found.hardened.add(Pathfinder.pack(x, y));
				}
				else if (has(tiles[x][y], ObjectID.FOSSIL_VOLCANO_STEPPING_2))
				{
					found.hardened.add(Pathfinder.pack(x, y));
					found.melting.put(Pathfinder.pack(x, y), MELTING_COST);
				}
			}
		}
		return found;
	}

	/** Standing on hardened lava in its last few seconds. */
	boolean isOnMeltingTile()
	{
		WorldView view = client.getTopLevelWorldView();
		LocalPoint local = playerTile(view);
		return local != null && has(view.getScene().getTiles()[view.getPlane()][local.getSceneX()][local.getSceneY()],
			ObjectID.FOSSIL_VOLCANO_STEPPING_2);
	}

	/** Lava that can be hardened and has not been. */
	boolean isLava(WorldView view, LocalPoint local)
	{
		return has(view.getScene().getTiles()[view.getPlane()][local.getSceneX()][local.getSceneY()],
			ObjectID.FOSSIL_VOLCANO_PRESTEPPING);
	}

	private static boolean has(Tile tile, int objectId)
	{
		if (tile != null)
		{
			for (GameObject object : tile.getGameObjects())
			{
				if (object != null && object.getId() == objectId)
				{
					return true;
				}
			}
		}
		return false;
	}

	/** Where a tile of the real map is in this instance, or null when it is not loaded. */
	LocalPoint toLocal(WorldPoint template)
	{
		LocalPoint known = locals.get(template);
		if (known != null)
		{
			return known;
		}
		WorldView view = client.getTopLevelWorldView();
		for (WorldPoint point : WorldPoint.toLocalInstance(view, template))
		{
			LocalPoint local = LocalPoint.fromWorld(view, point);
			if (local != null)
			{
				locals.put(template, local);
				return local;
			}
		}
		return null;
	}

	private static Set<Integer> tilesBeside(TileObject object)
	{
		int minX = object.getLocalLocation().getSceneX();
		int minY = object.getLocalLocation().getSceneY();
		int maxX = minX;
		int maxY = minY;
		if (object instanceof GameObject)
		{
			Point min = ((GameObject) object).getSceneMinLocation();
			Point max = ((GameObject) object).getSceneMaxLocation();
			minX = min.getX();
			minY = min.getY();
			maxX = max.getX();
			maxY = max.getY();
		}
		return tilesBeside(minX, minY, maxX, maxY);
	}

	private static Set<Integer> tilesBeside(int minX, int minY, int maxX, int maxY)
	{
		Set<Integer> tiles = new HashSet<>();
		for (int x = minX; x <= maxX; x++)
		{
			tiles.add(Pathfinder.pack(x, Math.max(0, minY - 1)));
			tiles.add(Pathfinder.pack(x, maxY + 1));
		}
		for (int y = minY; y <= maxY; y++)
		{
			tiles.add(Pathfinder.pack(Math.max(0, minX - 1), y));
			tiles.add(Pathfinder.pack(maxX + 1, y));
		}
		return tiles;
	}
}
