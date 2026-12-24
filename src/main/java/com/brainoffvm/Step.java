package com.brainoffvm;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import lombok.Getter;

/** One instruction, and the object it points at. When there are several, the closest one is used. */
@Getter
enum Step
{
	ENTER("Enter the volcano", Target.ENTRANCE),
	GO_TO_STAIRS("Walk to the east staircase", Target.STAIRS_DOWN),
	CLIMB_DOWN("Climb down the staircase", Target.STAIRS_DOWN),
	TAKE_ROCK("Take the large rock", Target.ROCK),
	WAIT_ROCK("Wait for the rock to respawn", Target.ROCK),
	FREE_SLOT("Free an inventory slot for the rock"),
	CHECK_VENT_B("Cross north and inspect vent B", Target.VENT_B),
	CHECK_VENT_C("Cross east and inspect vent C", Target.VENT_C),
	BLOCK_CHAMBER("Block the chamber", Target.CHAMBER),
	MINE_CHAMBER("Mine the blocked chamber", Target.CHAMBER),
	CLIMB_UP("Done: climb up the staircase", Target.STAIRS_UP),
	EXIT("Leave by the exit rope", Target.EXIT),

	// Full game only.
	GO_TO_WEST_STAIRS("Walk to the west staircase", Target.STAIRS_DOWN_WEST),
	CLIMB_DOWN_WEST("Climb down the west staircase", Target.STAIRS_DOWN_WEST),
	CHECK_A("Inspect vent A", Target.VENT_A, Target.VENT_A_SOUTH),
	WAIT_RESET("Wait at vent A for the 5:00 reset", Target.VENT_A, Target.VENT_A_SOUTH),
	CHECK_B("Inspect vent B", Target.VENT_B, Target.VENT_B_SOUTH),
	CHECK_C("Inspect vent C", Target.VENT_C, Target.VENT_C_SOUTH),
	TAKE_ROCK_A("Take the rock by chamber A", Target.ROCK_A),
	WAIT_ROCK_A("Wait for the rock by chamber A", Target.ROCK_A),
	BLOCK_A("Block chamber A", Target.CHAMBER_A),
	MINE_A("Mine chamber A open", Target.CHAMBER_A),
	TAKE_ROCK_C("Take the rock by chamber C", Target.ROCK_C),
	WAIT_ROCK_C("Wait for the rock by chamber C", Target.ROCK_C),
	BLOCK_C("Block chamber C", Target.CHAMBER_C),
	MINE_C("Mine chamber C open", Target.CHAMBER_C),
	MINE_BOULDER("Mine the boulder", Target.BOULDER),
	WAIT_BOULDER("Go to the boulder's next stop"),
	LEAVE("Get out: climb the stairs", Target.STAIRS_UP, Target.STAIRS_UP_WEST);

	private final String text;
	private final List<Target> targets;

	Step(String text, Target... targets)
	{
		this.text = text;
		this.targets = Collections.unmodifiableList(Arrays.asList(targets));
	}

	boolean isWaiting()
	{
		return this == WAIT_ROCK || this == WAIT_ROCK_A || this == WAIT_ROCK_C || this == GO_TO_STAIRS
			|| this == GO_TO_WEST_STAIRS || this == WAIT_RESET || this == WAIT_BOULDER;
	}
}
