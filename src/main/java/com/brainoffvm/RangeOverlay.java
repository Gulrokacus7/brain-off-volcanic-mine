package com.brainoffvm;

import java.awt.BasicStroke;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Perspective;
import net.runelite.api.Point;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * A thin line around the player at the range of a lava beast. It is a square because the game
 * counts a diagonal step as one tile. Beasts have only been seen to shoot from further than 10 at someone on the move.
 */
class RangeOverlay extends Overlay
{
	private static final BasicStroke LINE = new BasicStroke(1);

	private final Client client;
	private final BrainOffVmPlugin plugin;
	private final BrainOffVmConfig config;
	private final CameraWatch camera = new CameraWatch();
	private Path2D line;

	@Inject
	RangeOverlay(Client client, BrainOffVmPlugin plugin, BrainOffVmConfig config)
	{
		super(plugin);
		this.client = client;
		this.plugin = plugin;
		this.config = config;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_SCENE);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (!plugin.isOnLowerFloor() || !config.beastRange())
		{
			return null;
		}
		WorldView view = client.getTopLevelWorldView();
		// Smooth lines this long are slow, and this is drawn every frame.
		graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
		graphics.setStroke(LINE);
		// Where the game has you, which is what range is measured from, rather than where the animation is.
		LocalPoint player = LocalPoint.fromWorld(view, client.getLocalPlayer().getWorldLocation());
		if (player == null)
		{
			return null;
		}
		graphics.setColor(config.beastRangeColor());
		if (camera.hasMoved(client, player.getX(), player.getY(), view.getPlane(), config.beastReach()) || line == null)
		{
			line = outline(view, player, config.beastReach());
		}
		graphics.draw(line);
		return null;
	}

	/** One tile at a time, so the line follows the ground and the parts off screen can be left out. */
	private Path2D outline(WorldView view, LocalPoint player, int tiles)
	{
		int[][] corners = corners(player.getX(), player.getY(), tiles);
		int steps = 2 * tiles + 1;
		Path2D path = new Path2D.Double();
		boolean drawing = false;
		for (int side = 0; side < corners.length; side++)
		{
			int[] from = corners[side];
			int[] to = corners[(side + 1) % corners.length];
			for (int i = side == 0 ? 0 : 1; i <= steps; i++)
			{
				LocalPoint local = new LocalPoint(from[0] + (to[0] - from[0]) * i / steps,
					from[1] + (to[1] - from[1]) * i / steps, view);
				Point point = local.isInScene() ? Perspective.localToCanvas(client, local, view.getPlane()) : null;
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
		}
		return path;
	}

	/** The outer corners of the square, going round, from the middle of the player's tile. */
	static int[][] corners(int x, int y, int tiles)
	{
		int reach = tiles * Perspective.LOCAL_TILE_SIZE + Perspective.LOCAL_TILE_SIZE / 2;
		return new int[][]{{x - reach, y - reach}, {x + reach, y - reach}, {x + reach, y + reach}, {x - reach, y + reach}};
	}
}
