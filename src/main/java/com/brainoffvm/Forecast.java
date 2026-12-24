package com.brainoffvm;

import lombok.RequiredArgsConstructor;

/** Plays the vent model forward to see how likely the mine is to erupt early. */
@RequiredArgsConstructor
class Forecast implements Outlook
{
	private static final int SAMPLES = 400;
	/** Spreads the samples over the list. Any prime larger than the list works. */
	private static final long STRIDE = 7_368_787L;
	/** Stability to have at the reset. */
	private static final int ENOUGH = 50;
	/** From 30 seconds left, stability no longer changes. */
	static final int LAST_UPDATE = 75;

	private final VentModel model;
	private final int chambers;
	private final int stability;
	private final int ticksLeft;

	@Override
	public double risk(int... flips)
	{
		return riskBefore(ticksLeft > VentTracker.RESET_TICKS ? VentTracker.RESET_TICKS : LAST_UPDATE, flips);
	}

	@Override
	public double riskWithin(int ticks, int... flips)
	{
		// Vents are rolled again at five minutes, so there is no looking past that.
		int floor = ticksLeft > VentTracker.RESET_TICKS ? VentTracker.RESET_TICKS : LAST_UPDATE;
		return riskBefore(Math.max(floor, ticksLeft - ticks), flips);
	}

	@Override
	public double trouble(int... flips)
	{
		if (ticksLeft <= VentTracker.RESET_TICKS)
		{
			return risk(flips);
		}
		int samples = Math.min(SAMPLES, model.size());
		double total = 0;
		for (int i = 0; i < samples; i++)
		{
			int left = stabilityAt(sample(i, samples), VentTracker.RESET_TICKS, flips);
			total += Math.max(0, ENOUGH - left) / (double) ENOUGH;
		}
		return total / samples;
	}

	private int sample(int i, int samples)
	{
		return model.get(samples == model.size() ? i : (int) (i * STRIDE % model.size()));
	}

	private double riskBefore(int end, int[] flips)
	{
		int samples = Math.min(SAMPLES, model.size());
		int erupted = 0;
		for (int i = 0; i < samples; i++)
		{
			erupted += stabilityAt(sample(i, samples), end, flips) <= 0 ? 1 : 0;
		}
		return (double) erupted / samples;
	}

	/** 0 if it erupts before then. */
	private int stabilityAt(int start, int end, int[] flips)
	{
		int v = start;
		int s = stability;
		// Vents move every tenth tick and stability changes every twenty fifth, so nothing happens in between.
		for (int t = Math.floorDiv(ticksLeft - 1, 5) * 5; t >= end; t -= 5)
		{
			if (t % 10 == 0)
			{
				int state = chambers;
				for (int f = 0; f < flips.length; f += 2)
				{
					if (ticksLeft - t >= flips[f + 1])
					{
						state ^= 1 << flips[f];
					}
				}
				v = VentModel.move(v, state);
			}
			if (t % 25 == 0)
			{
				s = Math.min(100, s + VentModel.stabilityChange(v));
				if (s <= 0)
				{
					return 0;
				}
			}
		}
		return s;
	}
}
