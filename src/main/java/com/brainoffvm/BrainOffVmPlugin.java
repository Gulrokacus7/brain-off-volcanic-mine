package com.brainoffvm;

import com.google.inject.Provides;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.Tile;
import net.runelite.api.Scene;
import net.runelite.api.Skill;
import net.runelite.api.SoundEffectID;
import net.runelite.api.SoundEffectVolume;
import net.runelite.api.TileObject;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameObjectDespawned;
import net.runelite.api.events.GameObjectSpawned;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.GroundObjectDespawned;
import net.runelite.api.events.GroundObjectSpawned;
import net.runelite.api.events.NpcChanged;
import net.runelite.api.events.NpcSpawned;
import net.runelite.api.events.PreMapLoad;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.Notifier;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.OverlayManager;

@Slf4j
@PluginDescriptor(
	name = "Brain Off Volcanic Mine",
	description = "Highlights the next thing to click in the solo Volcanic Mine: quick 400 point laps or full games",
	tags = {"volcanic", "mine", "vm", "mining", "solo", "fossil", "island", "guide"}
)
public class BrainOffVmPlugin extends Plugin
{
	static final double TICK_SECONDS = 0.6;

	private static final int REGION_NORTH = 15263;
	private static final int REGION_SOUTH = 15262;
	private static final int UPPER_PLANE = 3;
	private static final int STATE_GAME = 2;
	private static final int ROCK_RESPAWN_TICKS = 25;
	private static final int INVENTORY_SIZE = 28;
	private static final int ENTRANCE_RANGE = 20;
	private static final int EXIT_RANGE = 4;
	private static final int CHAMBER_RANGE = 4;
	private static final int THROW_RANGE = 3;
	private static final int SMALL_VESSEL = 35;
	private static final int LARGE_VESSEL = 70;
	/** Show the next trip this long before the boulder breaks. */
	private static final int GET_READY_TICKS = 25;
	/** With more water than this there is always enough to get out, so it is not worth working out. */
	private static final int AMPLE_WATER = 28;
	/** For a throw or two that goes the wrong way. */
	static final int SPARE_WATER = 3;
	private static final String BEST_KEY = "bestLapTicks";
	private static final String ACCESS_KEY = "permanentAccess";
	private static final String STOPS_KEY = "boulderStops";
	private static final String CHANNEL_KEY = "blockedLava";
	private static final String USE_KEY = "supplyUse";
	private static final String TRIPS_KEY = "supplyTrips";
	/** Longer than a loading screen. */
	private static final int AWAY_TICKS = 10;
	private static final int SETTLE_TICKS = 3;

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private BrainOffVmConfig config;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private TargetOverlay targetOverlay;

	@Inject
	private StatusOverlay statusOverlay;

	@Inject
	private VesselOverlay vesselOverlay;

	@Inject
	private RangeOverlay rangeOverlay;

	@Inject
	private RouteOverlay routeOverlay;

	@Inject
	private RouteMinimapOverlay routeMinimapOverlay;

	@Inject
	private RouteFinder routeFinder;

	@Inject
	private ConfigManager configManager;

	@Inject
	private Notifier notifier;

	private final Map<Target, TileObject> objects = new EnumMap<>(Target.class);

	@Getter
	private final PointTracker pointTracker = new PointTracker();

	@Getter
	private final LapStats stats = new LapStats();

	/** Null when there is nothing to show. */
	@Getter
	private Step step;

	@Getter
	private Step following;

	@Getter
	private Phase phase = Phase.OUTSIDE;

	/** Ticks until the rock is back, or -1 when that is not known. */
	@Getter
	private int rockTicks = -1;

	@Getter
	private int ticksLeft;

	@Getter
	private Route route = Route.NONE;

	/** The trip after the boulder breaks, shown shortly before it does. */
	@Getter
	private Route nextRoute = Route.NONE;

	private final BoulderStops boulderStops = new BoulderStops();
	private final Channel channel = new Channel();
	private final SupplyUse supplyUse = new SupplyUse();
	private final SupplyTrips supplyTrips = new SupplyTrips();
	/** What was carried last tick outside, or -1. */
	private int stock = -1;
	/** Ticks since the entrance was last in sight. */
	private int ticksAway;

	private final HardLava hardLava = new HardLava();
	private final LavaDimmer lavaDimmer = new LavaDimmer();
	/** Ticks until the lava gets the colour chosen in the settings, or 0. */
	private int recolorIn;

	private static final Target[] MINEABLE = {Target.BOULDER, Target.ROCK, Target.ROCK_A, Target.ROCK_C};
	/** Ticks before the tile underfoot melts when carrying on is wrong. */
	private static final int MOVE_NOW_TICKS = 8;
	private final WorkTracker work = new WorkTracker();

	/** The rock you are at and busy with, or NONE. */
	@Getter
	private Target workingOn = Target.NONE;

	/** You are mining it, and should be doing something else. */
	@Getter
	private boolean workWrong;

	/** Tiles of lava hardened this game. */
	@Getter
	private int waterUsed;

	/** Ticks since the game started, or 0 when we did not see it start. */
	@Getter
	private int lapTicks;

