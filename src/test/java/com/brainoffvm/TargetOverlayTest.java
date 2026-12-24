package com.brainoffvm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.awt.Color;
import org.junit.Test;

public class TargetOverlayTest
{
	@Test
	public void pulsesWithoutLosingTheColour()
	{
		int faintest = 255;
		int strongest = 0;
		for (long t = 0; t < 5000; t++)
		{
			Color now = TargetOverlay.pulse(Color.CYAN, t, FlashSpeed.SLOW);
			assertEquals(Color.CYAN.getRGB(), new Color(now.getRed(), now.getGreen(), now.getBlue()).getRGB());
			faintest = Math.min(faintest, now.getAlpha());
			strongest = Math.max(strongest, now.getAlpha());
		}
		assertTrue(faintest > 0);
		assertTrue("the object has to stay visible underneath", strongest < 180);
		assertTrue(strongest - faintest > 60);
	}

	@Test
	public void pulsesGently()
	{
		int most = 0;
		for (long t = 0; t < 5000; t += 10)
		{
			most = Math.max(most, Math.abs(TargetOverlay.pulse(Color.RED, t + 100, FlashSpeed.SLOW).getAlpha()
				- TargetOverlay.pulse(Color.RED, t, FlashSpeed.SLOW).getAlpha()));
		}
		assertTrue("changes by " + most + " in a tenth of a second", most <= 10);
	}

	@Test
	public void flashesAtTheChosenSpeed()
	{
		for (FlashSpeed speed : FlashSpeed.values())
		{
			Color start = TargetOverlay.pulse(Color.CYAN, 0, speed);
			assertTrue(start.getAlpha() > 0);
			assertEquals("back where it started", start, TargetOverlay.pulse(Color.CYAN, speed.getMillis(), speed));
			assertEquals("only Off keeps still", speed == FlashSpeed.OFF,
				start.equals(TargetOverlay.pulse(Color.CYAN, Math.max(500, speed.getMillis() / 2), speed)));
		}
	}
}
