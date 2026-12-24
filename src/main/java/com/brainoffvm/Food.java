package com.brainoffvm;

/** What the usual food heals. */
class Food
{
	/** On the low side, so that food we do not know leads to bringing more rather than less. */
	private static final int UNKNOWN = 10;
	private static final Object[][] HEALS = {
		{"dark crab", 22}, {"manta ray", 22}, {"tuna potato", 22}, {"anglerfish", 22}, {"sea turtle", 21},
		{"shark", 20}, {"curry", 19}, {"karambwan", 18}, {"ugthanki kebab", 19}, {"mushroom potato", 20}, {"monkfish", 16},
		{"potato with cheese", 16}, {"egg potato", 16}, {"chilli potato", 14}, {"swordfish", 14}, {"bass", 13},
		{"lobster", 12}, {"jug of wine", 11}, {"tuna", 10}, {"salmon", 9}, {"trout", 7},
	};

	static int heals(String name)
	{
		for (Object[] food : HEALS)
		{
			if (name.toLowerCase().contains((String) food[0]))
			{
				return (int) food[1];
			}
		}
		return UNKNOWN;
	}
}
