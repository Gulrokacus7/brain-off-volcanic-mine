package com.brainoffvm;

import java.util.Arrays;
import lombok.Getter;

/** Feeds the vent model from what the game shows each tick. */
class VentTracker
{
	/** Vents stay put for the first ten ticks of a game, however exact the clock is. */
	private static final int FIRST_VENT_MOVE = 1000 - 10 + 5;
	static final int RESET_TICKS = 500;
	private static final int VENT_PERIOD = 10;
	private static final int STABILITY_PERIOD = 25;
	/** Read values this long after an update, so a clock that is a tick or two out does not matter. */
	private static final int SETTLE = 3;

	@Getter
	private final VentModel model = new VentModel();
	/** Times each chamber was changed this half. */
	@Getter
	private final int[] flips = new int[3];
	private final int[] chamberHistory = new int[2 * SETTLE + 1];

	private boolean started;
	private boolean secondHalf;
	private int chambers;
	private int settledStability;
	private int sinceHalf;

	void reset()
	{
		started = false;
		secondHalf = false;
		model.startHalf(true);
		clearFlips();
	}

	void tick(int ticksLeft, int stability, int newChambers, int ventA, int ventB, int ventC)
	{
		if (!started)
		{
			started = true;
			chambers = newChambers;
			settledStability = stability;
			// This tick is counted below. The values the game starts with are not an update.
			sinceHalf = -1;
			Arrays.fill(chamberHistory, newChambers);
			secondHalf = ticksLeft <= RESET_TICKS;
			model.startHalf(!secondHalf);
		}
		for (Vent vent : Vent.values())
		{
			if (((chambers ^ newChambers) & vent.getBit()) != 0)
			{
				flips[vent.ordinal()]++;
			}
		}
		chambers = newChambers;
		System.arraycopy(chamberHistory, 0, chamberHistory, 1, chamberHistory.length - 1);
		chamberHistory[0] = newChambers;

		if (!secondHalf && ticksLeft <= RESET_TICKS)
		{
			secondHalf = true;
			sinceHalf = 0;
			settledStability = stability;
			model.startHalf(false);
			clearFlips();
			return;
		}

		sinceHalf++;
		int phase = Math.floorMod(-ticksLeft, VENT_PERIOD);
		// Skip the first moments of a half, when the values on screen may still be the old ones.
		if (phase == SETTLE && sinceHalf > SETTLE && ticksLeft < FIRST_VENT_MOVE)
		{
			model.step(chamberHistory[2 * SETTLE], newChambers);
		}
		// Not just before a move either: if the clock is a little ahead, the vents have already moved by then.
		if (phase >= SETTLE && phase < VENT_PERIOD - SETTLE && (sinceHalf > SETTLE || !secondHalf))
		{
			model.observeVents(ventA, ventB, ventC);
		}
		if (Math.floorMod(-ticksLeft, STABILITY_PERIOD) == SETTLE)
		{
			if (sinceHalf > SETTLE)
			{
				model.observeStability(settledStability, stability);
			}
			settledStability = stability;
		}
	}

	private void clearFlips()
	{
		Arrays.fill(flips, 0);
	}
}
