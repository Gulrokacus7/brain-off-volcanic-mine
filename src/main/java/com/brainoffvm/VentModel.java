package com.brainoffvm;

import java.util.Arrays;
import java.util.BitSet;

/**
 * Every combination of vent values that still fits what has been seen this half of the game. Checked vents, the
 * way they move, and each stability change all rule combinations out, so unchecked vents get pinned down too.
 */
class VentModel
{
	private static final int START_MIN = 30;
	private static final int START_MAX = 70;
	private static final int RESET_MIN = 25;
	private static final int RESET_MAX = 75;
	/** A chamber that changes right on a vent update leaves two possible outcomes, which doubles the list. */
	private static final int MAX_SIZE = 600_000;

	private int[] now;
	/** The same combinations before the latest vent update. */
	private int[] before;

	VentModel()
	{
		startHalf(true);
	}

	/** Vents are rolled at the start, and again within a narrower solo range at five minutes. */
	void startHalf(boolean first)
	{
		int min = first ? START_MIN : RESET_MIN;
		int max = first ? START_MAX : RESET_MAX;
		int side = max - min + 1;
		now = new int[side * side * side];
		int i = 0;
		for (int a = min; a <= max; a++)
		{
			for (int b = min; b <= max; b++)
			{
				for (int c = min; c <= max; c++)
				{
					now[i++] = pack(a, b, c);
				}
			}
		}
		before = now;
	}

	int size()
	{
		return now.length;
	}

	int get(int i)
	{
		return now[i];
	}

	/** One vent update. The two chamber states differ when one was changed too close to the update to tell. */
	void step(int chambers, int otherChambers)
	{
		boolean both = chambers != otherChambers;
		if (both && now.length * 2 > MAX_SIZE)
		{
			removeDuplicates();
		}
		int n = now.length;
		int[] next = new int[both ? n * 2 : n];
		int[] old = both ? Arrays.copyOf(now, n * 2) : now;
		for (int i = 0; i < n; i++)
		{
			next[i] = move(now[i], chambers);
			if (both)
			{
				old[n + i] = now[i];
				next[n + i] = move(now[i], otherChambers);
			}
		}
		now = next;
		before = old;
	}

	/** Repeats say how likely a combination is, so they are only dropped when the list gets long. */
	private void removeDuplicates()
	{
		BitSet seen = new BitSet(1 << 21);
		boolean[] keep = new boolean[now.length];
		int kept = 0;
		for (int i = 0; i < now.length; i++)
		{
			if (!seen.get(now[i]))
			{
				seen.set(now[i]);
				keep[i] = true;
				kept++;
			}
		}
		filter(keep, kept);
	}

	/** Keeps what matches the checked vents. If nothing does, takes them as given and frees the rest. */
	void observeVents(int a, int b, int c)
	{
		if (!Vent.isKnown(a) && !Vent.isKnown(b) && !Vent.isKnown(c))
		{
			return;
		}
		boolean[] keep = new boolean[now.length];
		int kept = 0;
		for (int i = 0; i < now.length; i++)
		{
			int v = now[i];
			keep[i] = fits(a, a(v)) && fits(b, b(v)) && fits(c, c(v));
			kept += keep[i] ? 1 : 0;
		}
		if (kept > 0)
		{
			filter(keep, kept);
			return;
		}
		for (int i = 0; i < now.length; i++)
		{
			int v = now[i];
			now[i] = pack(Vent.isKnown(a) ? a : a(v), Vent.isKnown(b) ? b : b(v), Vent.isKnown(c) ? c : c(v));
		}
		before = now;
	}

	/** Keeps what explains a stability change. The game adds 0 or 1 at random when playing solo. */
	void observeStability(int oldStability, int newStability)
	{
		int change = newStability - oldStability;
		if (change == 0 || newStability <= 0)
		{
			// An earthquake can swallow an update, so no change says nothing.
			return;
		}
		boolean capped = newStability >= 100;
		boolean[] keep = new boolean[now.length];
		int kept = 0;
		for (int i = 0; i < now.length; i++)
		{
			// Some updates land together with a vent update, so allow for either order.
			keep[i] = explains(now[i], change, capped) || explains(before[i], change, capped);
			kept += keep[i] ? 1 : 0;
		}
		if (kept > 0)
		{
			filter(keep, kept);
		}
	}

	/** Lowest and highest value a vent can have. */
	int[] range(Vent vent)
	{
		int min = 100;
		int max = 0;
		for (int v : now)
		{
			int value = value(v, vent);
			min = Math.min(min, value);
			max = Math.max(max, value);
		}
		return new int[]{min, max};
	}

	private static boolean explains(int v, int change, boolean capped)
	{
		int base = stabilityChange(v);
		return capped ? base + 1 >= change : change == base || change == base + 1;
	}

	private void filter(boolean[] keep, int kept)
	{
		if (kept == now.length)
		{
			return;
		}
		int[] next = new int[kept];
		int[] old = new int[kept];
		int n = 0;
		for (int i = 0; i < keep.length; i++)
		{
			if (keep[i])
			{
				next[n] = now[i];
				old[n++] = before[i];
			}
		}
		now = next;
		before = old;
	}

	private static boolean fits(int seen, int value)
	{
		return !Vent.isKnown(seen) || seen == value;
	}

	/**
	 * Vents move by 2, or by 1 while between 41 and 59. A in that range also slows B and C by 1, and B slows C.
	 */
	static int move(int v, int chambers)
	{
		int slowA = slow(a(v));
		int slowB = slow(b(v));
		int slowC = slow(c(v));
		return pack(
			shift(a(v), 2 - slowA, chambers & Vent.A.getBit()),
			shift(b(v), 2 - slowB - slowA, chambers & Vent.B.getBit()),
			shift(c(v), Math.max(0, 2 - slowC - slowB - slowA), chambers & Vent.C.getBit()));
	}

	/** Best at 50 for every vent, worst at 0 or 100. */
	static int stabilityChange(int v)
	{
		return influence(a(v)) + influence(b(v)) + influence(c(v)) - 25;
	}

	private static int influence(int value)
	{
		// 16 points at 50, shrinking with distance, rounded up.
		return ((50 - Math.abs(50 - value)) * 16 + 49) / 50;
	}

	private static int slow(int value)
	{
		return value > 40 && value < 60 ? 1 : 0;
	}

	private static int shift(int value, int amount, int blocked)
	{
		return Math.max(0, Math.min(100, blocked != 0 ? value + amount : value - amount));
	}

	static int pack(int a, int b, int c)
	{
		return a << 14 | b << 7 | c;
	}

	private static int a(int v)
	{
		return v >> 14;
	}

	private static int b(int v)
	{
		return v >> 7 & 0x7f;
	}

	private static int c(int v)
	{
		return v & 0x7f;
	}

	static int value(int v, Vent vent)
	{
		return vent == Vent.A ? a(v) : vent == Vent.B ? b(v) : c(v);
	}
}
