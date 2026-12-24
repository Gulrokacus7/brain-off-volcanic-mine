package com.brainoffvm;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** How long a highlight takes to fade in and out again. */
@Getter
@RequiredArgsConstructor
public enum FlashSpeed
{
	OFF("Off", 0),
	VERY_SLOW("Very slow", 4000),
	SLOW("Slow", 2500),
	NORMAL("Normal", 1800),
	FAST("Fast", 1200);

	private final String name;
	private final int millis;

	@Override
	public String toString()
	{
		return name;
	}
}
