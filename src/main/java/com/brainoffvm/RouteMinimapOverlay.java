package com.brainoffvm;

import java.awt.BasicStroke;
import java.awt.Dimension;
import java.awt.Graphics2D;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Perspective;
import net.runelite.api.Point;
import net.runelite.api.coords.LocalPoint;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/** The same line on the minimap. */
class RouteMinimapOverlay extends Overlay
{
	private static final BasicStroke LINE = new BasicStroke(2);

	private final Client client;
	private final BrainOffVmPlugin plugin;
	private final BrainOffVmConfig config;

	@Inject
	RouteMinimapOverlay(Client client, BrainOffVmPlugin plugin, BrainOffVmConfig config)
	{
		super(plugin);
		this.client = client;
		this.plugin = plugin;
		this.config = config;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (plugin.getStep() == null || !config.pathMinimap())
		{
			return null;
		}
		graphics.setColor(config.currentColor());
		graphics.setStroke(LINE);
		Point previous = null;
		for (LocalPoint tile : plugin.getRoute().getTiles())
		{
			// Null once the tile is off the edge of the minimap.
			Point point = Perspective.localToMinimap(client, tile);
			if (point != null && previous != null)
			{
				graphics.drawLine(previous.getX(), previous.getY(), point.getX(), point.getY());
			}
			previous = point;
		}
		return null;
	}
}
