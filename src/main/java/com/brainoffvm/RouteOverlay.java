package com.brainoffvm;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Perspective;
import net.runelite.api.Point;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayUtil;

/**
 * Draws the line to walk and the numbered tiles to throw water from. RuneLite's old helper was removed for
 * something close to this, so it is kept apart from the rest: see the README.
 */
class RouteOverlay extends Overlay
{
	private static final BasicStroke LINE = new BasicStroke(3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);

	/** Drawn under the line, which would otherwise be hard to see on lava. */
	private static final BasicStroke LINE_EDGE = new BasicStroke(6, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
	private static final Color EDGE = new Color(0, 0, 0, 130);

	private static final BasicStroke PIVOT_EDGE = new BasicStroke(1.5f);
	private static final int PIVOT_SIZE = 12;

	private final Client client;
	private final BrainOffVmPlugin plugin;
	private final BrainOffVmConfig config;
	private final RouteFinder routeFinder;

	@Inject
	RouteOverlay(Client client, BrainOffVmPlugin plugin, BrainOffVmConfig config, RouteFinder routeFinder)
	{
		super(plugin);
		this.client = client;
		this.plugin = plugin;
		this.config = config;
		this.routeFinder = routeFinder;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_SCENE);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (plugin.getStep() == null)
		{
			return null;
		}
		if (config.nextStop())
		{
			drawNext(graphics, plugin.getNextRoute());
		}
		if (config.pathLine())
		{
			drawLine(graphics, plugin.getRoute().getTiles(), config.currentColor());
		}
		if (config.crossingTiles())
		{
			drawCrossings(graphics);
			// The numbers say it all when there is a turn to make first.
			if (plugin.getRoute().getTurn() == null)
			{
				drawPivots(graphics, plugin.getRoute(), config.currentColor());
			}
			drawSafeTile(graphics, plugin.getRoute());
		}
		return null;
	}

	/** Where to go when the hardened lava underfoot is about to melt. */
	private void drawSafeTile(Graphics2D graphics, Route route)
	{
		// With lava still to harden on the way, the label is on the tile to throw from instead.
		if (isMelting() && route.getStand() == null && route.getTiles().size() > 1)
		{
			LocalPoint end = route.getTiles().get(route.getTiles().size() - 1);
			drawTile(graphics, end, config.currentColor(), moveHere());
		}
	}

	private boolean isMelting()
	{
		return plugin.getMeltsIn() >= 0 || plugin.isMelting();
	}

	private String moveHere()
	{
		return plugin.getMeltsIn() < 0 ? "Move here" : "Move here in " + StatusOverlay.seconds(plugin.getMeltsIn());
	}

	/** The same as for the current route, for once the boulder breaks. */
	private void drawNext(Graphics2D graphics, Route next)
	{
		if (next.getTiles().isEmpty())
		{
			return;
		}
		Color color = config.nextColor();
		drawLine(graphics, next.getTiles(), color);
		for (LocalPoint lava : next.getLava())
		{
			drawTile(graphics, lava, color, null);
		}
		drawPivots(graphics, next, color);
		String when = "Next in " + plugin.getCountdown().getSeconds() + "s";
		LocalPoint end = next.getTiles().get(next.getTiles().size() - 1);
		if (next.getStand() == null)
		{
			drawTile(graphics, end, color, when);
		}
		else
		{
			drawTile(graphics, next.getStand(), color, when + ": face " + next.getFacing() + " + vessel");
		}
	}

	private void drawLine(Graphics2D graphics, List<LocalPoint> tiles, Color color)
	{
		graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		int plane = client.getTopLevelWorldView().getPlane();
		Path2D path = new Path2D.Double();
		boolean drawing = false;
		for (LocalPoint tile : tiles)
		{
			Point point = Perspective.localToCanvas(client, tile, plane);
			if (point != null && drawing)
			{
				path.lineTo(point.getX(), point.getY());
			}
			else if (point != null)
			{
				path.moveTo(point.getX(), point.getY());
			}
			drawing = point != null;
		}
		graphics.setColor(EDGE);
		graphics.setStroke(LINE_EDGE);
		graphics.draw(path);
		graphics.setColor(color);
		graphics.setStroke(LINE);
		graphics.draw(path);
	}

