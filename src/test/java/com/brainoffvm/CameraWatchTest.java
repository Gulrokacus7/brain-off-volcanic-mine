package com.brainoffvm;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.lang.reflect.Proxy;
import net.runelite.api.Client;
import org.junit.Test;

public class CameraWatchTest
{
	private double yaw = 1;

	@Test
	public void noticesTheCameraAndWhatElseMatters()
	{
		Client client = (Client) Proxy.newProxyInstance(getClass().getClassLoader(), new Class[]{Client.class},
			(proxy, method, args) -> method.getName().equals("getCameraFpYaw") ? (Object) (float) yaw
				: method.getReturnType() == float.class ? (Object) 0f : (Object) 0);
		CameraWatch watch = new CameraWatch();
		assertTrue("nothing drawn yet", watch.hasMoved(client, 5));
		assertFalse(watch.hasMoved(client, 5));
		assertTrue("a tick later", watch.hasMoved(client, 6));
		yaw = 1.5;
		assertTrue(watch.hasMoved(client, 6));
		assertFalse(watch.hasMoved(client, 6));
	}
}
