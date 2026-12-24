package com.brainoffvm;

import lombok.Getter;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;

/** Follows the boulder through its five stages and guesses how long the current one will take. */
class BoulderTracker
{
	static final int STAGES = 5;
	private static final int FIRST_OBJECT = ObjectID.FOSSIL_MINING_BOULDER_ATTACHED;
	private static final int HEALTH = 41;
	private static final int LAST_HEALTH = 61;
	/** Crystal pickaxe at 99. The player's own speed takes over as they mine. */
	private static final double DEFAULT_TICKS_PER_HIT = 2.9;
	/** Counts for this many hits. */
	private static final int DEFAULT_WEIGHT = 10;
	/** Longer gaps than this are not mining. */
	private static final int MAX_GAP = 14;

	/** 1 to 5, or 6 once it is gone. */
	@Getter
	private int stage = 1;
	/** At rest and ready to be mined, rather than floating to its next stop. */
	@Getter
	private boolean ready;
	@Getter
	private int hits;
	private int lastHit = -MAX_GAP * 2;
	private int timedHits;
	private int timedTicks;

	void reset()
	{
		stage = 1;
		ready = false;
		hits = 0;
	}

	static boolean isBoulder(int objectId)
	{
		return objectId >= FIRST_OBJECT && objectId < FIRST_OBJECT + STAGES;
	}

	void objectSeen(int objectId)
	{
		moveTo(objectId - FIRST_OBJECT + 1);
		ready = true;
	}

	void objectGone(int objectId)
	{
		if (objectId - FIRST_OBJECT + 1 == stage)
		{
			ready = false;
		}
	}

	/** While it floats the boulder is an npc. */
	void npcSeen(int npcId)
	{
		if (npcId < NpcID.FOSSIL_MINING_BOULDER_ATTACHED_BREAKING || npcId > NpcID.FOSSIL_MINING_BOULDER_TINY_FLOATING)
		{
			return;
		}
		// Breaking and floating ids alternate, starting with the breaking of stage 1.
		int next = (npcId - NpcID.FOSSIL_MINING_BOULDER_ATTACHED_BREAKING) / 2 + 2;
		if (next > stage)
		{
			moveTo(next);
			ready = false;
		}
	}

	void hit(int tick)
	{
		hits++;
		int gap = tick - lastHit;
		if (gap > 0 && gap <= MAX_GAP)
		{
			timedHits++;
			timedTicks += gap;
		}
		lastHit = tick;
	}

	private void moveTo(int newStage)
	{
		if (newStage != stage)
		{
			hits = 0;
		}
		stage = newStage;
	}

	int getHitsLeft()
	{
		return stage > STAGES ? 0 : Math.max(1, health(stage) - hits);
	}

	private static int health(int stage)
	{
		return stage > STAGES ? 0 : stage == STAGES ? LAST_HEALTH : HEALTH;
	}

	int getTicksToBreak()
	{
		return ticks(getHitsLeft());
	}

	/** The same, but counting down evenly from one hit to the next. */
	int getTicksToBreak(int now)
	{
		int left = getHitsLeft();
		return Math.min(ticks(left), Math.max(ticks(left - 1) + 1, ticks(left) - (now - lastHit)));
	}

	/** For the whole of the next boulder. */
	int getTicksForNext()
	{
		return ticks(health(stage + 1));
	}

	private int ticks(int hitsToGo)
	{
		double perHit = (DEFAULT_TICKS_PER_HIT * DEFAULT_WEIGHT + timedTicks) / (DEFAULT_WEIGHT + timedHits);
		return (int) Math.ceil(hitsToGo * perHit);
	}

	static boolean isHitMessage(String message)
	{
		String m = message.toLowerCase();
		return !m.contains("alongside")
			&& (m.contains("chip off") && m.contains("boulder") || m.contains("mine out") && m.contains("fragment"));
	}
}
