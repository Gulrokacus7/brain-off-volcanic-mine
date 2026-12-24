package com.brainoffvm;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.WeakHashMap;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.Model;
import net.runelite.api.NPC;
import net.runelite.api.Point;
import net.runelite.api.Projectile;
import net.runelite.api.Renderable;
import net.runelite.api.Tile;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.GameObjectSpawned;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.PreMapLoad;
import net.runelite.api.events.ProjectileMoved;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.gameval.SpotanimID;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Measures how far lava beasts can shoot. For development only: it lives with the tests, is not part of the plugin,
 * and writes to the log without showing anything in game.
 */
@PluginDescriptor(name = "VM beast range (testing)", description = "Logs how far away lava beasts are when they fire")
public class BeastRangePlugin extends Plugin
{
	private static final Logger LOG = LoggerFactory.getLogger(BeastRangePlugin.class);
	/** Two attacks. A beast that has been silent for longer is not able or willing to shoot. */
	private static final int QUIET_TICKS = 12;
	private static final int REPORT_TICKS = 100;

	@Inject
	private Client client;

	private final Set<Projectile> seen = Collections.newSetFromMap(new WeakHashMap<>());
	/** Beasts by index, with the tick they last fired or appeared. */
	private final Map<Integer, Integer> lastShot = new HashMap<>();
	private final Map<Integer, Integer> distanceBefore = new HashMap<>();
	private WorldPoint lastPlace;
	/** A beast commits to a shot before it shows, so only shots at someone standing still tell the real range. */
	private int stillTicks;
	private final Map<Integer, Integer> shots = new TreeMap<>();
	private final Map<Integer, Integer> quiet = new TreeMap<>();
	/** The same by distance from the edge and from the south west tile, to see which one decides. Standing still only. */
	private final Map<String, Integer> shotsBoth = new TreeMap<>();
	private final Map<String, Integer> quietBoth = new TreeMap<>();
	private static final int SETTLED_TICKS = 4;
	private static final int FAR = 20;
	private boolean changed;

	@Subscribe
	public void onProjectileMoved(ProjectileMoved event)
	{
		Projectile projectile = event.getProjectile();
		if (projectile.getId() != SpotanimID.LAVABEAST_BOMB_PROJ || !seen.add(projectile))
		{
			return;
		}
		NPC beast = nearestBeast(projectile.getX1(), projectile.getY1());
		if (beast == null)
		{
			LOG.info("VMRANGE shot with no beast in sight");
			return;
		}
		int distance = distance(beast);
		LOG.info("VMRANGE shot at distance {} (standing still for {} ticks), started {} tiles from the beast", distance,
			stillTicks, gap(beast, projectile.getX1(), projectile.getY1()) / 128);
		shots.merge(distance, 1, Integer::sum);
		if (stillTicks >= SETTLED_TICKS)
		{
			shotsBoth.merge(both(beast), 1, Integer::sum);
		}
		lastShot.put(beast.getIndex(), client.getTickCount());
		changed = true;
	}

	/** Which scenery the bright yellow of the mine belongs to. Runs before the plugin darkens it. */
	@Subscribe(priority = 1)
	public void onPreMapLoad(PreMapLoad event)
	{
		if (!event.getScene().isInstance())
		{
			return;
		}
		Map<String, Integer> yellow = new TreeMap<>();
		for (Tile[][] plane : event.getScene().getTiles())
		{
			for (Tile[] column : plane)
			{
				for (Tile tile : column)
				{
					if (tile == null)
					{
						continue;
					}
					if (tile.getGroundObject() != null)
					{
						count(yellow, "ground " + tile.getGroundObject().getId(), tile.getGroundObject().getRenderable());
					}
					for (GameObject object : tile.getGameObjects())
					{
						if (object != null)
						{
							count(yellow, "object " + object.getId(), object.getRenderable());
						}
					}
				}
			}
		}
		LOG.info("VMFLOOR {}", yellow);
	}

