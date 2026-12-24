package com.brainoffvm;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.awt.Color;
import net.runelite.api.JagexColor;
import org.junit.Test;

public class LavaDimmerTest
{
	@Test
	public void darkensLavaAndNothingElse()
	{
		// The yellow of the lava, the brown edge and the dark rock, from a picture of the mine.
		assertTrue(LavaDimmer.isLava(JagexColor.rgbToHSL(0xE3CD2B, 1)));
		assertFalse(LavaDimmer.isLava(JagexColor.rgbToHSL(0x6E3214, 1)));
		assertFalse(LavaDimmer.isLava(JagexColor.rgbToHSL(0x232123, 1)));
		assertFalse("a corner that is not drawn", LavaDimmer.isLava(12345678));
		assertFalse(LavaDimmer.isLava(-1));
	}

	@Test
	public void keepsTheColourWhenDarkening()
	{
		int lava = 9 << 10 | 6 << 7 | 68;
		assertEquals(9 << 10 | 6 << 7 | 34, LavaDimmer.darken(lava, 50));
		assertEquals(lava, LavaDimmer.darken(lava, 0));
		assertEquals("a textured floor is only a lightness", 63, LavaDimmer.darken(126, 50));
		assertEquals(12345678, LavaDimmer.darken(12345678, 50));
	}

	@Test
	public void knowsTheMineByItsMap()
	{
		// Chunk 472, 1264 on plane 1 is the south west corner of the mine.
		int corner = 1 << 24 | 472 << 14 | 1264 << 3;
		int mine = 59 << 8 | 158;
		assertTrue(LavaDimmer.isFrom(new int[][][]{{{-1, corner}}}, 1, mine));
		assertFalse(LavaDimmer.isFrom(new int[][][]{{{-1, corner}}}, 1, 2));
		assertFalse(LavaDimmer.isFrom(new int[][][]{{{-1}}}, mine));
	}

	@Test
	public void startsFromTheOriginalEachTime()
	{
		int lava = 9 << 10 | 6 << 7 | 100;
		int rock = 3 << 10 | 2 << 7 | 100;
		int[] colors = {lava, rock, 90, -2};
		boolean[] textured = {false, false, true, false};
		LavaDimmer dimmer = new LavaDimmer();
		dimmer.dim(colors, textured, 50, LavaDimmer.NO_TINT);
		int[] once = colors.clone();
		assertArrayEquals(new int[]{9 << 10 | 6 << 7 | 50, rock, 45, -2}, once);
		dimmer.dim(colors, textured, 50, LavaDimmer.NO_TINT);
		assertArrayEquals("loading the mine again must not darken it twice", once, colors);
		dimmer.dim(colors, textured, 0, LavaDimmer.NO_TINT);
		assertArrayEquals("switched off", new int[]{lava, rock, 90, -2}, colors);
		dimmer.dim(null, textured, 50, LavaDimmer.NO_TINT);
	}

	@Test
	public void tintsWithoutChangingHowBrightItIs()
	{
		assertEquals(LavaDimmer.NO_TINT, LavaDimmer.tint(LavaDimmer.OWN_COLOR));
		int red = LavaDimmer.tint(new Color(200, 30, 20));
		int[] colors = {9 << 10 | 6 << 7 | 100, 3 << 10 | 2 << 7 | 100, 90};
		boolean[] textured = {false, false, true};
		LavaDimmer dimmer = new LavaDimmer();
		dimmer.dim(colors, textured, 50, red);
		assertArrayEquals(new int[]{red | 50, 3 << 10 | 2 << 7 | 100, 45}, colors);
		assertTrue("red", (red >> 10 & 63) < 3 && (red >> 7 & 7) > 4);
		dimmer.dim(colors, textured, 0, LavaDimmer.NO_TINT);
		assertArrayEquals("back to its own", new int[]{9 << 10 | 6 << 7 | 100, 3 << 10 | 2 << 7 | 100, 90}, colors);
	}
}
