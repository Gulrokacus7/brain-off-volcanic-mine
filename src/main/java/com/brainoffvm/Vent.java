package com.brainoffvm;

import lombok.Getter;

/** A vent with the chamber that controls it. Blocking the chamber makes the vent rise, clearing it makes it fall. */
@Getter
enum Vent
{
	A(Target.CHAMBER_A, Target.ROCK_A, Step.CHECK_A, Step.TAKE_ROCK_A, Step.WAIT_ROCK_A, Step.BLOCK_A, Step.MINE_A),
	B(Target.CHAMBER, Target.ROCK, Step.CHECK_B, Step.TAKE_ROCK, Step.WAIT_ROCK, Step.BLOCK_CHAMBER,
		Step.MINE_CHAMBER),
	C(Target.CHAMBER_C, Target.ROCK_C, Step.CHECK_C, Step.TAKE_ROCK_C, Step.WAIT_ROCK_C, Step.BLOCK_C, Step.MINE_C);

	static final int UNKNOWN = 127;

	private final Target chamber;
	private final Target rock;
	private final Step check;
	private final Step takeRock;
	private final Step waitRock;
	private final Step block;
	private final Step mine;
	/** This vent's bit in the chamber status. Set when the chamber is blocked. */
	private final int bit = 1 << ordinal();

	Vent(Target chamber, Target rock, Step check, Step takeRock, Step waitRock, Step block, Step mine)
	{
		this.chamber = chamber;
		this.rock = rock;
		this.check = check;
		this.takeRock = takeRock;
		this.waitRock = waitRock;
		this.block = block;
		this.mine = mine;
	}

	static boolean isKnown(int value)
	{
		return value >= 0 && value <= 100;
	}
}
