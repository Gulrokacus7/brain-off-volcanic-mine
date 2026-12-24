package com.brainoffvm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.util.stream.Collectors;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

public class SupplyUseTest
{
	private final SupplyUse use = new SupplyUse();

	@Test
	public void asksForWhatYouUseAndSomeToSpare()
	{
		assertTrue(play(1000, 80, 120));
		assertEquals("one game is not enough to go by", 300, use.suggest(SupplyUse.HEALTH, 300, 1));
		assertTrue(play(1000, 40, 80));
		assertEquals(120, use.suggest(SupplyUse.HEALTH, 300, 1));
		assertEquals(180, use.suggest(SupplyUse.PRAYER, 300, 1));
		assertEquals("two games on one trip", 330, use.suggest(SupplyUse.PRAYER, 300, 2));
		assertEquals(2, use.suggest(SupplyUse.STAMINA, 10, 1));
	}

	@Test
	public void forgetsOldGames()
	{
		play(1000, 400, 100);
		play(1000, 40, 100);
		assertEquals(520, use.suggest(SupplyUse.HEALTH, 300, 1));
		for (int i = 0; i < 4; i++)
		{
			play(1000, 40, 100);
		}
		assertEquals(70, use.suggest(SupplyUse.HEALTH, 300, 1));
	}

	@Test
	public void shortGamesAreScaledUpOrLeftOut()
	{
		assertFalse(play(300, 1, 10));
		assertTrue(play(500, 40, 60));
		assertTrue(play(500, 40, 60));
		assertEquals(120, use.suggest(SupplyUse.HEALTH, 300, 1));
	}

	@Test
	public void drinkingDoesNotHideWhatWasDrained()
	{
		for (int i = 0; i < 2; i++)
		{
			use.start();
			use.tick(99, 60, 8);
			use.tick(99, 20, 8);
			use.tick(99, 50, 8);
			use.tick(99, 10, 4);
			use.finish(1000);
		}
		assertEquals(130, use.suggest(SupplyUse.PRAYER, 300, 1));
		assertEquals(7, use.suggest(SupplyUse.STAMINA, 10, 1));
	}

	@Test
	public void survivesBeingSaved()
	{
		play(1000, 80, 120);
		play(1000, 40, 80);
		SupplyUse next = new SupplyUse();
		next.load(use.save() + ";broken;1,2");
		assertEquals(use.save(), next.save());
		next.load(null);
		assertEquals("", next.save());
	}

	@Test
	public void looksAtDosesAndPrayerLeft()
	{
		play(1000, 100, 120);
		play(1000, 100, 120);
		// 180 points of prayer with a 31 point dose, and 145 hitpoints with 22 a bite.
		assertEquals("Food 3/4, Prayer doses 3/3", carry(99, 99, "Dark crab", 3, "Prayer potion(3)"));
		assertEquals("Food 3/4, Prayer doses 3/5 +1", carry(99, 50, "Dark crab", 3, "Prayer potion(3)"));
		assertEquals("Food 3/6, Prayer doses 3/3", carry(60, 99, "Dark crab", 3, "Prayer potion(3)"));
		assertEquals("Food 3/5, Prayer doses 4/3", carry(99, 99, "Karambwan", 3, "Prayer potion(4)"));
	}

	private String carry(int health, int prayer, String food, int pieces, String potion)
	{
		SupplyCheck check = new SupplyCheck();
		check.setMaxHealth(99);
		check.setHealthNow(health);
		check.setPrayerLevel(99);
		check.setPrayerPoints(prayer);
		for (int i = 0; i < pieces; i++)
		{
			check.item(food, new String[]{"Eat"});
		}
		check.item(potion, new String[]{"Drink"});
		return check.list(Mode.FULL_GAME, 9, false, use, 1).stream()
			.filter(l -> l.getName().startsWith("Food") || l.getName().startsWith("Prayer"))
			.map(l -> l.getName() + " " + l.getHave() + "/" + l.getWant()
				+ (l.getPotionsShort() > 0 ? " +" + l.getPotionsShort() : ""))
			.collect(Collectors.joining(", "));
	}

	@Test
	public void learnsHowOftenYouRestock()
	{
		SupplyTrips trips = new SupplyTrips();
		assertFalse("nothing played yet", trips.restocked());
		assertEquals(1, trips.getGamesToGo());
		for (int i = 0; i < 2; i++)
		{
			trips.gamePlayed();
			trips.gamePlayed();
			trips.gamePlayed();
			assertTrue(trips.restocked());
			assertFalse("still at the bank", trips.restocked());
		}
		assertEquals(3, trips.getGamesToGo());
		trips.gamePlayed();
		assertEquals(2, trips.getGamesToGo());
		SupplyTrips next = new SupplyTrips();
		next.load(trips.save());
		assertEquals(2, next.getGamesToGo());
		next.load("nonsense");
		assertEquals(1, next.getGamesToGo());
		for (int i = 0; i < 5; i++)
		{
			trips.restocked();
			trips.gamePlayed();
		}
		trips.restocked();
		assertEquals("every run now", 1, trips.getGamesToGo());
	}

	@Test
	public void remembersLavaThatCannotBeHardened()
	{
		Channel channel = new Channel();
		assertTrue(Channel.isRefusal("It would be unwise to block the channel by hardening the lava there."));
		assertTrue(channel.getTiles().contains(new WorldPoint(3807, 10204, 1)));
		assertFalse("already known", channel.learn(new WorldPoint(3808, 10204, 1)));
		assertTrue(channel.learn(new WorldPoint(3809, 10203, 1)));
		Channel next = new Channel();
		next.load(channel.save() + ";nonsense");
		assertEquals(channel.getTiles(), next.getTiles());
		assertFalse("crossed in real games", channel.getTiles().contains(new WorldPoint(3807, 10190, 1)));
	}

	private boolean play(int ticks, int health, int prayer)
	{
		use.start();
		use.tick(500, 200, 8);
		use.tick(500 - health, 200 - prayer, 8);
		return use.finish(ticks);
	}
}
