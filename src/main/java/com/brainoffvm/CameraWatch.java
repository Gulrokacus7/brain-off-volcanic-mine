package com.brainoffvm;

import java.util.Arrays;
import net.runelite.api.Client;

/** Tells whether something drawn in the world would still end up in the same place on screen. */
class CameraWatch
{
	private double[] last = {};

	/** Whether the camera, or any of the other things the drawing depends on, is different from the last time. */
	boolean hasMoved(Client client, double... others)
	{
		double[] now = Arrays.copyOf(new double[]{client.getCameraFpX(), client.getCameraFpY(), client.getCameraFpZ(),
			client.getCameraFpPitch(), client.getCameraFpYaw(), client.getScale(), client.getViewportWidth(),
			client.getViewportHeight(), client.getViewportXOffset(), client.getViewportYOffset()}, 10 + others.length);
		System.arraycopy(others, 0, now, 10, others.length);
		boolean moved = !Arrays.equals(now, last);
		last = now;
		return moved;
	}
}
