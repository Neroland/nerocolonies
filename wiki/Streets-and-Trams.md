# Streets and trams

Since 2.0.0 a colony turns its busy [paths](Paths.md) into proper streets. Nerans build bridges over water and steps up
hills, Porters push handcarts, and a big colony gets a tram that you can ride too.

![A town street with kerbs, lamps and signs](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/streets/nerocolonies_streets_street.png)

Everything is built by Nerans, a block at a time, with blocks from the colony's storage. If no Builder is near, the colony
lays some each cycle by itself.

## Busy paths become streets

The colony counts how many steps Nerans take on each part of a path. Where many walk, the path grows:

| What it becomes | When |
| --- | --- |
| **Wide path**, 3 blocks wide | From the Growing [stage](Progression.md), where 24 or more Nerans pass |
| **Street**, with kerbs, lamps and signs | From the Thriving stage, where three times as many pass |

The counts halve every day, so only a path that stays busy grows. What has become a street stays one.

- **Kerbs** are laid along both sides, in stone bricks, or the stone of your [colony style](Colony-Styles.md).
- **Lamps** stand about every ninth block.
- **Signs** stand at the turnings and name the building the way leads to.

![A street sign](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/streets/nerocolonies_streets_signs.png)

A street never goes over a building's ground, a field or quarry, water, a block with something in it, or anything a player
or another mod protects. Where there is no room it stays narrow. A piece that is dug up is laid again.

## Draw a street yourself

The owner and Chiefs can draw streets with the **Colony Planner**:

1. Sneak and use the Planner on a block until it says **Planner: draw a street**.
2. Use it where the street starts.
3. Use it where the street ends. Lights show the way it will go.
4. Use the same spot again to confirm.

The next street starts where the last one ended, so you can draw a long one in pieces. A drawn street gets kerbs, lamps and
signs at once, in a colony of any stage from Settled on.

Sneak-use again for **tram stops**, for **take a street away** and for [walls](Walls-and-Bell.md). A street you take away becomes an ordinary path again, and
its lamps and signs go back to storage.

## Bridges and steps

When a path has to cross water or a gap, or has to go a long way round, Nerans build the shorter way:

![A bridge with railings over a canal](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/streets/nerocolonies_streets_bridge.png)

- **Bridges** are made of planks, 3 blocks wide, with railings and pillars. A longer one arches up, so that boats still pass
  under it.
- **Steps** lead up hills and down into hollows.

![Steps up a steep hill](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/streets/nerocolonies_streets_stairs.png)

The longest bridge or stairway is 24 blocks. Everything stays inside the claim.

## Handcarts

Once the colony has a stretch of wide street, its Porters push a **handcart**. They then carry up to 128 items of four kinds on
one trip. Nerans who bring goods to the Trade Dock use one too.

![A Porter with a handcart](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/streets/nerocolonies_streets_handcart.png)

The goods are always with the Neran, and the cart is only how they carry them. Nothing can be lost with a cart.

## The tram

![The tram at its stop](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/streets/nerocolonies_streets_tram.png)

A **Thriving** colony plans a tram line along its streets by itself: it picks the stops, lays the track and sends the tram.
You can also choose the stops yourself, in any colony with streets:

- use the Colony Planner in its **tram stops** mode beside a street, or
- craft a **Tram Stop** and place it beside a street.

From then on the line is yours, and the colony adds no stops of its own. `/nerocolonies tram auto` gives it back to the
colony. A line has 2 to 12 stops, and all of them have to be beside streets that join up.

### Ride it

Use a Tram Stop to call the tram. It tells you how long it takes. When the tram stands at a stop, use it to get on, and sneak
to get off. It has 8 seats.

![Nerans riding the tram](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/streets/nerocolonies_streets_tram_nerans.png)

![Riding the tram over a bridge](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/streets/nerocolonies_streets_tram_ride.png)

Nerans take the tram on their way when it is quicker than walking. Nobody is ever lost or stuck on it: when a line is
taken up, when its part of the world unloads or when trams are switched off, everybody is set down beside the track.

When nobody needs it, the tram waits at a stop. It never pushes anybody: it waits for whoever stands on the track, and after a
while it goes past them. It carries people only, never goods.

### Stations, harbours and spaceports

A stop serves what stands within 14 blocks of it. When the colony picks its stops, it likes places beside:

- a train station of [NeroLogistics](https://www.curseforge.com/minecraft/mc-mods/nerologistics),
- a berth of [NeroShips](https://www.curseforge.com/minecraft/mc-mods/neroships),
- a cargo pad or launch site of [Nerospace](https://www.curseforge.com/minecraft/mc-mods/nerospace).

The stop's answer says so when you use it. None of these mods is needed.

## What it costs

| Piece | From storage |
| --- | --- |
| Paving, kerb, step | 1 cobblestone or your style's block |
| Bridge deck, railing, sign | 1 plank each |
| Bridge pillar | 1 log or 4 planks |
| Lamp | a wall, a fence and a lantern; or cobblestone, a plank and a lantern, or iron and a torch |
| Tram track | 1 Tram Track, or 1 cobblestone and 1 iron ingot |
| Tram stop | 1 Tram Stop, or 4 iron ingots, a lantern and 2 planks |

Nothing is made from nothing. What is missing shows on the colony's [needs list](Construction.md#the-needs-list), and the work goes
on when it is there. What a Neran digs out goes to storage.

## Commands

| Command | What it does |
| --- | --- |
| `/nerocolonies streets` | How much street, bridge and track the colony has, and what the next piece needs |
| `/nerocolonies streets draw <from> <to>` | Draws a street between two places |
| `/nerocolonies streets remove <from> <to>` | Takes one away |
| `/nerocolonies tram` | How the tram is doing |
| `/nerocolonies tram stop <place>` | Adds a stop beside the street there |
| `/nerocolonies tram clear` | Takes the line up. Track and stops go back to storage |
| `/nerocolonies tram auto` | Lets the colony choose its stops |

## Settings

| Key | Default | What it does |
| --- | --- | --- |
| `streetsEnabled` | `true` | Busy paths become streets, and streets can be drawn |
| `busyPathSteps` | `24` | How busy a path has to be to become wide. Three times as many make a street |
| `streetBlocksPerCycle` | `12` | Blocks the colony lays per cycle when no Builder did |
| `bridgesEnabled` | `true` | Bridges and steps |
| `maxBridgeLength` | `24` | The longest bridge or stairway |
| `handcartsEnabled` | `true` | Porters push handcarts |
| `tramsEnabled` | `true` | Tram lines. `false` stops the tram and lets everybody off |

Switching something off never takes away what stands.

## For mod and pack makers

Three block tags tell the colony where a tram stop is useful. Add your own station or harbour to them:

- `nerocolonies:tram_connections/train_stations`
- `nerocolonies:tram_connections/harbours`
- `nerocolonies:tram_connections/spaceports`

What the colony stores about its streets is on the page [Data storage](Data-Storage.md#14-the-streets-nerocoloniesstreets). It holds
blocks of the colony only, and nothing about who walks or rides.
