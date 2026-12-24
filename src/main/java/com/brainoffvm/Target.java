package com.brainoffvm;

import lombok.Getter;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ObjectID;

/**
 * The objects used by the lap. The mine is instanced, so positions are template coordinates: the ones in the
 * game map, not the ones the instance is given at runtime.
 */
@Getter
enum Target
{
	NONE(null),
	ENTRANCE(null, ObjectID.FOSSIL_VOLCANO_ENTRANCE),
	STAIRS_DOWN(new WorldPoint(3813, 10159, 3), ObjectID.FOSSIL_VOLCANO_STAIRCASE_TOP),
	STAIRS_DOWN_WEST(new WorldPoint(3802, 10159, 3), ObjectID.FOSSIL_VOLCANO_STAIRCASE_TOP),
	STAIRS_UP(new WorldPoint(3813, 10159, 1), ObjectID.FOSSIL_VOLCANO_STAIRCASE_BOTTOM),
	STAIRS_UP_WEST(new WorldPoint(3802, 10159, 1), ObjectID.FOSSIL_VOLCANO_STAIRCASE_BOTTOM),
	ROCK(new WorldPoint(3815, 10170, 1),
		ObjectID.FOSSIL_VOLCANO_LARGE_ROCK, ObjectID.FOSSIL_VOLCANO_LARGE_ROCK_DEPLETED),
	CHAMBER(new WorldPoint(3813, 10172, 1),
		ObjectID.FOSSIL_VOLCANO_CHAMBER, ObjectID.FOSSIL_VOLCANO_CHAMBER_BLOCKED),
	VENT_B(new WorldPoint(3816, 10202, 1), ObjectID.FOSSIL_VOLCANO_HOTSPOT),
	VENT_C(new WorldPoint(3828, 10194, 1), ObjectID.FOSSIL_VOLCANO_HOTSPOT),
	VENT_A(new WorldPoint(3788, 10184, 1), ObjectID.FOSSIL_VOLCANO_HOTSPOT),
	VENT_A_SOUTH(new WorldPoint(3783, 10138, 1), ObjectID.FOSSIL_VOLCANO_HOTSPOT),
	VENT_B_SOUTH(new WorldPoint(3807, 10118, 1), ObjectID.FOSSIL_VOLCANO_HOTSPOT),
	VENT_C_SOUTH(new WorldPoint(3834, 10136, 1), ObjectID.FOSSIL_VOLCANO_HOTSPOT),
	ROCK_A(new WorldPoint(3784, 10158, 1),
		ObjectID.FOSSIL_VOLCANO_LARGE_ROCK, ObjectID.FOSSIL_VOLCANO_LARGE_ROCK_DEPLETED),
	CHAMBER_A(new WorldPoint(3785, 10156, 1),
		ObjectID.FOSSIL_VOLCANO_CHAMBER, ObjectID.FOSSIL_VOLCANO_CHAMBER_BLOCKED),
	ROCK_C(new WorldPoint(3831, 10161, 1),
		ObjectID.FOSSIL_VOLCANO_LARGE_ROCK, ObjectID.FOSSIL_VOLCANO_LARGE_ROCK_DEPLETED),
	CHAMBER_C(new WorldPoint(3828, 10155, 1),
		ObjectID.FOSSIL_VOLCANO_CHAMBER, ObjectID.FOSSIL_VOLCANO_CHAMBER_BLOCKED),
	/** Moves north as it is mined, so it has no fixed place. */
	BOULDER(null, ObjectID.FOSSIL_MINING_BOULDER_ATTACHED, ObjectID.FOSSIL_MINING_BOULDER_GIANT,
		ObjectID.FOSSIL_MINING_BOULDER_LARGE, ObjectID.FOSSIL_MINING_BOULDER_MEDIUM,
		ObjectID.FOSSIL_MINING_BOULDER_SMALL),
	/** Gas holes throw you to the hole they are paired with. */
	HOLE_WEST(new WorldPoint(3788, 10175, 1), ObjectID.FOSSIL_MINE_JUMP_LEFT_TO_CENTRE),
	HOLE_WEST_INNER(new WorldPoint(3795, 10175, 1), ObjectID.FOSSIL_MINE_JUMP_CENTRE_TO_LEFT),
	HOLE_CENTRE_WEST(new WorldPoint(3803, 10170, 1), ObjectID.FOSSIL_MINE_JUMP_CENTRELEFT_TO_CENTRERIGHT),
	HOLE_CENTRE_EAST(new WorldPoint(3812, 10170, 1), ObjectID.FOSSIL_MINE_JUMP_CENTRERIGHT_TO_CENTRELEFT),
	HOLE_EAST_INNER(new WorldPoint(3817, 10171, 1), ObjectID.FOSSIL_MINE_JUMP_CENTRE_TO_RIGHT),
	HOLE_EAST(new WorldPoint(3827, 10169, 1), ObjectID.FOSSIL_MINE_JUMP_RIGHT_TO_CENTRE),
	EXIT(new WorldPoint(3807, 10194, 3), ObjectID.FOSSIL_MINING_START_EXIT);

	/** Objects two tiles wide report their centre, which can land one tile off their south-west corner. */
	private static final int TOLERANCE = 1;

	/** Null when the object is recognised by id alone. */
	private final WorldPoint location;
	private final int[] objectIds;

	Target(WorldPoint location, int... objectIds)
	{
		this.location = location;
		this.objectIds = objectIds;
	}

	boolean matches(int objectId, WorldPoint templateLocation)
	{
		for (int id : objectIds)
		{
			if (id == objectId)
			{
				return location == null
					|| (templateLocation != null
					&& templateLocation.getPlane() == location.getPlane()
					&& templateLocation.distanceTo2D(location) <= TOLERANCE);
			}
		}
		return false;
	}

	static Target of(int objectId, WorldPoint templateLocation)
	{
		for (Target target : values())
		{
			if (target.matches(objectId, templateLocation))
			{
				return target;
			}
		}
		return null;
	}
}
