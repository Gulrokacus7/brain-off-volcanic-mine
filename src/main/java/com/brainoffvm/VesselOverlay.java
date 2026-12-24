package com.brainoffvm;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import javax.inject.Inject;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.widgets.WidgetItem;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.WidgetItemOverlay;
import net.runelite.client.ui.overlay.components.TextComponent;

/** Shows the throws left on the heat-proof vessel, and outlines it when standing on a tile to throw water from. */
class VesselOverlay extends WidgetItemOverlay
{
	/** Getting out takes about five throws. */
	private static final int VERY_LOW = 5;
	private static final int LOW = 12;

	private final BrainOffVmPlugin plugin;
	private final BrainOffVmConfig config;
	private final ItemManager itemManager;

	@Inject
	VesselOverlay(BrainOffVmPlugin plugin, BrainOffVmConfig config, ItemManager itemManager)
	{
		this.plugin = plugin;
		this.config = config;
		this.itemManager = itemManager;
		showOnInventory();
		showOnEquipment();
	}

	@Override
	public void renderItemOverlay(Graphics2D graphics, int itemId, WidgetItem item)
	{
		if (itemId != ItemID.FOSSIL_MINE_WATER_CONTAINER)
		{
			return;
		}
		Rectangle bounds = item.getCanvasBounds();
		if (config.vesselCount())
		{
			drawCount(graphics, bounds);
		}
		if (!plugin.getRoute().isAtLava() || !config.highlightVessel())
		{
			return;
		}
		BufferedImage outline = itemManager.getItemOutline(itemId, item.getQuantity(), config.currentColor());
		graphics.drawImage(outline, bounds.x, bounds.y, null);
		graphics.setColor(config.currentColor());
		graphics.draw(bounds);
	}

	private void drawCount(Graphics2D graphics, Rectangle bounds)
	{
		int left = plugin.getWaterLeft();
		graphics.setFont(FontManager.getRunescapeSmallFont());
		TextComponent text = new TextComponent();
		text.setText(plugin.isWaterKnown() ? String.valueOf(left) : "?");
		text.setColor(left < plugin.getRoute().getThrowsTotal() || left <= VERY_LOW ? Color.RED
			: left <= LOW ? Color.YELLOW : Color.WHITE);
		text.setPosition(new Point(bounds.x, bounds.y + graphics.getFontMetrics().getAscent()));
		text.render(graphics);
	}
}
