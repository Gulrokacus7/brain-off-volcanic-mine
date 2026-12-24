package com.brainoffvm;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.util.HashMap;
import java.util.Map;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.GroundObject;
import net.runelite.api.Perspective;
import net.runelite.api.Point;
import net.runelite.api.TileObject;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldArea;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayUtil;

/** Fills in the object to click, and the one after it. */
class TargetOverlay extends Overlay
{
	private static final int FAINT = 40;
	private static final int STRONG = 105;
	private static final int STEADY = 60;
	private static final Font COUNTDOWN_FONT = FontManager.getRunescapeBoldFont().deriveFont(32f);
	/** Pixels between the boulder and its countdown. */
	private static final int ABOVE = 6;

	private final Client client;
	private final BrainOffVmPlugin plugin;
	private final BrainOffVmConfig config;
	private final RouteFinder routeFinder;
	private final CameraWatch camera = new CameraWatch();
	/** Outlines found since the camera last moved. Finding one for something as big as the boulder is slow. */
	private final Map<TileObject, Shape> outlines = new HashMap<>();

	@Inject
	TargetOverlay(Client client, BrainOffVmPlugin plugin, BrainOffVmConfig config, RouteFinder routeFinder)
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
		Step step = plugin.getStep();
		if (step == null)
		{
			outlines.clear();
			return null;
		}
		// Once a tick as well, for objects that move or change shape.
		if (camera.hasMoved(client, client.getTickCount()))
		{
			outlines.clear();
		}
		Target target = plugin.getClickTarget();
		Target after = plugin.getNextClickTarget();
		if (config.highlightFollowing() && after != Target.NONE && after != target)
		{
			draw(graphics, after, fill(config.followingColor(), STEADY), "Next");
		}
		if (config.highlightFollowing())
		{
			drawStop(graphics, plugin.getNextBoulderStop(), fill(config.followingColor(), STEADY));
		}
		if (config.highlightCurrent())
		{
			Target working = plugin.getWorkingOn();
			if (plugin.isWorkWrong())
			{
				draw(graphics, working, pulse(config.wrongColor(), System.currentTimeMillis(), config.flashSpeed()), null);
			}
			if (target != working)
			{
				draw(graphics, target, step.isWaiting() ? fill(config.waitColor(), STEADY)
					: pulse(config.currentColor(), System.currentTimeMillis(), config.flashSpeed()), label(step));
			}
			else if (!plugin.isWorkWrong())
			{
				// Already on it, so there is nothing to click.
				draw(graphics, target, fill(config.currentColor(), 0), label(step));
			}
		}
		if (config.boulderCountdown() && step == Step.MINE_BOULDER && plugin.isPlanningFullGame() && plugin.getCountdown().getSeconds() >= 0)
		{
			drawCountdown(graphics, plugin.getObject(target), plugin.getCountdown().getSeconds() + "s");
		}
		return null;
	}

	private String label(Step step)
	{
		if (step == Step.WAIT_ROCK && plugin.getRockTicks() > 0)
		{
			return StatusOverlay.seconds(plugin.getRockTicks());
		}
		if ((step == Step.GO_TO_STAIRS || step == Step.GO_TO_WEST_STAIRS) && plugin.getTicksLeft() > 0)
		{
			return StatusOverlay.seconds(plugin.getTicksLeft());
		}
		if (step == Step.WAIT_RESET)
		{
			return StatusOverlay.seconds(Math.max(0, plugin.getTicksLeft() - VentTracker.RESET_TICKS));
		}
		return null;
	}

	private void draw(Graphics2D graphics, Target target, Color color, String label)
	{
		TileObject object = plugin.getObject(target);
		if (object == null || object.getPlane() != client.getTopLevelWorldView().getPlane())
		{
			return;
		}
		Shape area = outlines.computeIfAbsent(object, TargetOverlay::outline);
		if (area != null)
		{
			paint(graphics, area, color);
		}
		if (label != null)
		{
			Point point = object.getCanvasTextLocation(graphics, label, 0);
			if (point != null)
			{
				OverlayUtil.renderTextLocation(graphics, point, label, opaque(color));
			}
		}
	}

	/** Large and above the boulder, to be read without looking for it. */
	private void drawCountdown(Graphics2D graphics, TileObject object, String text)
	{
		if (object == null || object.getPlane() != client.getTopLevelWorldView().getPlane())
		{
			return;
		}
		Shape area = outlines.computeIfAbsent(object, TargetOverlay::outline);
		if (area == null)
		{
			return;
		}
		Font before = graphics.getFont();
		graphics.setFont(COUNTDOWN_FONT);
		Rectangle bounds = area.getBounds();
		FontMetrics metrics = graphics.getFontMetrics();
		// Close to the top of the screen it moves down onto the boulder rather than out of sight.
		OverlayUtil.renderTextLocation(graphics, new Point((int) bounds.getCenterX() - metrics.stringWidth(text) / 2,
			Math.max(bounds.y - ABOVE, client.getViewportYOffset() + metrics.getAscent())), text, Color.WHITE);
		graphics.setFont(before);
	}

	/** The ground the boulder will come to rest on, as there is nothing to click there yet. */
	private void drawStop(Graphics2D graphics, WorldArea stop, Color color)
	{
		LocalPoint corner = stop == null ? null : routeFinder.toLocal(stop.toWorldPoint());
		if (corner == null)
		{
			return;
		}
		int toCentre = (stop.getWidth() - 1) * Perspective.LOCAL_HALF_TILE_SIZE;
		LocalPoint centre = corner.plus(toCentre, toCentre);
		Shape area = Perspective.getCanvasTileAreaPoly(client, centre, stop.getWidth());
		if (area != null)
		{
			paint(graphics, area, color);
			Point point = Perspective.getCanvasTextLocation(client, graphics, centre, "Next", 0);
			if (point != null)
			{
				OverlayUtil.renderTextLocation(graphics, point, "Next", opaque(color));
			}
		}
	}

	/** Smooth edges are slow over a large area, and do not show inside the border. */
	private void paint(Graphics2D graphics, Shape area, Color color)
	{
		if (color.getAlpha() > 0)
		{
			Object smooth = graphics.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
			graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
			graphics.setColor(color);
			graphics.fill(area);
			graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, smooth);
		}
		graphics.setColor(opaque(color));
		graphics.setStroke(new BasicStroke(config.clickThickness()));
		graphics.draw(area);
	}

	/** Around the whole object rather than each face that can be clicked, which takes far longer to work out. */
	private static Shape outline(TileObject object)
	{
		// The clickable part of a vent has next to no model, so mark its tile.
		Shape area = object instanceof GameObject ? ((GameObject) object).getConvexHull()
			: object instanceof GroundObject ? null : object.getClickbox();
		return area != null ? area : object.getCanvasTilePoly();
	}

	/** Fades the colour in and out, so the thing to click now stands out from the one after it. */
	static Color pulse(Color color, long millis, FlashSpeed speed)
	{
		if (speed == FlashSpeed.OFF)
		{
			return fill(color, STEADY);
		}
		double turn = 2 * Math.PI * Math.floorMod(millis, (long) speed.getMillis()) / speed.getMillis();
		// Eases at both ends rather than turning around sharply, which is hard on the eyes.
		double phase = (1 - Math.cos(turn)) / 2;
		return fill(color, (int) Math.round(FAINT + phase * (STRONG - FAINT)));
	}

	private static Color fill(Color color, int alpha)
	{
		return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
	}

	private static Color opaque(Color color)
	{
		return fill(color, 255);
	}
}
