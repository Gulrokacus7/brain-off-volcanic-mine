package com.brainoffvm;

import lombok.RequiredArgsConstructor;

/** The same outlook for a decision made some ticks from now, so every time counts from then. */
@RequiredArgsConstructor
class LaterOutlook implements Outlook
{
	private final Outlook now;
	private final int wait;

	@Override
	public double risk(int... flips)
	{
		return now.risk(later(flips));
	}

	@Override
	public double riskWithin(int ticks, int... flips)
	{
		return now.riskWithin(wait + ticks, later(flips));
	}

	@Override
	public double trouble(int... flips)
	{
		return now.trouble(later(flips));
	}

	private int[] later(int[] flips)
	{
		int[] later = flips.clone();
		for (int i = 1; i < later.length; i += 2)
		{
			later[i] += wait;
		}
		return later;
	}
}