	private final AccessTracker accessTracker = new AccessTracker();
	private boolean permanentAccess;

	private final VentTracker ventTracker = new VentTracker();

	@Getter
	private final BoulderTracker boulder = new BoulderTracker();

	/** How long there is left to mine the boulder before going somewhere else, or -1 when not mining it. */
	@Getter
	private int ticksToMove = -1;
	private boolean boulderPromised;
	@Getter
	private final Countdown countdown = new Countdown();

	/** What the full game planner decided last. */
	@Getter
	private Plan plan = Plan.START;

	/** Chance of an early eruption if nothing is changed, from 0 to 1. */
	@Getter
	private double risk;

	/** The tile underfoot is about to turn back into lava. */
	@Getter
	private boolean melting;

	/** Ticks until the tile underfoot melts when it is time to move, or -1. */
	@Getter
	private int meltsIn = -1;
	private String routeLogged = "";

	/** Empty when it should not be shown. */
	@Getter
	private List<SupplyCheck.Line> supplies = Collections.emptyList();

	/** Mining the boulder with a full inventory. */
	@Getter
	private boolean oreLost;

	@Getter
	private boolean onLowerFloor;

	private int lapStartTick = -1;
	private int serverTicksLeft;
	private boolean nearExit;
	private boolean mustLeave;
	private WorldPoint arrow;

