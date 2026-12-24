package com.brainoffvm;

import java.awt.Color;
import net.runelite.client.config.Alpha;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Notification;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

@ConfigGroup(BrainOffVmConfig.GROUP)
public interface BrainOffVmConfig extends Config
{
	String GROUP = "brain-off-volcanic-mine";

	@ConfigItem(keyName = "mode", name = "Mode", position = -1,
		description = "Quick laps for about 400 points each, or the full game with all five boulders."
			+ " Less running stays at the boulders more, for nearly the same points")
	default Mode mode()
	{
		return Mode.QUICK_LAP;
	}

	@ConfigSection(name = "Display", description = "What is drawn", position = 0)
	String DISPLAY = "display";

	@ConfigSection(name = "Leaving", description = "When to give up on the lap and get out", position = 1)
	String LEAVING = "leaving";

	@ConfigSection(name = "Notifications", description = "Alerts", position = 2)
	String NOTIFICATIONS = "notifications";

	@ConfigItem(keyName = "inventoryCheck", name = "Inventory check", position = 14, section = DISPLAY,
		description = "Near the entrance, list what to bring for the chosen mode next to what you have."
			+ " In a full game, also say when there is no room for ore")
	default boolean inventoryCheck()
	{
		return true;
	}

	@ConfigItem(keyName = "highlightCurrent", name = "Highlight next click", position = 0, section = DISPLAY,
		description = "Fill in the object to click now, fading in and out until you are on it. A rock you"
			+ " are mining when you should be doing something else flashes red")
	default boolean highlightCurrent()
	{
		return true;
	}

	@ConfigItem(keyName = "boulderCountdown", name = "Boulder countdown", position = 1, section = DISPLAY,
		description = "Full game only. Above the boulder, about how many seconds are left before you go to do something"
			+ " else")
	default boolean boulderCountdown()
	{
		return true;
	}

	@Range(max = 100)
	@Units(Units.PERCENT)
	@ConfigItem(keyName = "countdownVolume", name = "Countdown sound", position = 1, section = DISPLAY,
		description = "Full game only. How loud the ticks for the last three seconds at the boulder are. 0 is off")
	default int countdownVolume()
	{
		return 50;
	}

	@ConfigItem(keyName = "highlightNext", name = "Highlight the one after", position = 1, section = DISPLAY,
		description = "Also fill in the object that comes after the current one, labelled Next")
	default boolean highlightFollowing()
	{
		return true;
	}

	@ConfigItem(keyName = "highlightVessel", name = "Highlight vessel", position = 2, section = DISPLAY,
		description = "Outline the heat-proof vessel in your inventory when you are facing lava to cross")
	default boolean highlightVessel()
	{
		return true;
	}

	@ConfigItem(keyName = "vesselCount", name = "Throws left on vessel", position = 2, section = DISPLAY,
		description = "Show how many throws are left on the heat-proof vessel. Yellow is getting low, and red is"
			+ " about what it takes to get out, or less than your route needs")
	default boolean vesselCount()
	{
		return true;
	}

	@ConfigItem(keyName = "nextStop", name = "Get ready for the next stop", position = 3, section = DISPLAY,
		description = "In a full game, show where to go next for the last 15 seconds of each boulder")
	default boolean nextStop()
	{
		return true;
	}

	@Alpha
	@ConfigItem(keyName = "nextColor", name = "Next stop colour", position = 3, section = DISPLAY,
		description = "Colour of the way to the next stop")
	default Color nextColor()
	{
		return new Color(150, 200, 255, 170);
	}

	@ConfigItem(keyName = "pathLine", name = "Path line", position = 3, section = DISPLAY,
		description = "Draw a line along the ground to where you are going")
	default boolean pathLine()
	{
		return true;
	}

	@ConfigItem(keyName = "pathMinimap", name = "Path on minimap", position = 4, section = DISPLAY,
		description = "Draw the same line on the minimap")
	default boolean pathMinimap()
	{
		return true;
	}

	@ConfigItem(keyName = "crossingTiles", name = "Crossing tiles", position = 5, section = DISPLAY,
		description = "Number the tiles to throw water from and mark the lava to harden."
			+ " A dot shows the tile to click, which is a little short of the throw if you have to line up first")
	default boolean crossingTiles()
	{
		return true;
	}

	@ConfigItem(keyName = "beastRange", name = "Lava beast range", position = 13, section = DISPLAY,
		description = "Draw a thin line around you on the lower floor, to judge how far away the lava beasts are")
	default boolean beastRange()
	{
		return true;
	}

	@Range(min = 1, max = 20)
	@ConfigItem(keyName = "beastReach", name = "Range in tiles", position = 14, section = DISPLAY,
		description = "How far away a lava beast counts as in range. A shot already on its way can still"
			+ " land after you cross it")
	default int beastReach()
	{
		return 10;
	}

	@Alpha
	@ConfigItem(keyName = "beastRangeColor", name = "Range colour", position = 15, section = DISPLAY,
		description = "Colour of the range line")
	default Color beastRangeColor()
	{
		return new Color(255, 255, 255, 120);
	}

	@Range(min = 1, max = 8)
	@Units(Units.PIXELS)
	@ConfigItem(keyName = "clickThickness", name = "Click outline thickness", position = 11, section = DISPLAY,
		description = "How thick the outline on the things to click is")
	default int clickThickness()
	{
		return 2;
	}

