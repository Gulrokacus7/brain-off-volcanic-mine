package com.brainoffvm;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

class StatusOverlay extends OverlayPanel
{
	private static final int WIDTH = 190;

	private final BrainOffVmPlugin plugin;
	private final BrainOffVmConfig config;

	@Inject
	StatusOverlay(BrainOffVmPlugin plugin, BrainOffVmConfig config)
	{
		super(plugin);
		this.plugin = plugin;
		this.config = config;
		setPosition(OverlayPosition.TOP_CENTER);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		Step step = plugin.getStep();
		if (step == null && plugin.getSupplies().isEmpty() || !config.statusPanel())
		{
			return null;
		}
		panelComponent.setPreferredSize(new Dimension(WIDTH, 0));
		panelComponent.getChildren().add(TitleComponent.builder().text("Volcanic Mine").build());
		if (step == null)
		{
			addSupplies();
			return super.render(graphics);
		}
		panelComponent.getChildren().add(LineComponent.builder()
			.left(instruction(step)).leftColor(config.currentColor()).build());

		String reason = plugin.isFullGame() ? plugin.getPlan().getReason() : null;
		if (reason != null && plugin.getPhase() == Phase.GAME)
		{
			panelComponent.getChildren().add(LineComponent.builder().left(reason).leftColor(Color.LIGHT_GRAY).build());
		}
		addSupplies();
		if (plugin.isOreLost())
		{
			panelComponent.getChildren().add(LineComponent.builder()
				.left("Inventory full: ore will be lost").leftColor(Color.RED).build());
		}
		if (plugin.isStranded())
		{
			panelComponent.getChildren().add(LineComponent.builder()
				.left("Not enough water to reach the stairs. Teleport out!").leftColor(Color.RED).build());
		}
		if (plugin.isMelting())
		{
			panelComponent.getChildren().add(LineComponent.builder()
				.left("Move! This tile is melting").leftColor(Color.RED).build());
		}
		else if (plugin.getMeltsIn() >= 0)
		{
			panelComponent.getChildren().add(LineComponent.builder()
				.left("Change tile, this one melts in").leftColor(Color.ORANGE)
				.right(seconds(plugin.getMeltsIn())).build());
		}
		if (config.prayerLeftOn() && plugin.isPrayerLeftOn())
		{
			panelComponent.getChildren().add(LineComponent.builder()
				.left("Prayer is still on").leftColor(Color.ORANGE).build());
		}

		if (plugin.getPhase() == Phase.LOBBY)
		{
			line("Starts in", seconds(plugin.getTicksLeft()));
		}
		else if (plugin.getPhase() == Phase.GAME)
		{
			Step following = plugin.getFollowing();
			if (following != null)
			{
				panelComponent.getChildren().add(LineComponent.builder()
					.left("Then: " + following.getText()).leftColor(Color.LIGHT_GRAY).build());
			}
			if (plugin.getLapTicks() > 0)
			{
				line("Time", clock(plugin.getLapTicks()));
			}
			PointTracker points = plugin.getPointTracker();
			line("Points", String.valueOf(Math.max(0, points.getPoints())));
			if (plugin.isFullGame())
			{
				addFullGame();
			}
			else
			{
				line("Vents", ((points.isVentBChecked() ? 1 : 0) + (points.isVentCChecked() ? 1 : 0)) + "/2");
			}
			line("Chamber", points.getCaps() + "/" + LapPlanner.MAX_CAPS);
			int water = plugin.getWaterLeft();
			boolean enough = water >= plugin.getRoute().getThrowsTotal();
			panelComponent.getChildren().add(LineComponent.builder()
				.left("Water").right(water + "/" + plugin.getWaterCapacity())
				.rightColor(enough ? Color.WHITE : Color.RED).build());
			if (plugin.getRockTicks() > 0)
			{
				line("Rock back in", seconds(plugin.getRockTicks()));
			}
		}

		LapStats stats = plugin.getStats();
		if (config.sessionStats() && stats.getBestTicks() > 0)
		{
			line("Best lap", clock(stats.getBestTicks()));
		}
		if (config.sessionStats() && stats.getLaps() > 0)
		{
			if (stats.getLastTicks() > 0)
			{
				line("Last lap", clock(stats.getLastTicks()));
			}
			line("Laps", String.valueOf(stats.getLaps()));
			line("Points/hr", String.format("%,d", stats.pointsPerHour()));
		}
		return super.render(graphics);
	}

	/** Green when there is enough, orange for a suggestion, red for what you cannot do without. */
	private void addSupplies()
	{
		if (plugin.getSupplies().isEmpty())
		{
			return;
		}
		panelComponent.getChildren().add(LineComponent.builder().left("Bring").right("Have / want").build());
		for (SupplyCheck.Line supply : plugin.getSupplies())
		{
			Color color = supply.isEnough() ? Color.GREEN : supply.isRequired() ? Color.RED : Color.ORANGE;
			panelComponent.getChildren().add(LineComponent.builder().left(supply.getName())
				.right(supply.getHave() + " / " + supply.getWant()
					+ (supply.getPotionsShort() > 0 ? " (+" + supply.getPotionsShort() + " pot)" : "")).rightColor(color).build());
		}
	}

	private void addFullGame()
	{
		BoulderTracker boulder = plugin.getBoulder();
		line("Time left", clock(plugin.getTicksLeft()));
		line("Boulder", boulder.getStage() > BoulderTracker.STAGES ? "Done"
			: boulder.getStage() + "/" + BoulderTracker.STAGES + ", ~" + seconds(boulder.getTicksToBreak()));
		int risk = (int) Math.round(plugin.getRisk() * 100);
		panelComponent.getChildren().add(LineComponent.builder()
			.left(plugin.getTicksLeft() > VentTracker.RESET_TICKS ? "Erupts before 5:00" : "Eruption risk").right(risk + "%")
			.rightColor(risk > config.riskLimit() ? Color.RED : Color.WHITE).build());
	}

	private String instruction(Step step)
	{
		Route route = plugin.getRoute();
		if (plugin.isFullGame() && plugin.getPhase() == Phase.GAME)
		{
			if (route.isAtLava())
			{
				return "Use the heat-proof vessel, then: " + step.getText().toLowerCase();
			}
			if (needsTurn(route))
			{
				return "Face " + route.getFacing() + " first: click 1, then 2";
			}
			Target click = plugin.getClickTarget();
			return click.name().startsWith("HOLE") ? "Take the gas hole, then: " + step.getText().toLowerCase()
				: step.getText();
		}
		if (route.isAtLava())
		{
			return "Use the heat-proof vessel";
		}
		if (needsTurn(route))
		{
			return "Face " + route.getFacing() + " first: click the marked tile";
		}
		return route.getCrossingNumber() > 0 ? "Go to tile " + route.getCrossingNumber() : step.getText();
	}

	/** On the tile to throw from, but not facing the lava. */
	private static boolean needsTurn(Route route)
	{
		return route.getTurn() != null && route.getStand().equals(route.getTiles().get(0));
	}

	private void line(String left, String right)
	{
		panelComponent.getChildren().add(LineComponent.builder().left(left).right(right).build());
	}

	static String clock(int ticks)
	{
		int seconds = (int) (ticks * BrainOffVmPlugin.TICK_SECONDS);
		return String.format("%d:%02d", seconds / 60, seconds % 60);
	}

	static String seconds(int ticks)
	{
		return (int) Math.ceil(ticks * BrainOffVmPlugin.TICK_SECONDS) + "s";
	}
}
