# Walls, gates and the alarm bell

Since 2.0.0 your colony can build a wall around itself, with towers your Guards stand on and gates that shut at night. When danger
comes close, the alarm bell rings, Nerans go indoors and Guards take their places on the wall.

![A town with its wooden wall](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/walls/nerocolonies_walls_town_wood.png)

Nothing here attacks your colony. Walls and bells only defend it.

## Draw a wall

The owner and Chiefs draw walls with the **Colony Planner**. Sneak and use it on a block until it says
**Planner: draw a wall**. Then:

| Use it on | What happens |
| --- | --- |
| the Colony Beacon | Shows a wall all the way **around the colony** |
| the ground, twice | Shows a wall from the first place to the second |
| the end of a wall | Carries that wall on |
| a standing wall | Shows a **gate** there |

Lights show where the wall will go, and a message tells you how long it gets and how many blocks it takes. Use the same spot again to
build it. Or type `/nerocolonies walls around`.

![Builders at work on the wall](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/walls/nerocolonies_walls_building.png)

Builders lay the wall a block at a time, with blocks from the colony's storage. If no Builder gets to it, the colony lays some each
cycle by itself.

- A wall **follows the ground** up and down hills.
- It stays inside the [claim](Colony-Basics.md), and goes round buildings, planned buildings, fields, pens, quarries and the mine.
- It never touches what you built, a living tree, water, or anything another mod protects. There it leaves a **gap**. Wild trees and
  plants in the way are cleared, and the logs go to storage.
- A wall is 6 to 640 blocks long. A colony looks after up to 16 of them.
- A block that is broken is laid again.

To take a wall down, sneak-use the Planner until it says **Planner: take a wall down**, and use it twice on the wall. Everything goes back
to storage.

## Wood, stone and alloy

![A gate in a stone wall](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/walls/nerocolonies_walls_gate_stone.png)

![The corner tower of an alloy wall](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/walls/nerocolonies_walls_tower_alloy.png)

Every wall starts in wood. `/nerocolonies walls upgrade stone` and `/nerocolonies walls upgrade alloy` rebuild all of them in
place, block by block, and the old blocks go back to storage. Wood and stone follow your [colony style](Colony-Styles.md).

| Piece | Wood | Stone | Alloy |
| --- | --- | --- | --- |
| Wall | 1 log or 4 planks | 1 stone block | 1 **Alloy Wall** |
| Top, steps | 1 plank | 1 stone block | 1 of its own block, or 1 stone block |
| Floor and roof | 1 plank | 1 plank | 1 stone block |
| Ladder | 1 plank | 1 plank | 1 plank |
| Lantern | 1 lantern, or 1 iron ingot and 1 torch | the same | the same |
| Gate | 1 Colony Gate, or 2 planks and 1 iron ingot | the same | the same |

The very block a piece is made of always does, too. What is missing shows on the
[needs list](Construction.md#the-needs-list). **Alloy Walls** are made from stone bricks and a Nero Alloy Ingot, 8 at a time, by you or by your
colony's workshop.

## Towers and the wall walk

Towers stand at the corners and along a long wall. Steps inside the wall lead up to the walk, which runs behind the parapet from tower
to tower, and a ladder leads on to each tower's roof. You can use them too.

![Guards on the wall](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/walls/nerocolonies_walls_guards.png)

The middle of a tower's roof is free and flat, for whatever you like to put there. Turrets and cameras of
[NeroSecurity](https://www.curseforge.com/minecraft/mc-mods/nerosecurity) fit well. The colony leaves your blocks alone.

## Gates

A wall gets a gate wherever a street, a path or a tram line crosses it. If a wall would cut Nerans off from their work, their beds, a
store or the beacon, the colony adds a gate there by itself.

Gates stand open by day. At **night**, and while the **bell rings**, they are shut:

- They open by themselves for Nerans, members of the colony, trade carts, handcarts, the tram and ore carts, and shut behind them.
- Members can open any gate by using it.
- **Nobody is ever locked in.** A visitor can always open a gate from the inside.
- Hostile mobs cannot open them.

![A shut gate at night](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/walls/nerocolonies_walls_gate_night.png)

You can craft a **Colony Gate** yourself (6 planks and 3 iron ingots make 3). Used in a place of your own, it is a gate you open by hand.

## The alarm bell

![The Alarm Bell](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/walls/nerocolonies_walls_bell.png)

Craft an **Alarm Bell** from a bell, 5 iron ingots and a redstone lamp, and place it on the colony's land. Any member can use it to ring the
alarm, and use it again for the all clear.

It also rings by itself:

- when 3 or more hostile mobs are close to your buildings,
- when raiders or a titan of [NeroCreatures](https://www.curseforge.com/minecraft/mc-mods/nerocreatures) come near,
- when a player on the colony's [Enemy list](Roles-and-Defence.md) comes onto its land,
- when a [Watch Post](Building-Jobs.md) reports a raid of [NeroEvents](https://www.curseforge.com/minecraft/mc-mods/neroevents) on its way.

None of these mods is needed. While it rings:

- Nerans stop working and go **indoors**. The colony keeps producing in the meantime, as it does whenever nobody is at work.
- Guards go **up on the wall** at the side the danger comes from. Without a wall they stand near it.
- The gates shut.

![A Guard at the gate after driving off the mobs](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/walls/nerocolonies_walls_alarm.png)

When the danger has been gone for a little while, the bell gives the **all clear** and everybody goes back to work. An alarm lasts
5 minutes at most. Then the all clear comes anyway, and the bell waits a while before it rings by itself again.

Guards fight as they always did: hostile mobs and the colony's enemies, and nobody else. See [Roles and defence](Roles-and-Defence.md).

## Commands

| Command | What it does |
| --- | --- |
| `/nerocolonies walls` | How much wall the colony has, and what the next block needs |
| `/nerocolonies walls around` | A wall around the colony |
| `/nerocolonies walls draw <from> <to>` | A wall between two places |
| `/nerocolonies walls upgrade stone` or `alloy` | Rebuilds every wall in place |
| `/nerocolonies walls gate <place>` | Puts a gate into the wall there |
| `/nerocolonies walls remove <place>` or `all` | Takes one wall down, or all |
| `/nerocolonies bell` | Whether the bell rings, and why |
| `/nerocolonies bell ring` | Rings the alarm |
| `/nerocolonies bell clear` | Gives the all clear |

## Settings

| Key | Default | What it does |
| --- | --- | --- |
| `wallsEnabled` | `true` | Walls and the bell. `false` leaves standing walls alone and their gates open |
| `wallBlocksPerCycle` | `12` | Blocks the colony lays per cycle when no Builder did |
| `gatesClose` | `true` | Gates shut at night and during an alarm |
| `bellRingsByItself` | `true` | `false` leaves the bell to the members |
| `bellMobs` | `3` | How many hostile mobs make it ring |
| `bellLongestTicks` | `6000` | The longest alarm, in ticks (20 a second) |

## For mod and pack makers

- Entity type tag `nerocolonies:alarm`: one of these near the claim rings the bell. It holds Core's `neroland:raiders` and the titans.
- Block tag `nerocolonies:neran_doors` holds the Colony Gate, so Nerans plan their way through it.

What the colony stores about its walls is on the page [Data storage](Data-Storage.md#16-the-walls-nerocolonieswalls). It holds blocks of
the colony only, and nothing about who rang the bell or went through a gate.
