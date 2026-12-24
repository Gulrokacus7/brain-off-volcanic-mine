package com.brainoffvm;

/**
 * Works out whether the player bought permanent access, which the game does not tell the client. Paying for one visit
 * stops counting on leaving the mine, so going back in without paying again means access is permanent.
 */
class AccessTracker
{
	private static final String BOUGHT = "Pete will not ask you for payment again";
	private static final String ONE_VISIT = "Pete would expect payment again";

	/** We saw the player leave the mine, so any earlier payment for one visit is used up. */
	private boolean left;
	private boolean paid;
	private int numulite = -1;

	/** For a new login, where a visit may have been paid for out of our sight. */
	void reset()
	{
		left = false;
		paid = false;
		numulite = -1;
	}

	void leftMine()
	{
		left = true;
		paid = false;
	}

	/** Call every tick outside a game. */
	void carrying(int amount)
	{
		if (numulite - amount == SupplyCheck.ENTRY_FEE)
		{
			paid = true;
		}
		numulite = amount;
	}

	/** @return what the message says about permanent access, or null if nothing */
	Boolean message(String text)
	{
		if (text.contains(BOUGHT))
		{
			return true;
		}
		if (text.contains(ONE_VISIT))
		{
			paid = true;
			return false;
		}
		return null;
	}

	/** @return true if this game proves access is permanent */
	boolean gameStarted()
	{
		boolean proven = left && !paid;
		left = false;
		return proven;
	}
}
