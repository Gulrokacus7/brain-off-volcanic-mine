package com.brainoffvm;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public enum Mode
{
	QUICK_LAP("Quick 400 points"),
	FULL_GAME("Full 10 minute solo"),
	RELAXED("Full solo, less running");

	private final String name;

	boolean isFull()
	{
		return this != QUICK_LAP;
	}

	Strategy getStrategy()
	{
		return this == RELAXED ? Strategy.RELAXED : Strategy.POINTS;
	}

	@Override
	public String toString()
	{
		return name;
	}
}
