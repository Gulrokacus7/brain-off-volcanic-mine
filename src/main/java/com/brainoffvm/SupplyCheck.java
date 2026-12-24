package com.brainoffvm;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import lombok.Value;

/** Compares what the player is carrying with a suggested setup. Filled in one item at a time. */
class SupplyCheck
{
	/** One line of the checklist. */
	@Value
	static class Line
	{
		String name;
		int have;
		int want;
		/** The game cannot be played without it, rather than just being harder. */
		boolean required;
		/** Counted in doses. */
		boolean potion;

		boolean isEnough()
		{
			return have >= want;
		}

		/** Full potions to take from the bank to make up the difference. */
		int getPotionsShort()
		{
			return potion ? (Math.max(0, want - have) + DOSES - 1) / DOSES : 0;
		}
	}

	static final int ENTRY_FEE = 30;
	/** The vessel you are given on the way in, and a rock for the chamber. */
	private static final int QUICK_SLOTS = 2;
	/** One more, so there is somewhere for ore to go. */
	private static final int FULL_SLOTS = 3;
	private static final int STAMINA_MINUTES = 2;
	private static final int EXTENDED_MINUTES = 4;
	private static final int TYPICAL_HEAL = 20;
	private static final int BREW_HEAL = 16;
	private static final int FULL_FOOD = 12;
	private static final int QUICK_FOOD = 3;
	private static final int LEAST_FOOD = 2;
	/** Eat before you get this low. */
	private static final int SAFE_HEALTH = 40;
	/** In a full potion. */
	private static final int DOSES = 4;

	private int pickaxes;
	private int food;
	/** Of all food together. */
	private int heals;
	@Getter
	private int staminaMinutes;
	private int staminaDoses;
	@Setter
	private int maxHealth;
	@Setter
	private int healthNow;
	private int prayerDoses;
	@Setter
	private int prayerLevel;
	@Setter
	private int prayerPoints;
	@Setter
	private boolean vessel;
	@Setter
	private int numulite;
	/** Bought from Petrified Pete, so there is no entry fee. */
	@Setter
	private boolean permanentAccess;

	void item(String itemName, String[] actions)
	{
		String name = itemName.toLowerCase();
		if (name.contains("pickaxe"))
		{
			pickaxes = 1;
		}
		else if (name.startsWith("saradomin brew("))
		{
			// Each dose heals about as much as a piece of food.
			food += doses(name);
			heals += doses(name) * BREW_HEAL;
		}
		else if (name.startsWith("prayer potion") || name.startsWith("super restore") || name.startsWith("sanfew"))
		{
			prayerDoses += doses(name);
		}
		else if (name.startsWith("extended stamina potion("))
		{
			staminaDoses += doses(name);
			staminaMinutes += doses(name) * EXTENDED_MINUTES;
		}
		else if (name.startsWith("stamina potion(") || name.startsWith("stamina mix("))
		{
			staminaDoses += doses(name);
			staminaMinutes += doses(name) * STAMINA_MINUTES;
		}
		else if (actions != null)
		{
			for (String action : actions)
			{
				if ("Eat".equals(action))
				{
					food++;
					heals += Food.heals(name);
				}
			}
		}
	}

	/** Goes up only by picking up more. */
	int getStock()
	{
		return food + prayerDoses + staminaDoses;
	}

	/** From a name such as "stamina potion(4)". */
	private static int doses(String name)
	{
		return Math.max(0, Character.digit(name.charAt(name.indexOf('(') + 1), 10));
	}

	private static int pieces(int needed, int each)
	{
		return Math.max(0, needed + each - 1) / each;
	}

	/**
	 * Food and prayer for a full game are the wiki's amounts until your own games show what you use. Stamina covers the
	 * whole ten minutes, or a quick lap.
	 *
	 * @param use what your full games took
	 * @param runs games before you are likely to restock
	 * @param inside already past the entrance, where the fee is paid and the vessel handed out
	 */
	List<Line> list(Mode mode, int freeSlots, boolean inside, SupplyUse use, int runs)
	{
		boolean full = mode.isFull();
		List<Line> lines = new ArrayList<>();
		lines.add(new Line("Pickaxe", pickaxes, 1, true, false));
		lines.add(new Line("Free slots", freeSlots, (full ? FULL_SLOTS : QUICK_SLOTS) - (vessel ? 1 : 0), true, false));
		if (inside)
		{
			lines.add(new Line("Heat-proof vessel", vessel ? 1 : 0, 1, true, false));
		}
		else if (!permanentAccess)
		{
			// Only a suggestion, because we may not have worked out yet that access is permanent.
			lines.add(new Line("Numulite", numulite, ENTRY_FEE, false, false));
		}
		// The usual food for a game on top of nearly full health, and a potion on top of full prayer.
		int bite = food == 0 ? TYPICAL_HEAL : Math.max(1, heals / food);
		int health = !full ? QUICK_FOOD : pieces(use.suggest(SupplyUse.HEALTH, FULL_FOOD * bite + maxHealth - SAFE_HEALTH, runs)
			- Math.max(0, healthNow - SAFE_HEALTH), bite);
		lines.add(new Line("Food", food, Math.max(LEAST_FOOD, health), false, false));
		int dose = prayerLevel / 4 + 7;
		int prayer = use.suggest(SupplyUse.PRAYER, prayerLevel + DOSES * dose, full ? runs : 1);
		if (!full)
		{
			prayer = prayerLevel + DOSES * dose;
		}
		lines.add(new Line("Prayer doses", prayerDoses, Math.max(1, pieces(prayer - prayerPoints, dose)), false, true));
		int minutes = staminaDoses == 0 ? STAMINA_MINUTES : Math.max(1, staminaMinutes / staminaDoses);
		lines.add(new Line("Stamina doses", staminaDoses,
			pieces(full ? use.suggest(SupplyUse.STAMINA, 10, runs) : 4, minutes), false, true));
		return lines;
	}
}
