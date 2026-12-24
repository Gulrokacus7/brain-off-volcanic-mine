package com.brainoffvm;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.CollisionDataFlag;

/** Quickest walk over the client's collision flags. Tiles are packed with {@link #pack}. */
final class Pathfinder
{
	private static final int BLOCKED =
		CollisionDataFlag.BLOCK_MOVEMENT_FULL | CollisionDataFlag.BLOCK_MOVEMENT_OBJECT;

	/** Straight moves first, so that is what a tie resolves to. */
	private static final int[][] MOVES = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}, {-1, -1}, {1, -1}, {-1, 1}, {1, 1}};

	/** All costs are in tiles, two of which are run each tick, and scaled up to leave room for the small ones. */
	private static final int SCALE = 10;
	/** Diagonal steps are as quick, but a straight walk is easier to follow. */
	private static final int DIAGONAL_EXTRA = 2;
	static final int THROW_COST = 4;
	/** For throwing any way but the one you arrive facing. */
	private static final int TURN_COST = 4;
	/** The same on lava, hardened or about to be. A strip one tile wide leaves no room to line up. */
	private static final int LAVA_TURN_COST = 16;
	/** Facing a way after one step, or nowhere in particular. The first four are the straight moves themselves. */
	private static final int ONE_STEP = 4;
	static final int NOWHERE = 8;
	private static final int LAVA_GOAL_COST = 2;
	/**
	 * For ending up on lava that is not next to the ground you came from. The tile behind you melts first, and then
	 * there is a throw to make in the way out while turning on a single tile.
	 */
	private static final int STRANDED_COST = 16;
	private static final int HOLE_COST = 14;
	/** For throwing somewhere else than the route shown before. More than it takes to line up again on arrival. */
	private static final int CHANGE_COST = 8;
	private static final int OFF_ROUTE_EXTRA = 1;

	private Pathfinder()
	{
	}

	static int pack(int x, int y)
	{
		return x << 8 | y;
	}

	static int x(int packed)
	{
		return packed >> 8;
	}

	static int y(int packed)
	{
		return packed & 0xff;
	}

	/**
	 * The way with nothing special on it.
	 *
	 * @param lava blocked tiles that may be crossed anyway, in a straight line, because water can harden them
	 * @return the tiles from start to the nearest goal, both included, or an empty list if there is no way
	 */
	static List<Integer> find(int[][] flags, int start, Set<Integer> goals, Set<Integer> lava, int startFacing)
	{
		return findCheapest(flags, start, goals, lava, Collections.emptyMap(), Collections.emptyMap(), THROW_COST,
			Collections.emptySet(), Collections.emptySet(), startFacing);
	}

	/**
	 * Quickest way when any lava may be hardened, counting tiles walked, throws, turns on the lava and gas holes.
	 *
	 * @param avoid extra cost for standing on a tile, such as one about to melt
	 * @param holes tiles that lead somewhere else, for those beside a gas hole
	 * @param hardenedTiles lava that has been hardened, which is hard to turn on
	 * @param startFacing the straight move that goes the way you face now, or {@link #NOWHERE}
	 * @param shown the route on screen, which is kept unless another is clearly better, or empty
	 */
	static List<Integer> findCheapest(int[][] flags, int start, Set<Integer> goalTiles, Set<Integer> lavaTiles,
		Map<Integer, Integer> avoid, Map<Integer, Integer> holes, int throwCost,
		Set<Integer> shownTiles, Set<Integer> hardenedTiles, int startFacing)
	{
		// This looks at every tile many times over, on the thread that draws the game, so no boxed numbers in here.
		boolean[] goals = grid(flags, goalTiles);
		boolean[] lava = grid(flags, lavaTiles);
		boolean[] hardened = grid(flags, hardenedTiles);
		boolean[] shown = grid(flags, shownTiles);
		boolean keepsRoute = !shownTiles.isEmpty();
		int directions = NOWHERE + 1;
		int[] cost = new int[(flags.length << 8) * directions];
		int[] previous = new int[cost.length];
		Arrays.fill(cost, Integer.MAX_VALUE);
		// Ordered by cost, with the state in the low bits.
		Heap queue = new Heap();
		int first = start * directions + startFacing;
		cost[first] = 0;
		previous[first] = first;
		queue.add(first);
		while (!queue.isEmpty())
		{
			long entry = queue.poll();
			int state = (int) (entry & 0xffffff);
			int spent = (int) (entry >> 24);
			if (spent > cost[state])
			{
				continue;
			}
			int tile = state / directions;
			int facing = state % directions;
			if (goals[tile])
			{
				LinkedList<Integer> path = new LinkedList<>();
				for (int t = state; t != first; t = previous[t])
				{
					path.addFirst(t / directions);
				}
				path.addFirst(start);
				return path;
			}
			for (int m = 0; m < MOVES.length; m++)
			{
				int x = x(tile) + MOVES[m][0];
				int y = y(tile) + MOVES[m][1];
				if (x < 0 || y < 0 || x >= flags.length || y >= flags[x].length
					|| !canMove(flags, tile, MOVES[m][0], MOVES[m][1], lava))
				{
					continue;
				}
				int next = pack(x, y);
				int price = SCALE * (1 + (avoid.isEmpty() ? 0 : avoid.getOrDefault(next, 0))) + (m < 4 ? 0 : DIAGONAL_EXTRA);
				boolean leavesRoute = keepsRoute && !shown[next];
				price += leavesRoute ? OFF_ROUTE_EXTRA : 0;
				boolean onLava = lava[tile] || hardened[tile];
				int nextFacing = NOWHERE;
				if (lava[next])
				{
					price += SCALE * (throwCost + (facing == m ? 0 : onLava ? LAVA_TURN_COST : TURN_COST)
						+ (goals[next] ? LAVA_GOAL_COST + (onLava ? STRANDED_COST : 0) : 0)
						+ (leavesRoute && !lava[tile] ? CHANGE_COST : 0));
					nextFacing = m;
				}
				else if (m < 4 && hardened[next])
				{
					// Stepping back and forth on a strip is as hard as turning, so it takes two steps the same way.
					nextFacing = !onLava || facing == m || facing == ONE_STEP + m ? m : ONE_STEP + m;
				}
				else if (m < 4 && has(lava, x + MOVES[m][0], y + MOVES[m][1]))
				{
					// Facing the lava on arrival, so ready to throw. Elsewhere the way you face makes no difference.
					nextFacing = m;
				}
				visit(cost, previous, queue, state, next * directions + nextFacing, spent + price);
			}
			Integer other = holes.isEmpty() ? null : holes.get(tile);
			if (other != null)
			{
				visit(cost, previous, queue, state, other * directions + NOWHERE, spent + SCALE * HOLE_COST);
			}
		}
		return Collections.emptyList();
	}

	private static void visit(int[] cost, int[] previous, Heap queue, int from, int to, int total)
	{
		if (total < cost[to])
		{
			cost[to] = total;
			previous[to] = from;
			queue.add((long) total << 24 | to);
		}
	}

	/**
	 * The way the game itself walks when you click a tile: fewest steps, trying west, east, south and north before the
	 * diagonals. Both ends are included, and it is empty if there is no way.
	 */
	static List<Integer> clickWalk(int[][] flags, int start, int goal)
	{
		int[] previous = new int[flags.length << 8];
		Arrays.fill(previous, -1);
		int[] queue = new int[previous.length];
		int read = 0;
		int write = 0;
		previous[start] = start;
		queue[write++] = start;
		while (read < write && previous[goal] < 0)
		{
			int tile = queue[read++];
			for (int[] move : MOVES)
			{
				int x = x(tile) + move[0];
				int y = y(tile) + move[1];
				if (x < 0 || y < 0 || x >= flags.length || y >= flags[x].length || previous[pack(x, y)] >= 0
					|| !canMove(flags, tile, move[0], move[1], null))
				{
					continue;
				}
				previous[pack(x, y)] = tile;
				queue[write++] = pack(x, y);
			}
		}
		LinkedList<Integer> path = new LinkedList<>();
		if (previous[goal] >= 0)
		{
			for (int tile = goal; tile != start; tile = previous[tile])
			{
				path.addFirst(tile);
			}
			path.addFirst(start);
		}
		return path;
	}

	/**
	 * Whether one click on a tile leaves you facing the lava next to it. The last two steps have to go that way, since
	 * running covers two tiles at a time.
	 */
	static boolean arrivesFacing(int[][] flags, int start, int stand, int lava)
	{
		List<Integer> walk = clickWalk(flags, start, stand);
		if (walk.size() < 2)
		{
			return false;
		}
		int step = lava - stand;
		int last = walk.size() - 1;
		return walk.get(last) - walk.get(last - 1) == step
			&& (last == 1 || walk.get(last - 1) - walk.get(last - 2) == step);
	}

	/** Solid ground around a tile, which itself may be past the edge of the loaded map. */
	static Set<Integer> around(int[][] flags, int x, int y, int radius, Set<Integer> except)
	{
		Set<Integer> tiles = new HashSet<>();
		for (int i = Math.max(0, x - radius); i <= Math.min(flags.length - 1, x + radius); i++)
		{
			for (int j = Math.max(0, y - radius); j <= Math.min(flags[i].length - 1, y + radius); j++)
			{
				if (isWalkable(flags, pack(i, j)) && !except.contains(pack(i, j)))
				{
					tiles.add(pack(i, j));
				}
			}
		}
		return tiles;
	}

	static boolean isWalkable(int[][] flags, int tile)
	{
		int x = x(tile);
		int y = y(tile);
		return x < flags.length && y < flags[x].length && (flags[x][y] & BLOCKED) == 0;
	}

	private static boolean canMove(int[][] flags, int from, int dx, int dy, boolean[] lava)
	{
		int x = x(from);
		int y = y(from);
		if (dx == 0 || dy == 0)
		{
			return isOpen(flags, x + dx, y + dy, edge(dx, dy), lava);
		}
		return (lava == null || !lava[from] && !lava[pack(x + dx, y + dy)])
			&& isOpen(flags, x + dx, y + dy, corner(dx, dy), null)
			&& isOpen(flags, x + dx, y, edge(dx, 0), null)
			&& isOpen(flags, x, y + dy, edge(0, dy), null);
	}

	private static boolean isOpen(int[][] flags, int x, int y, int side, boolean[] lava)
	{
		return lava != null && lava[pack(x, y)] || (flags[x][y] & (BLOCKED | side)) == 0;
	}

	/** The side of the destination that is crossed: moving west enters through its east side. */
	private static int edge(int dx, int dy)
	{
		if (dx != 0)
		{
			return dx < 0 ? CollisionDataFlag.BLOCK_MOVEMENT_EAST : CollisionDataFlag.BLOCK_MOVEMENT_WEST;
		}
		return dy < 0 ? CollisionDataFlag.BLOCK_MOVEMENT_NORTH : CollisionDataFlag.BLOCK_MOVEMENT_SOUTH;
	}

	private static int corner(int dx, int dy)
	{
		if (dx < 0)
		{
			return dy < 0 ? CollisionDataFlag.BLOCK_MOVEMENT_NORTH_EAST : CollisionDataFlag.BLOCK_MOVEMENT_SOUTH_EAST;
		}
		return dy < 0 ? CollisionDataFlag.BLOCK_MOVEMENT_NORTH_WEST : CollisionDataFlag.BLOCK_MOVEMENT_SOUTH_WEST;
	}

	private static boolean[] grid(int[][] flags, Set<Integer> tiles)
	{
		boolean[] grid = new boolean[flags.length << 8];
		for (int tile : tiles)
		{
			if (tile >= 0 && tile < grid.length)
			{
				grid[tile] = true;
			}
		}
		return grid;
	}

	private static boolean has(boolean[] grid, int x, int y)
	{
		return x >= 0 && y >= 0 && y <= 0xff && x << 8 < grid.length && grid[pack(x, y)];
	}

	/** A priority queue of plain numbers, smallest first. */
	private static class Heap
	{
		private long[] items = new long[1024];
		private int size;

		boolean isEmpty()
		{
			return size == 0;
		}

		void add(long item)
		{
			if (size == items.length)
			{
				items = Arrays.copyOf(items, size * 2);
			}
			int i = size++;
			while (i > 0 && items[(i - 1) / 2] > item)
			{
				items[i] = items[(i - 1) / 2];
				i = (i - 1) / 2;
			}
			items[i] = item;
		}

		long poll()
		{
			long top = items[0];
			long last = items[--size];
			int i = 0;
			while (2 * i + 1 < size)
			{
				int child = 2 * i + 1;
				if (child + 1 < size && items[child + 1] < items[child])
				{
					child++;
				}
				if (items[child] >= last)
				{
					break;
				}
				items[i] = items[child];
				i = child;
			}
			items[i] = last;
			return top;
		}
	}
}