	private static void count(Map<String, Integer> yellow, String name, Renderable renderable)
	{
		if (!(renderable instanceof Model))
		{
			yellow.merge(name + " animated", 1, Integer::sum);
			return;
		}
		Model model = (Model) renderable;
		for (int i = 0; i < model.getFaceCount(); i++)
		{
			short texture = model.getFaceTextures() == null ? -1 : model.getFaceTextures()[i];
			if (texture != -1 || LavaDimmer.isLava(model.getFaceColors1()[i]))
			{
				yellow.merge(name + (texture == -1 ? " yellow" : " texture " + texture), 1, Integer::sum);
			}
		}
	}

	/** The real resting places, to replace the guesses in BoulderStops. */
	@Subscribe
	public void onGameObjectSpawned(GameObjectSpawned event)
	{
		GameObject object = event.getGameObject();
		if (object.getId() == ObjectID.FOSSIL_VOLCANO_STEPPING || object.getId() == ObjectID.FOSSIL_VOLCANO_STEPPING_2)
		{
			LOG.info("VMLAVA {} at {} on tick {}", object.getId() == ObjectID.FOSSIL_VOLCANO_STEPPING ? "hard" : "melting",
				object.getWorldLocation(), client.getTickCount());
		}
		if (BoulderTracker.isBoulder(object.getId()))
		{
			Point min = object.getSceneMinLocation();
			Point max = object.getSceneMaxLocation();
			WorldPoint corner = WorldPoint.fromLocalInstance(client,
				LocalPoint.fromScene(min.getX(), min.getY(), object.getWorldView()), object.getPlane());
			LOG.info("VMBOULDER {} at {}, {} by {}", object.getId(), corner, max.getX() - min.getX() + 1,
				max.getY() - min.getY() + 1);
		}
	}

	@Subscribe
	public void onGameTick(GameTick tick)
	{
		distanceBefore.clear();
		WorldPoint here = client.getLocalPlayer().getWorldLocation();
		stillTicks = here.equals(lastPlace) ? stillTicks + 1 : 0;
		lastPlace = here;
		for (NPC npc : client.getTopLevelWorldView().npcs())
		{
			if (npc.getId() != NpcID.FOSSIL_MINE_LAVABEAST)
			{
				continue;
			}
			int distance = distance(npc);
			distanceBefore.put(npc.getIndex(), distance);
			int last = lastShot.computeIfAbsent(npc.getIndex(), i -> client.getTickCount());
			if (client.getTickCount() - last > QUIET_TICKS)
			{
				quiet.merge(distance, 1, Integer::sum);
				if (stillTicks > QUIET_TICKS && distance <= FAR)
				{
					quietBoth.merge(both(npc), 1, Integer::sum);
				}
				changed = true;
			}
		}
		lastShot.keySet().retainAll(distanceBefore.keySet());
		if (changed && client.getTickCount() % REPORT_TICKS == 0)
		{
			LOG.info("VMRANGE so far: shots by distance {}, quiet ticks by distance {}", shots, quiet);
			LOG.info("VMBOTH edge/south west, size: shots {}, quiet {}", shotsBoth, quietBoth);
			changed = false;
		}
	}

	/** The game does not say which beast fired, but the shot starts on top of it. */
	private NPC nearestBeast(int x, int y)
	{
		NPC nearest = null;
		for (NPC npc : client.getTopLevelWorldView().npcs())
		{
			if (npc.getId() == NpcID.FOSSIL_MINE_LAVABEAST && (nearest == null || gap(npc, x, y) < gap(nearest, x, y)))
			{
				nearest = npc;
			}
		}
		return nearest;
	}

	private static int gap(NPC beast, int x, int y)
	{
		return Math.max(Math.abs(beast.getLocalLocation().getX() - x), Math.abs(beast.getLocalLocation().getY() - y));
	}

	private String both(NPC beast)
	{
		WorldPoint player = client.getLocalPlayer().getWorldLocation();
		boolean sight = beast.getWorldArea().hasLineOfSightTo(client.getTopLevelWorldView(), player.toWorldArea());
		return String.format("%02d/%02d size %d%s", distance(beast), beast.getWorldLocation().distanceTo2D(player),
			beast.getWorldArea().getWidth(), sight ? "" : " no sight");
	}

	/** Tiles from the nearest edge of the beast, which is how attack range is counted. */
	private int distance(NPC beast)
	{
		WorldPoint player = client.getLocalPlayer().getWorldLocation();
		return beast.getWorldArea().distanceTo2D(player);
	}
}