	@Provides
	BrainOffVmConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(BrainOffVmConfig.class);
	}

	@Override
	protected void startUp()
	{
		boulderStops.load(configManager.getConfiguration(BrainOffVmConfig.GROUP, STOPS_KEY));
		channel.load(configManager.getConfiguration(BrainOffVmConfig.GROUP, CHANNEL_KEY));
		routeFinder.setRefused(channel.getTiles());
		overlayManager.add(targetOverlay);
		overlayManager.add(statusOverlay);
		overlayManager.add(vesselOverlay);
		overlayManager.add(rangeOverlay);
		overlayManager.add(routeOverlay);
		overlayManager.add(routeMinimapOverlay);
		clientThread.invokeLater(() ->
		{
			if (client.getGameState() == GameState.LOGGED_IN)
			{
				loadProfile();
				scanScene();
			}
		});
	}

	@Override
	protected void shutDown()
	{
		overlayManager.remove(targetOverlay);
		overlayManager.remove(statusOverlay);
		overlayManager.remove(vesselOverlay);
		overlayManager.remove(rangeOverlay);
		overlayManager.remove(routeOverlay);
		overlayManager.remove(routeMinimapOverlay);
		clientThread.invokeLater(() ->
		{
			clearArrow();
			objects.clear();
			resetLap();
			accessTracker.reset();
			stats.reset();
			phase = Phase.OUTSIDE;
			step = null;
			ticksToMove = -1;
			countdown.guess(-1, 0);
			boulderPromised = false;
			following = null;
			route = Route.NONE;
			nextRoute = Route.NONE;
			supplies = Collections.emptyList();
		});
	}

	/** Throws the vessel holds. It comes full with every game, and holds twice as much once upgraded. */
	int getWaterCapacity()
	{
		return client.getVarbitValue(VarbitID.FOSSIL_MINE_UNLOCKED_MOREWATER) > 0 ? LARGE_VESSEL : SMALL_VESSEL;
	}

	/** False when we joined part way and did not see what was thrown before. */
	boolean isWaterKnown()
	{
		return phase != Phase.GAME || lapStartTick >= 0;
	}

	int getWaterLeft()
	{
		return Math.max(0, getWaterCapacity() - waterUsed);
	}

	/**
	 * Any prayer left on after the lap. Only for the upper floor and outside, where nothing attacks: Jagex does not
	 * allow prayer hints in combat, so this must never look at the lava beasts or show on the lower floor.
	 */
	boolean isPrayerLeftOn()
	{
		return step != null && isSafeStep(step) && client.getVarbitValue(VarbitID.PRAYER_ALLACTIVE) != 0;
	}

	static boolean isSafeStep(Step step)
	{
		return step == Step.EXIT || step == Step.ENTER;
	}

	/** During a full game, when it is worked out which chambers to change. */
	boolean isPlanningFullGame()
	{
		return isFullGame() && phase == Phase.GAME;
	}

	boolean isFullGame()
	{
		return config.mode().isFull();
	}

	/** In the quick lap, whose crossings are marked in advance. */
	boolean isHeadingToVents()
	{
		return step == Step.CHECK_VENT_B || step == Step.CHECK_VENT_C;
	}

	TileObject getObject(Target target)
	{
		return objects.get(target);
	}

	@Subscribe
	public void onPreMapLoad(PreMapLoad event)
	{
		Scene scene = event.getScene();
		if (scene.isInstance()
			&& LavaDimmer.isFrom(scene.getInstanceTemplateChunks(), REGION_NORTH, REGION_SOUTH))
		{
			lavaDimmer.dim(scene, client.getTextureProvider(), config.dimLava(), config.lavaColor());
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (BrainOffVmConfig.GROUP.equals(event.getGroup()) && ("dimLava".equals(event.getKey())
			|| "lavaColor".equals(event.getKey())))
		{
			// Loading the mine again takes a moment, so wait until you have settled on something.
			clientThread.invoke(() -> recolorIn = SETTLE_TICKS);
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOADING)
		{
			objects.clear();
			routeFinder.sceneChanged();
			route = Route.NONE;
			nextRoute = Route.NONE;
		}
		else if (event.getGameState() == GameState.LOGIN_SCREEN || event.getGameState() == GameState.HOPPING)
		{
			objects.clear();
			resetLap();
			accessTracker.reset();
			phase = Phase.OUTSIDE;
			step = null;
			ticksToMove = -1;
			countdown.guess(-1, 0);
			boulderPromised = false;
			following = null;
			route = Route.NONE;
			nextRoute = Route.NONE;
			arrow = null;
			supplies = Collections.emptyList();
		}
	}

	@Subscribe
	public void onRuneScapeProfileChanged(RuneScapeProfileChanged event)
	{
		accessTracker.reset();
		loadProfile();
	}

	private void loadProfile()
	{
		Integer best = configManager.getRSProfileConfiguration(BrainOffVmConfig.GROUP, BEST_KEY, Integer.class);
		stats.setBestTicks(best == null ? 0 : best);
		supplyUse.load(configManager.getRSProfileConfiguration(BrainOffVmConfig.GROUP, USE_KEY));
		supplyTrips.load(configManager.getRSProfileConfiguration(BrainOffVmConfig.GROUP, TRIPS_KEY));
		permanentAccess = Boolean.TRUE.equals(
			configManager.getRSProfileConfiguration(BrainOffVmConfig.GROUP, ACCESS_KEY, Boolean.class));
	}

	private void setPermanentAccess(boolean permanent)
	{
		if (permanent != permanentAccess)
		{
			permanentAccess = permanent;
			configManager.setRSProfileConfiguration(BrainOffVmConfig.GROUP, ACCESS_KEY, permanent);
		}
	}

	@Subscribe
	public void onGameObjectSpawned(GameObjectSpawned event)
	{
		// Spawns during a scene load are tiles that were already there.
		if (event.getGameObject().getId() == ObjectID.FOSSIL_VOLCANO_STEPPING && phase == Phase.GAME
			&& client.getGameState() == GameState.LOGGED_IN
			&& event.getGameObject().getWorldLocation()
			.distanceTo2D(client.getLocalPlayer().getWorldLocation()) <= THROW_RANGE)
		{
			WorldPoint tile = event.getGameObject().getWorldLocation();
			if (hardLava.harden(tile, client.getTickCount()))
			{
				waterUsed++;
			}
		}
		routeFinder.mineChanged();
		track(event.getGameObject());
	}

	@Subscribe
	public void onGameObjectDespawned(GameObjectDespawned event)
	{
		routeFinder.mineChanged();
		untrack(event.getGameObject());
	}

	@Subscribe
	public void onGroundObjectSpawned(GroundObjectSpawned event)
	{
		routeFinder.mineChanged();
		track(event.getGroundObject());
	}

	@Subscribe
	public void onGroundObjectDespawned(GroundObjectDespawned event)
	{
		routeFinder.mineChanged();
		untrack(event.getGroundObject());
	}

	private void track(TileObject object)
	{
		int id = object.getId();
		// Objects spawn by the thousand on a scene load, so turn away the rest before any coordinate work.
		if (id < ObjectID.FOSSIL_VOLCANO_STAIRCASE_TOP || id > ObjectID.FOSSIL_MINE_JUMP_RIGHT_TO_CENTRE
			|| !object.getWorldView().isTopLevel())
		{
			return;
		}
		Target target = Target.of(id, templateLocation(object));
		if (target == null)
		{
			return;
		}
		TileObject previous = objects.put(target, object);
		if (target == Target.BOULDER)
		{
			boulder.objectSeen(id);
			learnStop((GameObject) object);
		}
		if (target == Target.ROCK)
		{
			if (id == ObjectID.FOSSIL_VOLCANO_LARGE_ROCK)
			{
				rockTicks = 0;
			}
			else if (previous != null || rockTicks == 0)
			{
				rockTicks = ROCK_RESPAWN_TICKS;
			}
		}
	}

	private void learnStop(GameObject object)
	{
		Point min = object.getSceneMinLocation();
		Point max = object.getSceneMaxLocation();
		WorldPoint corner = WorldPoint.fromLocalInstance(client,
			LocalPoint.fromScene(min.getX(), min.getY(), object.getWorldView()), object.getPlane());
		if (boulderStops.learn(boulder.getStage(), corner.getX(), corner.getY(), max.getX() - min.getX() + 1,
			max.getY() - min.getY() + 1))
		{
			configManager.setConfiguration(BrainOffVmConfig.GROUP, STOPS_KEY, boulderStops.save());
		}
	}

	private void untrack(TileObject object)
	{
		if (objects.values().removeIf(o -> o == object) && BoulderTracker.isBoulder(object.getId()))
		{
			boulder.objectGone(object.getId());
		}
	}

	private void scanScene()
	{
		for (Tile[][] plane : client.getTopLevelWorldView().getScene().getTiles())
		{
			for (Tile[] column : plane)
			{
				for (Tile tile : column)
				{
					if (tile == null)
					{
						continue;
					}
					for (GameObject object : tile.getGameObjects())
					{
						if (object != null)
						{
							track(object);
						}
					}
					if (tile.getGroundObject() != null)
					{
						track(tile.getGroundObject());
					}
				}
			}
		}
	}

	@Subscribe
	public void onNpcSpawned(NpcSpawned event)
	{
		if (phase == Phase.GAME)
		{
			boulder.npcSeen(event.getNpc().getId());
		}
	}

	@Subscribe
	public void onNpcChanged(NpcChanged event)
	{
		if (phase == Phase.GAME)
		{
			boulder.npcSeen(event.getNpc().getId());
		}
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		if (event.getType() != ChatMessageType.SPAM && event.getType() != ChatMessageType.GAMEMESSAGE)
		{
			return;
		}
		if (phase == Phase.GAME && BoulderTracker.isHitMessage(event.getMessage()))
		{
			boulder.hit(client.getTickCount());
		}
		if (phase == Phase.GAME && Channel.isRefusal(event.getMessage()))
		{
			WorldPoint tile = routeFinder.lavaAhead();
			if (tile != null && channel.learn(tile))
			{
				configManager.setConfiguration(BrainOffVmConfig.GROUP, CHANNEL_KEY, channel.save());
				routeFinder.setRefused(channel.getTiles());
			}
		}
		Boolean permanent = accessTracker.message(event.getMessage());
		if (permanent != null)
		{
			setPermanentAccess(permanent);
		}
	}

	/** Many times a second, for the countdown to be even. */
	@Subscribe
	public void onClientTick(ClientTick tick)
	{
		if (countdown.advance(System.currentTimeMillis()) && config.countdownVolume() > 0 && isPlanningFullGame())
		{
			client.playSoundEffect(SoundEffectID.GE_INCREMENT_PLOP, config.countdownVolume() * SoundEffectVolume.HIGH / 100);
		}
	}

	@Subscribe
	public void onGameTick(GameTick tick)
	{
		Player player = client.getLocalPlayer();
		if (player == null)
		{
			return;
		}
		WorldPoint location = WorldPoint.fromLocalInstance(client, player.getLocalLocation());
		boolean inMine = location != null
			&& (location.getRegionID() == REGION_NORTH || location.getRegionID() == REGION_SOUTH);

		if (rockTicks > 0)
		{
			rockTicks--;
		}
		if (recolorIn > 0 && --recolorIn == 0 && inMine)
		{
			// The scenery is only coloured while it loads.
			client.setGameState(GameState.LOADING);
		}
		if (!inMine)
		{
			tickOutside(player);
		}
		else
		{
			tickInside(location);
		}
		ItemContainer inventory = client.getItemContainer(InventoryID.INV);
		if (phase != Phase.GAME && inventory != null)
		{
			accessTracker.carrying(inventory.count(ItemID.FOSSIL_NUMULITE));
		}
		supplies = checkSupplies();
		if (inMine && phase == Phase.GAME && isFullGame())
		{
			SupplyCheck carried = readSupplies();
			supplyUse.tick(client.getBoostedSkillLevel(Skill.HITPOINTS), client.getBoostedSkillLevel(Skill.PRAYER), carried.getStaminaMinutes());
		}
		oreLost = config.inventoryCheck() && step == Step.MINE_BOULDER && countItems()[1] >= INVENTORY_SIZE;
		route = findRoute();
		logRoute();
		nextRoute = findNextRoute();
		work.tick(player.getWorldLocation(), player.getAnimation() != -1);
		workingOn = inMine && work.isBusy() ? rockBeside() : Target.NONE;
		boolean moveNow = melting || meltsIn >= 0 && meltsIn <= MOVE_NOW_TICKS;
		workWrong = work.isSettled() && workingOn != Target.NONE && step != null
			&& (moveNow || !step.getTargets().contains(workingOn));
		updateArrow();
	}

	/** The suggested setup next to what is carried, while near the entrance and until the game starts. */
	private List<SupplyCheck.Line> checkSupplies()
	{
		if (!config.inventoryCheck() || phase == Phase.GAME
			|| phase == Phase.OUTSIDE && objects.get(Target.ENTRANCE) == null)
		{
			return Collections.emptyList();
		}
		return readSupplies().list(config.mode(), INVENTORY_SIZE - countItems()[1], phase == Phase.LOBBY, supplyUse,
			supplyTrips.getGamesToGo());
	}

	private SupplyCheck readSupplies()
	{
		SupplyCheck check = new SupplyCheck();
		check.setPermanentAccess(permanentAccess);
		check.setMaxHealth(client.getRealSkillLevel(Skill.HITPOINTS));
		check.setHealthNow(client.getBoostedSkillLevel(Skill.HITPOINTS));
		check.setPrayerLevel(client.getRealSkillLevel(Skill.PRAYER));
		check.setPrayerPoints(client.getBoostedSkillLevel(Skill.PRAYER));
		for (int id : new int[]{InventoryID.INV, InventoryID.WORN})
		{
			ItemContainer container = client.getItemContainer(id);
			if (container == null)
			{
				continue;
			}
			for (Item item : container.getItems())
			{
				if (item.getId() <= 0)
				{
					continue;
				}
				ItemComposition composition = client.getItemDefinition(item.getId());
				check.item(composition.getName(), id == InventoryID.INV ? composition.getInventoryActions() : null);
				if (item.getId() == ItemID.FOSSIL_MINE_WATER_CONTAINER)
				{
					check.setVessel(true);
				}
				if (item.getId() == ItemID.FOSSIL_NUMULITE)
				{
					check.setNumulite(item.getQuantity());
				}
			}
		}
		return check;
	}

	private Target rockBeside()
	{
		for (Target target : MINEABLE)
		{
			if (routeFinder.isBeside(objects.get(target)))
			{
				return target;
			}
		}
		return Target.NONE;
	}

	/** What the player is told about the next throw, to compare with what they did. */
	private void logRoute()
	{
		if (!log.isDebugEnabled() || phase != Phase.GAME || !isFullGame())
		{
			return;
		}
		String shown = route.getStand() == null ? "nothing to harden"
			: (route.getTurn() == null ? "" : "turn at " + tile(route.getTurn()) + ", ")
			+ (route.isAtLava() ? "vessel" : "stand") + " at " + tile(route.getStand()) + " facing " + route.getFacing();
		if (!shown.equals(routeLogged))
		{
			routeLogged = shown;
			log.debug("Shown on {}: {}. Tile melts in {}", tile(client.getLocalPlayer().getLocalLocation()), shown, meltsIn);
		}
	}

	private String tile(LocalPoint point)
	{
		WorldPoint tile = WorldPoint.fromLocalInstance(client, point);
		return tile == null ? "?" : tile.getX() + "," + tile.getY();
	}

	private Route findRoute()
	{
		if (step == null)
		{
			return Route.NONE;
		}
		if (phase == Phase.GAME && config.mode().isFull())
		{
			int now = client.getTickCount();
			WorldPoint here = client.getLocalPlayer().getWorldLocation();
			return routeFinder.findAnywhere(step.getTargets(), objects,
				step == Step.WAIT_BOULDER ? boulderStops.get(boulder.getStage()) : null, throwCost(),
				tripName(step, boulder.getStage()), hardLava.onArrival(false, now, 0, here), hardLava.onArrival(true, now, 0, here));
		}
		Target target = step.getTargets().isEmpty() ? Target.NONE : step.getTargets().get(0);
		return routeFinder.find(target, objects.get(target));
	}

	/** Whether there is water to go and do this and still get out. */
	private boolean isAffordable(Step candidate, int stage)
	{
		int water = getWaterLeft();
		boolean boulderTrip = candidate == Step.WAIT_BOULDER || candidate == Step.MINE_BOULDER && stage != boulder.getStage();
		return water > AMPLE_WATER || candidate.getTargets().isEmpty() && !boulderTrip
			|| water >= SPARE_WATER + routeFinder.waterNeeded(boulderTrip ? Collections.emptyList() : candidate.getTargets(),
			objects, boulderTrip ? boulderStops.get(stage) : null, throwCost(), tripName(candidate, stage));
	}

	/** Quick while the water will last until it is time to leave, and careful with it otherwise. */
	private int throwCost()
	{
		return RouteFinder.throwCost(getWaterLeft(), getTicksLeft());
	}

	/** Where to get ready to go while the boulder is about to break. */
	private Route findNextRoute()
	{
		if (phase != Phase.GAME || !isFullGame() || step != Step.MINE_BOULDER || following == null)
		{
			return Route.NONE;
		}
		int stage = boulder.getStage() + 1;
		int now = client.getTickCount();
		int wait = ticksToMove;
		WorldPoint here = client.getLocalPlayer().getWorldLocation();
		return routeFinder.preview(following.getTargets(), objects,
			following == Step.WAIT_BOULDER ? boulderStops.get(stage) : null, throwCost(), tripName(following, stage),
			hardLava.onArrival(false, now, wait, here), hardLava.onArrival(true, now, wait, here));
	}

	/** The next stop of the boulder and the boulder once it is there are the same trip. */
	private static String tripName(Step step, int stage)
	{
		return step == Step.WAIT_BOULDER || step == Step.MINE_BOULDER ? "BOULDER " + stage : step.getTargets().toString();
	}

	/** Leaving, but without the water to reach the stairs. */
	boolean isStranded()
	{
		return isFullGame() && phase == Phase.GAME && step == Step.LEAVE && route.getThrowsTotal() > getWaterLeft();
	}

	/** The object to click now: the target, or a gas hole on the way to it. */
	Target getClickTarget()
	{
		return targetOf(step, route.getClick());
	}

	/** The object to click after that, or a gas hole on the way to it. */
	Target getNextClickTarget()
	{
		return targetOf(following, nextRoute.getClick());
	}

	/** Where the boulder will come to rest when going there is what comes next, or null. */
	WorldArea getNextBoulderStop()
	{
		return !isFullGame() || following != Step.WAIT_BOULDER ? null
			: boulderStops.get(boulder.getStage() + (step == Step.MINE_BOULDER ? 1 : 0));
	}

	private static Target targetOf(Step step, Target onRoute)
	{
		if (onRoute != null)
		{
			return onRoute;
		}
		return step == null || step.getTargets().isEmpty() ? Target.NONE : step.getTargets().get(0);
	}

	private void tickOutside(Player player)
	{
		if (phase == Phase.GAME && nearExit && pointTracker.getPoints() > 0)
		{
			boolean complete = pointTracker.isVentBChecked() && pointTracker.isVentCChecked()
				&& pointTracker.getCaps() >= LapPlanner.MAX_CAPS;
			if (stats.lapFinished(pointTracker.getPoints(), lapTicks, complete, System.currentTimeMillis()))
			{
				configManager.setRSProfileConfiguration(BrainOffVmConfig.GROUP, BEST_KEY, lapTicks);
			}
		}
		onLowerFloor = false;
		if (phase != Phase.OUTSIDE)
		{
			accessTracker.leftMine();
			if (phase == Phase.GAME && isFullGame() && supplyUse.finish(lapTicks))
			{
				configManager.setRSProfileConfiguration(BrainOffVmConfig.GROUP, USE_KEY, supplyUse.save());
				supplyTrips.gamePlayed();
				saveTrips();
			}
			resetLap();
			phase = Phase.OUTSIDE;
		}
		TileObject entrance = objects.get(Target.ENTRANCE);
		ticksAway = entrance == null ? ticksAway + 1 : 0;
		// Unknown for a moment after logging in.
		int carried = client.getItemContainer(InventoryID.INV) == null ? -1 : readSupplies().getStock();
		// Off to a bank or an altar, or topped up at the bank next to the entrance.
		if ((ticksAway > AWAY_TICKS || stock >= 0 && carried > stock) && supplyTrips.restocked())
		{
			saveTrips();
		}
		stock = carried;
		boolean close = entrance != null
			&& entrance.getWorldLocation().distanceTo(player.getWorldLocation()) <= ENTRANCE_RANGE;
		step = close ? Step.ENTER : null;
		following = null;
	}

	private void tickInside(WorldPoint location)
	{
		stock = -1;
		updateClock();
		int gameState = client.getVarbitValue(VarbitID.FOSSIL_MINE_PROGRESS_STATUS);
		Phase previous = phase;
		phase = gameState >= STATE_GAME ? Phase.GAME : Phase.LOBBY;
		if (phase == Phase.LOBBY && previous != Phase.LOBBY)
		{
			resetLap();
			stats.lapStarted(System.currentTimeMillis());
		}

		if (phase == Phase.GAME)
		{
			if (previous == Phase.LOBBY)
			{
				lapStartTick = client.getTickCount();
				if (accessTracker.gameStarted())
				{
					setPermanentAccess(true);
				}
			}
			lapTicks = lapStartTick < 0 ? 0 : client.getTickCount() - lapStartTick;
		}

		boolean upper = location.getPlane() == UPPER_PLANE;
		if (phase == Phase.GAME)
		{
			pointTracker.update(
				client.getVarbitValue(VarbitID.FOSSIL_MINE_TEMP_PTS),
				client.getVarbitValue(VarbitID.FOSSIL_MINE_VENTB_STATUS),
				client.getVarbitValue(VarbitID.FOSSIL_MINE_VENTC_STATUS),
				!upper && isNearChamber(location));
			stats.lapStarted(System.currentTimeMillis());
		}
		nearExit = upper && location.distanceTo2D(Target.EXIT.getLocation()) <= EXIT_RANGE;

		onLowerFloor = !upper;

		if (config.mode().isFull())
		{
			tickFullGame(upper);
		}
		else
		{
			tickQuickLap(location, upper);
		}
	}

	private void tickQuickLap(WorldPoint location, boolean upper)
	{
		LapState state = readState(location, upper);
		if (state.isMustLeave() && !mustLeave)
		{
			notifier.notify(config.notifyLeave(), "Volcanic Mine: time to leave!");
		}
		mustLeave = state.isMustLeave();

		Step before = step;
		step = LapPlanner.next(state);
		following = LapPlanner.afterNext(state);
		notifyRock(before);
		if (step == Step.CLIMB_UP && before != Step.CLIMB_UP && before != null && !mustLeave)
		{
			notifier.notify(config.notifyDone(), "Volcanic Mine: all points collected, head out.");
		}
	}

	private void notifyRock(Step before)
	{
		if (before == Step.WAIT_ROCK && step == Step.TAKE_ROCK || before == Step.WAIT_ROCK_A && step == Step.TAKE_ROCK_A
			|| before == Step.WAIT_ROCK_C && step == Step.TAKE_ROCK_C)
		{
			notifier.notify(config.notifyRock(), "Volcanic Mine: the rock is back.");
		}
	}

	private void tickFullGame(boolean upper)
	{
		int[] vents = {
			client.getVarbitValue(VarbitID.FOSSIL_MINE_VENTA_STATUS),
			client.getVarbitValue(VarbitID.FOSSIL_MINE_VENTB_STATUS),
			client.getVarbitValue(VarbitID.FOSSIL_MINE_VENTC_STATUS)};
		int chambers = client.getVarbitValue(VarbitID.FOSSIL_MINE_CHAMBER_STATUS);
		int stability = client.getVarbitValue(VarbitID.FOSSIL_MINE_CURRENT_STABILITY);
		if (phase == Phase.GAME && ticksLeft > 0)
		{
			ventTracker.tick(ticksLeft, stability, chambers, vents[0], vents[1], vents[2]);
		}
		Outlook outlook = new Forecast(ventTracker.getModel(), chambers, stability, ticksLeft);
		// The panel shows this every frame, so work it out once.
		risk = phase == Phase.GAME && ticksLeft > 0 ? outlook.risk() : 0;

		int[] items = countItems();
		FullState state = FullState.builder()
			.phase(ticksLeft > 0 || phase != Phase.GAME ? phase : Phase.LOBBY)
			.upperFloor(upper)
			.ticksLeft(ticksLeft)
			.leaveTicks((int) Math.round(config.fullLeaveSeconds() / TICK_SECONDS))
			.riskLimit(config.riskLimit() / 100.0)
			.stage(boulder.getStage())
			.boulderReady(boulder.isReady())
			.hits(boulder.getHits())
			.ticksToBreak(boulder.getTicksToBreak())
			.vents(vents)
			.chambers(chambers)
			.flips(ventTracker.getFlips())
			.caps(pointTracker.getCaps())
			.rockAvailable(new boolean[]{isRockAvailable(Vent.A), isRockAvailable(Vent.B), isRockAvailable(Vent.C)})
			.rocks(items[0])
			.freeSlots(INVENTORY_SIZE - items[1])
			.smallVessel(getWaterCapacity() == SMALL_VESSEL)
			.affordable(candidate -> isAffordable(candidate, boulder.getStage()))
			.boulderPromised(boulderPromised)
			.strategy(config.mode().getStrategy())
			.build();

		Plan before = plan;
		Step beforeStep = step;
		plan = FullPlanner.next(state, outlook, plan);
		step = plan.getStep();
		if (step != beforeStep)
		{
			log.debug("{} instead of {}: {}. {} ticks left, stability {}, risk {}, water {}, boulder {} hit {}", step, beforeStep,
				plan.getReason(), ticksLeft, stability, outlook.risk(), getWaterLeft(), boulder.getStage(), boulder.getHits());
		}
		ticksToMove = step != Step.MINE_BOULDER ? -1
			: FullPlanner.ticksToMove(state.toBuilder().ticksToBreak(boulder.getTicksToBreak(client.getTickCount())).build());
		countdown.guess(ticksToMove, System.currentTimeMillis());
		following = null;
		boolean movesFirst = FullPlanner.ticksToMove(state) < state.getTicksToBreak();
		if (step == Step.MINE_BOULDER && movesFirst && ticksToMove <= GET_READY_TICKS)
		{
			following = FullPlanner.afterMining(state, outlook, plan, ticksToMove).getStep();
			if (following == Step.MINE_BOULDER)
			{
				following = null;
			}
		}
		else if (step == Step.MINE_BOULDER && !movesFirst && boulder.getTicksToBreak() <= GET_READY_TICKS)
		{
			int next = boulder.getStage() + 1;
			following = FullPlanner.afterBreak(state, outlook, plan, boulder.getTicksForNext(),
				candidate -> isAffordable(candidate, next)).getStep();
		}
		else if (step != Step.MINE_BOULDER && phase == Phase.GAME && plan.getFixing() != null)
		{
			following = FullPlanner.afterTrip(state, new Forecast(ventTracker.getModel(),
				chambers ^ plan.getFixing().getBit(), stability, ticksLeft), plan);
		}
		boulderPromised = FullPlanner.promise(state, step, following);
		notifyRock(beforeStep);
		if (plan.isLeaving() && !before.isLeaving())
		{
			notifier.notify(config.notifyLeave(), "Volcanic Mine: get out! " + plan.getReason() + ".");
		}
		else if (step != beforeStep && beforeStep == Step.MINE_BOULDER)
		{
			notifier.notify(config.notifyMove(), "Volcanic Mine: " + step.getText() + ".");
		}
		boolean toldToMove = melting || meltsIn >= 0;
		melting = !upper && routeFinder.isOnMeltingTile();
		int stay = plan.isLeaving() ? 0 : HardLava.stay(step == Step.MINE_BOULDER ? boulder.getTicksToBreak() : Integer.MAX_VALUE,
			state.getTicksLeft() - state.getLeaveTicks());
		int now = client.getTickCount();
		routeFinder.setUnsafe(upper ? Collections.emptySet() : hardLava.unsafe(now, stay));
		meltsIn = upper ? -1 : hardLava.getTicksToMove(client.getLocalPlayer().getWorldLocation(), now);
		if ((melting || meltsIn >= 0) && !toldToMove)
		{
			notifier.notify(config.notifyMelting(), "Volcanic Mine: the tile under you is about to melt!");
		}
	}

	private LapState readState(WorldPoint location, boolean upper)
	{
		TileObject chamber = objects.get(Target.CHAMBER);
		int[] items = countItems();
		int rocks = items[0];
		int used = items[1];
		int stability = client.getVarbitValue(VarbitID.FOSSIL_MINE_CURRENT_STABILITY);
		boolean leave = phase == Phase.GAME
			&& (mustLeave
			|| (ticksLeft > 0 && ticksLeft * TICK_SECONDS <= config.leaveSeconds())
			|| (stability > 0 && stability <= config.leaveStability()));

		return LapState.builder()
			.phase(phase)
			.upperFloor(upper)
			.onStartPlatform(!upper && isStartPlatform(location))
			.ventBChecked(pointTracker.isVentBChecked())
			.ventCChecked(pointTracker.isVentCChecked())
			.caps(pointTracker.getCaps())
			.chamberBlocked(chamber != null && chamber.getId() == ObjectID.FOSSIL_VOLCANO_CHAMBER_BLOCKED)
			.rocks(rocks)
			.rockAvailable(isRockAvailable())
			.freeSlots(INVENTORY_SIZE - used)
			.mustLeave(leave)
			.build();
	}

	/** Rocks carried, then inventory slots used. */
	private void saveTrips()
	{
		configManager.setRSProfileConfiguration(BrainOffVmConfig.GROUP, TRIPS_KEY, supplyTrips.save());
	}

	private int[] countItems()
	{
		int rocks = 0;
		int used = 0;
		ItemContainer inventory = client.getItemContainer(InventoryID.INV);
		if (inventory != null)
		{
			for (Item item : inventory.getItems())
			{
				if (item.getId() <= 0)
				{
					continue;
				}
				used++;
				if (item.getId() == ItemID.FOSSIL_MINE_LARGE_ROCK)
				{
					rocks += item.getQuantity();
				}
			}
		}
		return new int[]{rocks, used};
	}

	private boolean isRockAvailable()
	{
		return isRockAvailable(Vent.B);
	}

	private boolean isRockAvailable(Vent vent)
	{
		TileObject rock = objects.get(vent.getRock());
		return rock != null && rock.getId() == ObjectID.FOSSIL_VOLCANO_LARGE_ROCK;
	}

	/** The server only sends the clock now and then, so count down in between. */
	private void updateClock()
	{
		int fromServer = client.getVarbitValue(VarbitID.FOSSIL_MINE_TIME_REMAINING);
		if (fromServer != serverTicksLeft)
		{
			serverTicksLeft = fromServer;
			ticksLeft = fromServer;
		}
		else if (ticksLeft > 0)
		{
			ticksLeft--;
		}
	}

	private void resetLap()
	{
		pointTracker.reset();
		// The scene loads before the lobby is noticed, so a rock already in place will not spawn again.
		rockTicks = isRockAvailable() ? 0 : -1;
		ticksLeft = 0;
		serverTicksLeft = 0;
		nearExit = false;
		waterUsed = 0;
		hardLava.reset();
		supplyUse.start();
		lapTicks = 0;
		lapStartTick = -1;
		mustLeave = false;
		plan = Plan.START;
		risk = 0;
		melting = false;
		meltsIn = -1;
		ventTracker.reset();
		boulder.reset();
		TileObject inScene = objects.get(Target.BOULDER);
		if (inScene != null)
		{
			boulder.objectSeen(inScene.getId());
		}
	}

	private static boolean isNearChamber(WorldPoint location)
	{
		for (Vent vent : Vent.values())
		{
			if (location.distanceTo2D(vent.getChamber().getLocation()) <= CHAMBER_RANGE)
			{
				return true;
			}
		}
		return false;
	}

	/** Points at the tile to throw water from if there is one, otherwise at the object. */
	private void updateArrow()
	{
		TileObject object = step == null ? null : objects.get(getClickTarget());
		if (!config.arrow() || object == null || object.getPlane() != client.getTopLevelWorldView().getPlane())
		{
			clearArrow();
			return;
		}
		LocalPoint tile = route.getTurn() != null ? route.getTurn() : route.isAtLava() ? null : route.getStand();
		WorldPoint point = tile != null ? WorldPoint.fromLocal(client, tile) : object.getWorldLocation();
		if (!point.equals(arrow) || !client.hasHintArrow())
		{
			client.setHintArrow(point);
			arrow = point;
		}
	}

	/** Only removes our own arrow, never one the game or another plugin has set since. */
	private void clearArrow()
	{
		if (arrow != null && client.hasHintArrow() && arrow.equals(client.getHintArrowPoint()))
		{
			client.clearHintArrow();
		}
		arrow = null;
	}

	private WorldPoint templateLocation(TileObject object)
	{
		return WorldPoint.fromLocalInstance(client, object.getLocalLocation(), object.getPlane());
	}

	static boolean isStartPlatform(WorldPoint p)
	{
		return p.getX() >= 3809 && p.getX() <= 3821 && p.getY() >= 10153 && p.getY() <= 10180;
	}
}
