# Brain Off Volcanic Mine

Highlights the next thing to click in solo Volcanic Mine. Pick a mode in the settings: a quick lap for about 406 points,
a full ten minute game with all five boulders, or that game with less running.
It never clicks, changes menus or sends anything to the game.

## Quick lap

1. Enter and walk to the **east staircase** while the 30 second countdown runs. Climb down when it ends.
2. Take the large rock.
3. Cross the lava north with your heat-proof vessel and inspect **vent B** (+50).
4. Go back over the middle platform, cross east and inspect **vent C** (+50).
5. Return to the first platform and take the rock again.
6. Block the chamber, mine it, and repeat until you have done six (+300). The last rock takes 15 seconds to respawn.
7. Climb up and leave by the exit rope.

The route is from [SoundsRS's solo guide](https://www.youtube.com/watch?v=f_NNn7v484I).

## Full game

1. Take the **west staircase**, inspect **vent B** and mine boulders 1 to 3.
2. Keep mining until the vents reset at 5:00, then check vent A and change its chamber if it is moving away from 50%.
3. Change chamber B, mine boulder 4, then change B back.
4. Cap until you have six, check C and B if there is time, and mine boulder 5.
5. Leave with 40 seconds to go, or sooner if the mine is about to erupt.

**Full solo, less running** skips vent A and the extra caps. In simulated games it earns about as much with a quarter
fewer trips, because the time goes into the boulders. The idea is from
[CyanWarrior4's AFK guide](https://www.youtube.com/watch?v=AoniQ-gqLC0).

In between, it plays every vent combination that fits what you have seen forward to the next reset. If an early eruption
is likely or near, it sends you to the chamber that helps most, and otherwise lets you keep mining.
With the basic vessel it ignores small risks to save water, but does fix a chamber when stability would otherwise be low at the reset.

The strategy is based on [Byro009's solo guide](https://www.youtube.com/watch?v=nYhCgrUXl2c), and the vent rules were worked
out by CyanWarrior4 for the Ultimate Volcanic Mine plugin. Finishing boulder 5 takes high Mining and a good pickaxe. With the basic vessel the
plugin skips the reset trip and vent C to save water, and sends you out while there is still enough to reach the stairs.
The larger vessel lasts a whole game.

## Requirements

You need 50 Mining, a pickaxe, two free inventory slots, and 30 numulite per game (or the 3,000 numulite unlock).

## What it shows

- The object to click now, filled in and pulsing until you are on it, and the one after it, labelled "Next". When
  that is a boulder still on its way, the ground it will stop on is marked
- The rock you are mining, flashing red, when you should be doing something else
- A line to walk along, on the ground and on the minimap
- Numbered tiles that say where to stand to use the vessel
- Throws left, on the vessel itself and in the panel
- A reminder if a prayer is still on once you have climbed back up
- A panel with the current step, points, vents, chamber count and rock respawn time
- A lap timer, with your last and best times, and laps and points per hour
- Your heat-proof vessel, outlined when you are facing lava you need to cross
- In a full game: time left, boulder stage, and the chance of an early eruption
- A checklist near the entrance: what to bring for the chosen mode, next to what you have. After two full games it goes by the damage you took, the prayer and stamina you
  used, and how many games you play before restocking, with some to spare
- A dot on the tile to click before a throw. If running straight there would leave you facing the wrong way, it is on a
  tile to stop at first. Before the next throw the two clicks are numbered 1 and 2
- In a full game, above the boulder, about how many seconds are left before you go to do something else, with a tick
  for each of the last three
- In a full game, where to go next, shown in light blue for the last 15 seconds of each boulder
- A thin line around you at 10 tiles, about as far as a lava beast shoots. A shot already on its way can still land after you cross it
- Where to move when the hardened lava under you will melt before the boulder breaks, 15 seconds ahead
- Optional notifications, including one when time or stability runs low

The next step is worked out from the state of the game each tick, so it recovers if you do something out of order.

## Crossing tiles, lines and the Plugin Hub

RuneLite's old Volcanic Mine helper was
[removed at Jagex's request](https://github.com/runelite/runelite/wiki/Rejected-or-Rolled-Back-Features). It drew the
best tiles for crossing the lava and told you when to pray. The path lines and crossing tiles here come close to the
first of those. They can be switched off in the settings, and all their drawing is in `RouteOverlay` and
`RouteMinimapOverlay` so it can be taken out. Ask the RuneLite maintainers before submitting this with them in.

The lava in the mine is darkened a little, as it is very bright. "Darken lava" in the settings changes how much, and "Lava colour" gives it another tint.

It never gives prayer hints on the lower floor, where the lava beasts are, or warns where rocks will fall.

## Water

The vessel comes full with every game: about 35 throws, or 70 with the 10,000 point upgrade, which is detected. A lap
needs 6. The count in the panel is worked out from the lava hardened near you.

## Development

```
./gradlew test
./gradlew play
```