	@ConfigItem(keyName = "flashSpeed", name = "Flash speed", position = 11, section = DISPLAY,
		description = "How quickly the next click fades in and out. Off keeps it a steady colour")
	default FlashSpeed flashSpeed()
	{
		return FlashSpeed.SLOW;
	}

	@Range(max = 80)
	@Units(Units.PERCENT)
	@ConfigItem(keyName = "dimLava", name = "Darken lava", position = 16, section = DISPLAY,
		description = "How much darker to make the lava in the mine, as it is hard on the eyes. 0 leaves it as it is")
	default int dimLava()
	{
		return 45;
	}

	@ConfigItem(keyName = "lavaColor", name = "Lava colour", position = 17, section = DISPLAY,
		description = "Tint of the lava in the mine. The yellow it starts on leaves the lava's own colours."
			+ " How dark it is comes from Darken lava")
	default Color lavaColor()
	{
		return LavaDimmer.OWN_COLOR;
	}

	@ConfigItem(keyName = "arrow", name = "Arrow", position = 6, section = DISPLAY,
		description = "Also show the game's yellow arrow over the tile or object")
	default boolean arrow()
	{
		return false;
	}

	@ConfigItem(keyName = "statusPanel", name = "Status panel", position = 7, section = DISPLAY,
		description = "Show the current step, points and caps")
	default boolean statusPanel()
	{
		return true;
	}

	@ConfigItem(keyName = "sessionStats", name = "Session stats", position = 8, section = DISPLAY,
		description = "Show last and best lap time, laps and points per hour in the status panel")
	default boolean sessionStats()
	{
		return true;
	}

	@ConfigItem(keyName = "prayerLeftOn", name = "Prayer left on", position = 12, section = DISPLAY,
		description = "Say in the panel when a prayer is still on after you have climbed back up")
	default boolean prayerLeftOn()
	{
		return true;
	}

	@Alpha
	@ConfigItem(keyName = "currentColor", name = "Next click colour", position = 9, section = DISPLAY,
		description = "Colour of the object to click now")
	default Color currentColor()
	{
		return Color.CYAN;
	}

	@Alpha
	@ConfigItem(keyName = "followingColor", name = "One after colour", position = 10, section = DISPLAY,
		description = "Colour of the object that comes after")
	default Color followingColor()
	{
		return new Color(255, 165, 0, 160);
	}

	@Alpha
	@ConfigItem(keyName = "wrongColor", name = "Stop mining colour", position = 11, section = DISPLAY,
		description = "Colour of a rock you are mining when you should be doing something else")
	default Color wrongColor()
	{
		return Color.RED;
	}

	@Alpha
	@ConfigItem(keyName = "waitColor", name = "Waiting colour", position = 11, section = DISPLAY,
		description = "Colour used while waiting for the rock or the start of the game")
	default Color waitColor()
	{
		return Color.YELLOW;
	}

	@Range(min = 32, max = 120)
	@Units(Units.SECONDS)
	@ConfigItem(keyName = "fullLeaveSeconds", name = "Full game: leave with", position = 2, section = LEAVING,
		description = "Full game only. Getting out from the last boulder takes about 30 seconds without mistakes")
	default int fullLeaveSeconds()
	{
		return 40;
	}

	@Range(min = 0, max = 50)
	@Units(Units.PERCENT)
	@ConfigItem(keyName = "riskLimit", name = "Full game: risk limit", position = 3, section = LEAVING,
		description = "Full game only. Go and fix a chamber, or leave, once an early eruption is likelier than this")
	default int riskLimit()
	{
		return 4;
	}

	@Range(min = 40, max = 300)
	@Units(Units.SECONDS)
	@ConfigItem(keyName = "leaveSeconds", name = "Quick lap: leave with", position = 0, section = LEAVING,
		description = "Send you to the exit once this much time is left before the eruption")
	default int leaveSeconds()
	{
		return 60;
	}

	@Range(max = 50)
	@Units(Units.PERCENT)
	@ConfigItem(keyName = "leaveStability", name = "Quick lap: stability", position = 1, section = LEAVING,
		description = "Send you to the exit once mine stability is this low. 0 turns this off")
	default int leaveStability()
	{
		return 15;
	}

	@ConfigItem(keyName = "notifyRock", name = "Rock respawned", position = 0, section = NOTIFICATIONS,
		description = "When the rock you are waiting for is back")
	default Notification notifyRock()
	{
		return Notification.OFF;
	}

	@ConfigItem(keyName = "notifyDone", name = "Lap points done", position = 1, section = NOTIFICATIONS,
		description = "When you have all the vent and chamber points")
	default Notification notifyDone()
	{
		return Notification.OFF;
	}

	@ConfigItem(keyName = "notifyMove", name = "Boulder done", position = 3, section = NOTIFICATIONS,
		description = "Full game only. When it is time to stop mining and do something else")
	default Notification notifyMove()
	{
		return Notification.ON;
	}

	@ConfigItem(keyName = "notifyMelting", name = "Tile melting", position = 4, section = NOTIFICATIONS,
		description = "Full game only. When it is time to get off the hardened lava you stand on")
	default Notification notifyMelting()
	{
		return Notification.ON;
	}

	@ConfigItem(keyName = "notifyLeave", name = "Time to leave", position = 2, section = NOTIFICATIONS,
		description = "When the time or stability limit is reached")
	default Notification notifyLeave()
	{
		return Notification.ON;
	}
}