	private void drawCrossings(Graphics2D graphics)
	{
		Route route = plugin.getRoute();
		if (plugin.isHeadingToVents())
		{
			WorldView view = client.getTopLevelWorldView();
			for (Crossing crossing : Crossing.values())
			{
				for (WorldPoint point : crossing.getLava())
				{
					LocalPoint lava = routeFinder.toLocal(point);
					if (lava != null && routeFinder.isLava(view, lava))
					{
						drawTile(graphics, lava, config.waitColor(), null);
					}
				}
				if (crossing.getNumber() != route.getCrossingNumber())
				{
					drawTile(graphics, routeFinder.toLocal(crossing.getStand()), Color.LIGHT_GRAY,
						String.valueOf(crossing.getNumber()));
				}
			}
		}
		else if (plugin.isFullGame())
		{
			for (LocalPoint lava : route.getLava())
			{
				drawTile(graphics, lava, config.waitColor(), null);
			}
			// Lining up for the first throw takes two clicks, numbered 1 and 2.
			int clicks = route.getTurn() == null ? 1 : 2;
			for (int i = 1; i < route.getStands().size(); i++)
			{
				drawTile(graphics, route.getStands().get(i), Color.LIGHT_GRAY, String.valueOf(i + clicks));
			}
		}
		if (route.getStand() != null)
		{
			String number = plugin.isFullGame() ? "1: "
				: route.getCrossingNumber() > 0 ? route.getCrossingNumber() + ": " : "";
			LocalPoint turn = route.getTurn();
			if (turn != null)
			{
				// Going straight to the throwing tile would leave you facing the wrong way, so only this one stands out.
				drawTile(graphics, route.getStand(), Color.LIGHT_GRAY, (plugin.isFullGame() ? "2: " : number) + route.getFacing() + " + vessel");
				drawTile(graphics, turn, config.currentColor(),
					(plugin.isFullGame() ? "1: " : "First: ") + (isMelting() ? moveHere() : "Click here"));
				return;
			}
			drawTile(graphics, route.getStand(), config.currentColor(),
				(isMelting() && !route.isAtLava() ? moveHere() : number + "Stand here") + ", face " + route.getFacing() + " + vessel");
		}
	}

	/** A dot on each tile to click. Only the next one says what to do there, if there is anything to say. */
	private void drawPivots(Graphics2D graphics, Route route, Color color)
	{
		int plane = client.getTopLevelWorldView().getPlane();
		boolean next = true;
		for (Map.Entry<LocalPoint, String> pivot : route.getPivots().entrySet())
		{
			Point point = Perspective.localToCanvas(client, pivot.getKey(), plane);
			if (point != null)
			{
				graphics.setColor(next ? color : Color.LIGHT_GRAY);
				graphics.fillOval(point.getX() - PIVOT_SIZE / 2, point.getY() - PIVOT_SIZE / 2, PIVOT_SIZE, PIVOT_SIZE);
				graphics.setColor(Color.BLACK);
				graphics.setStroke(PIVOT_EDGE);
				graphics.drawOval(point.getX() - PIVOT_SIZE / 2, point.getY() - PIVOT_SIZE / 2, PIVOT_SIZE, PIVOT_SIZE);
				if (next && !pivot.getValue().isEmpty())
				{
					// Below the dot, clear of the label on the throwing tile next to it.
					String label = "Stop, then step " + pivot.getValue();
					int width = graphics.getFontMetrics().stringWidth(label);
					OverlayUtil.renderTextLocation(graphics, new Point(point.getX() - width / 2,
						point.getY() + PIVOT_SIZE + graphics.getFontMetrics().getAscent()), label, Color.WHITE);
				}
			}
			next = false;
		}
	}

	private void drawTile(Graphics2D graphics, LocalPoint tile, Color color, String label)
	{
		if (tile == null)
		{
			return;
		}
		Polygon polygon = Perspective.getCanvasTilePoly(client, tile);
		if (polygon != null)
		{
			OverlayUtil.renderPolygon(graphics, polygon, color);
		}
		if (label != null)
		{
			Point point = Perspective.getCanvasTextLocation(client, graphics, tile, label, 0);
			if (point != null)
			{
				// White, because the colours of the tiles are hard to read on lava.
				OverlayUtil.renderTextLocation(graphics, point, label, Color.WHITE);
			}
		}
	}
}
