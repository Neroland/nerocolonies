# Buildings

What a colony builds, how it decides, where it puts things, how you place a building yourself, and a
reference table of every building that ships with the mod.

For the pace of building and the part your materials play, see [Construction](Construction.md). For
the stages that gate the buildings, see [Progression](Progression.md).

## What gets built next

Whenever a colony has room for another building site it takes the first of these that applies:

1. **A building you placed by hand** with the Colony Planner, oldest first.
2. **An upgrade** of a building that already stands.
3. **Its own choice**: the most urgent blueprint it is eligible for, at the best site it can find.

A colony with no Builders builds one thing at a time. Each Neran with the Builder trade lets it keep one
more site going, up to `maxConcurrentBuilds` (default 3), and the next building starts only once every
building already under way has been started. See [Construction](Construction.md#several-sites-at-once).

### What the colony is eligible to choose

For its own choice a blueprint has to pass every one of these:

| Rule | Detail |
| --- | --- |
| The colony has reached the blueprint's stage | While Founding, only the Starter Works |
| It is a first-level building | Higher levels arrive only as upgrades |
| The colony has not built its `max` of it | Each blueprint carries its own limit. A building upgraded to a later level still counts |
| It fits the server's size limits | `maxBlueprintFootprint` (default 32) on either axis, `maxBlueprintHeight` (default 40). Levels of its upgrade chain past those limits are left out of its plot |
| Its research, if it names any, is unlocked | — |
| Housing only: the colony is short of beds | Fewer than two free. The Starter Works are exempt |
| The colony is under its structure cap | `maxAutoStructures` times its stage multiplier — see [Progression](Progression.md#what-each-stage-unlocks) |

Among the blueprints that pass, the lowest `priority` number goes first, ties broken by id. Priority
is one order across every stage: a Growing-stage Longhouse (13) is more urgent than a Settled-stage
Farm Plot (20) once the colony is Growing and short of beds.

**The housing rule** is what keeps a colony from covering its claim in houses. With the shipped
content a newly Settled colony has four beds in the Founder's Lodge and two founders: two beds free,
so no housing. It builds a farm plot, a depot shed and so on. When arrivals fill the lodge it builds a
home, and the cycle repeats.

### Finding a site

Each cycle the colony takes the **two most urgent** eligible blueprints and tests up to eight
candidate sites for each. Candidates are walked in rings outwards from the beacon, so a colony grows
from its centre. When it has been all the way round without success it rests for ten cycles and
starts again.

If neither of the two can be sited, nothing further down the list is tried. A colony that has no
room for its two most urgent buildings reads `Looking for flat, open ground in the claim` even though
a smaller building might fit. Clearing or levelling ground fixes it, and so does placing one of them
by hand.

## Where a colony may build

For a building whose later levels are bigger, the colony first tries each site with the rules below
applied to its whole **plot** (see [Plots](#plots)). Where the plot does not fit, it tries the same
spot with the first level's footprint alone.

| Rule | Detail |
| --- | --- |
| Inside the claim | Every column of the footprint, and re-checked for every block as it is placed |
| Loaded chunks only | The colony never loads a chunk to look at it or to build in it |
| Roughly level ground | The ground under the footprint may vary by at most two blocks. Trees, plants and snow layers are ignored when measuring |
| Not too far above or below the beacon | The lowest ground under the footprint may lie up to 32 blocks below or above the beacon (`buildHeightBelow`, `buildHeightAbove`), so a colony spreads up a hill and down into a valley. It looks near the beacon's own height first. For a site more than 4 blocks higher or lower it also checks that its Nerans can walk there, along a path or up a [stairway](Streets-and-Trams.md) it can build. A building you place by hand needs no way, so you can build that yourself. In the Nether and other worlds with a ceiling the limit is 4 blocks |
| A street around every building | At least 2 blocks between its footprint and any building the colony has finished. A new building may be sited over a [path](Paths.md) that is not laid yet; those path cells are dropped and the route is not laid there |
| Clear of work sites | At least 2 blocks between its footprint (or plot) and every quarry's or field's reserve (see [Work sites](Work-Sites.md)). This holds for hand-placed buildings and for a plot claimed around a standing building too |
| Nothing of yours in the way | Every cell that will receive a block must hold something replaceable (air, grass, water) or something the colony may clear |
| Solid ground underneath | No part of the bottom layer may hang over a gap |

The bottom layer rests on the lowest ground under the footprint, and bumps of up to two blocks are
dug out as it builds.

**Your blocks win.** If you build on a site part way through, the colony skips those cells. It does
not overwrite a block it is not allowed to clear, and it never demolishes anything it has built.

### Up a hill and down a cliff

A colony on a hilltop builds in the valley below it and lays steps up to its beacon. One at the foot of a cliff builds on top of it once
it has found a way to put up a stairway there.

![A colony on a hill with buildings at its foot](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/heights/nerocolonies_heights_hill.png)

A Neran who sees no direct way home or to work looks for the long way round, up the stairways and across the bridges. They wade through
water only when there is no dry way.

![A stairway up a cliff to a house on top](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/heights/nerocolonies_heights_cliff.png)

Finding a way takes a while, so a site far above or below the beacon may come a few minutes after the level ground is full.

### Which way it faces

Every blueprint has a front: its south side, where the entrance is. A building the colony places for
itself is turned so the front faces the beacon. Block states turn with it, so stairs and doors still
point the right way. A blueprint can opt out with `"rotate": false`.

### Land clearing

With `landClearingEnabled` on (the default) a colony clears natural blocks out of its way. What it
breaks goes into colony storage; anything that does not fit is dropped where it stood.

Block tags decide what "natural" means, and a datapack can add to or replace any of them:

| Tag | File | What it holds |
| --- | --- | --- |
| `nerocolonies:clearable` | `data/nerocolonies/tags/block/clearable.json` | Everything the colony may break to make room: the vegetation tag below, plus dirt, grass, podzol, mycelium, sand, gravel, stone and its common variants, deepslate, tuff, snow blocks and moss blocks |
| `nerocolonies:clearable_vegetation` | `data/nerocolonies/tags/block/clearable_vegetation.json` | The part of that list that sits *on top of* the ground: logs, leaves, flowers, saplings, grasses, ferns, snow layers, vines, mushrooms, bamboo, pumpkins and melons. These are also ignored when the colony measures how level a site is |
| `nerocolonies:protected` | `data/nerocolonies/tags/block/protected.json` | Blocks the colony never breaks, whatever else they are: beds, doors, rails, signs, chests, barrels, shulker boxes, hoppers, furnaces, redstone components, spawners, and every NeroColonies block |
| `nerocolonies:living_trees` | `data/nerocolonies/tags/block/living_trees.json` | Logs and leaves of living trees from other mods, `#neroland:living_logs` among them. The colony never breaks or replaces them, and does not put a building where one grows. Empty when no such mod is installed |
| `nerocolonies:quarryable` | `data/nerocolonies/tags/block/quarryable.json` | What a Miner may dig out of its quarry: overworld and nether base stone, dirt, sand, gravel, cobblestone, clay, calcite, sandstone, the vanilla ores, and the common `c:ores`, `c:stones`, `c:cobblestones`, `c:gravels` and `c:sands` tags when another mod fills them. `nerocolonies:protected` still wins. See [Nerans and professions](Nerans-and-Professions.md#what-they-do) |

A [Deep Mine](Deep-Mine.md#for-pack-makers) has tags of its own.

Beyond the tags, two things are never touched: **any block with a block entity**, and any block of
another finished building.

A blueprint also marks the cells it wants empty — an interior, a doorway — and natural blocks in
those cells are cleared too, working from the top of the blueprint down. Clearing stops at the
blueprint's own edges: the crown of a tree taller than the building is left where it is.

Set `landClearingEnabled` to `false` and a colony builds only where the ground is already clear.

### Water and lava

Since 1.0.0 a colony keeps water and lava out of its buildings. With `fluidClearingEnabled` on (the
default) it takes away the fluid in a building's **band**: the footprint and one block round it, from
the floor up to the building's height.

- **A site under construction** is cleared as it is built: a few cells every colony cycle, at no cost
  to the build, working from the top down and starting again from the top once it has been round, so
  fluid that flows back in is met again.
- **Finished buildings** are checked by the repair survey and their Builders and Masons clear what it
  finds, one cell per stroke, with nothing taken from storage. See [Repairs](Repairs.md#water-and-lava).
- **`/nerocolonies colony clearfluids`** (owner, Chief or operator) queues the water and lava round
  every finished building of the colony you stand in at once. See [Commands](Commands.md#colony-clearfluids).

What is taken away, and what is not:

| In the cell | What happens |
| --- | --- |
| Water or lava, source or flowing | Removed: the cell becomes air. |
| Seagrass, a bubble column or another block that gives way and holds water | Removed; any drops go to colony storage. |
| The building's own block, waterlogged (a stair or slab filled by a bucket) | Drained. |
| Anybody else's waterlogged block, kelp, or a block with contents | Left alone. |
| A cell where the blueprint has a block | Left to the build or the repair, which replaces the fluid with the block. |

The land rules hold as always: only inside the claim, never a block in `nerocolonies:protected`, never a
block with a block entity, and never in another finished building. Fluid that is **fed** from outside
the band or the claim — a lake beside the building, a lava fall from beyond the claim — is left alone,
because taking it away would only let it flow straight back; the colony builds no dams. A building whose
blueprint places water, lava or a waterlogged block itself (a farm, a well, a harbour) keeps its fluids
and is never cleared.

### The entrance check

When a building with an interior is finished, the colony checks that the inside can be walked into
from the spot in front of it. If it cannot, a doorway one block wide and two high is opened in the
wall nearest that spot. The blocks removed go to colony storage.

That spot is the building's **access spot**: a place to stand just outside the footprint, at the
middle of the front where possible. It is where the builder stands, where anyone in the way of a
build is moved to, and where a tradesperson working at that building goes.

## The Colony Planner

The **Colony Planner** is an item for the colony's owner and its Chiefs. It places a building of
your choice at a spot of your choice. It is crafted, shapeless, from a paper, a compass and a copper
ingot.

1. **Stand inside the claim and use it in the air.** Each use selects the next building the colony
   can plan and shows its name and footprint above the hotbar.
2. **Sneak-use it** to turn the selected building a quarter turn clockwise. It starts with its front
   facing south.
3. **Use it on the ground.** The footprint is drawn in particles, centred on the block you clicked:
   green sparkles if the building fits there, flames if it does not. If it does not fit, the chat says why: how
   uneven the ground is and where, which block is in the way, which building is too close, or where
   the claim ends.
4. **Use it on the same spot again** within 30 seconds to confirm. The plan joins the queue.

What can be planned is nearly the same list the colony chooses from: first-level buildings, at or
below the colony's stage, with their research unlocked, inside the server's size limits and not yet
at their `max` counting what is queued. The differences are the point of the tool:

- the housing rule does not apply, so you can add homes before the colony feels short;
- the structure cap does not apply;
- while the colony is Founding you can plan the Starter Works, which lets you choose where they go.

A planned building is paid for and built exactly like any other. Planning does not make it free and
does not skip the queue of blocks to place; it only decides *what* and *where*.

Things to know:

- The queue holds `maxConcurrentPlans` plans (default 4). When it is full, wait for a building to
  start.
- A building from another mod, a wonder or one of your own designs starts only once colony storage holds its
  materials. The chat says what is still missing when you confirm it, the Planning Table says it under the queued
  plan, and the materials are on the [needs list](Construction.md#the-needs-list). Until then the builders go on with
  other buildings.
- A site is checked when you preview it and again when its turn comes. If something has been built
  there in the meantime the plan is dropped, without taking any materials.
- Which building you have selected is remembered only in memory, per player, and is forgotten when
  you log out.
- Anybody who is not the owner or a Chief is told they may not, and nothing happens.

Buildings **you** designed are in the same list, after those of the colony. See [Your own buildings](Your-Own-Buildings.md).

### The Chief's Planning Table

The **Chief's Planning Table** is a block that reads the plans back to you. Use it and it lists, in
chat, the buildings the colony can plan with their footprints, then the ones that are not available
yet with the stage or research they need, then what is queued, in what order, and which materials each plan still waits for. It is crafted from three paper, four copper ingots and a crafting table, and the colony builds
one for itself in its Planning Hall.

The same readout is available from anywhere with `/nerocolonies colony plan list <colony>`, and
`/nerocolonies colony plan cancel <colony> <n>` removes queued plan number *n*. See
[Commands](Commands.md#colony-plan-listcancel).

## Building styles

A colony can build in a **style**: the same buildings, doing the same things, with a different look.
Two styles ship with the mod, Dune Outpost and Void Station, and datapacks can add more. The owner or a Chief picks it in the beacon's Colony tab or with
`/nerocolonies colony style set`. A new style applies to the next building the colony starts; what
stands keeps its look, and upgrades keep the style of the building they upgrade. See
[Colony styles](Colony-Styles.md), which also shows how to make one.

## Upgrades

A blueprint can name a successor with `upgrade_to`. Once a building stands, and the colony has
reached the successor's stage and research, the building is upgraded **in place**: same facing, the
next level's blocks laid over the old ones. A successor may be the same size or bigger, never
narrower or shallower.

- An upgrade is chosen ahead of any new building the colony would pick for itself, so a new Neran
  Cottage is taken up to level III before the colony moves on.
- It needs the successor's materials, and builds from scrap without them like anything else.
- Blocks that differ are swapped, and what comes out goes to colony storage. Protected blocks and
  blocks with a block entity are left alone.
- Every block of the old level that the next level does not replace is taken down into colony
  storage, a few a cycle, before the upgrade is finished: where the next level has air, where it places
  nothing at all (the corners beside a gable, for instance), and anything above its top. Only blocks the
  old level itself placed come down, so the old roof never stays standing inside or under the new one.
- It replaces the building's record rather than adding one, so the structure count does not change.
  Its `max` still counts it: a colony with its one Mine Head upgraded to Mine Head II does not build
  another Mine Head.

The shipped chains are Neran Cottage → II → III, Watchtower → II → III, Farm Plot → II → III,
Lumber Yard → II → III, Mine Head → II → III, School → II → III, Inn → II → III and Trade Dock → II → III. All but the School, the Inn, the Cottage and the
Watchtower grow as they upgrade.

A successor may also come from another mod. The twelve planetary buildings name a level II that
Nerospace 2.8.0 ships (see [Planetary colonies](Planetary-Colonies.md#bigger-planetary-buildings)).
Without that mod the building simply has no upgrade and its plot is just its own footprint.

### Plots

A building whose upgrades grow reserves a **plot** when it is first sited, if the ground allows: a
square of ground as wide and as deep as the biggest level of its chain. The first level stands centred along the plot's width,
with its front on the plot's front edge, and each bigger level fills more of the plot towards the
back and the sides. Working blocks such as the Farm Station stay on the same spot from level to level.

- The plot is set aside from the start. No other building is sited in it or within two blocks of it,
  and Nerans clearing land leave it alone.
- The colony prefers a site where the whole plot passes the siting rules. Where it does not, the
  building is built on its own footprint with no plot, so a big plot never stops it being built.
- When the next level grows, the blocks of the old level that it no longer uses are taken down and go
  to colony storage. Only blocks the old level placed are removed. **Your blocks win**: anything you
  built in the plot is skipped, never replaced.
- A building with no plot (built without room for one, or finished before plots existed) grows only
  if the ground around it is free. When its upgrade is bigger, the colony tries to claim a plot around
  it: flat ground, inside the claim, clear of other buildings. If there is no room, the building
  simply stays at its current level.
- The plot is recorded with the building, and the one under construction keeps its plot with the
  build. Both are colony data; neither holds anything about a player.
- A building's [work site](Work-Sites.md) (a Mine Head's quarry, a farm's field) is sited clear of the
  building's plot, or of the plot it will need when it has none yet, so the site never stops the
  building growing. Upgrading the building widens its site too: a quarry from 5 × 5 to 7 × 7 to 9 × 9,
  a field from 9 × 9 to 11 × 11 to 13 × 13.

A hand-placed building gets the same treatment: the planner reserves the plot when it fits and
otherwise accepts the building on its own footprint. Leave room around it if you want it to grow.

## What a finished building is

When the last block is placed the colony records the building: which blueprint, where, which way it
faces and its level. That record is what opens trades, marks meal spots and gathering places, keeps
other buildings two blocks away and makes upgrades possible. A colony remembers up to 512 of them.

The record is not re-checked for what it opens: breaking part of a finished building does not close
the trade it opened. Since 1.0.0 the colony does check its buildings against their blueprints and its
Builders and Masons put missing blocks back from storage; a block somebody else placed is left alone
(see [Repairs](Repairs.md)).

Housing is the exception that reads the world: beds are counted by the housing sweep from the
Habitat Pods actually standing in the claim, so breaking those does cost capacity. See
[Colony basics](Colony-Basics.md#housing-and-the-housing-scan).

## Shipped buildings

Sixty-nine blueprints ship with the mod. Within each stage they are listed most urgent first.

Reading the tables:

- **Footprint** is width × depth × height in blocks, before any turning.
- **Max** is how many one colony builds. `upgrade only` marks a level that is reached by upgrading.
- **Housing for N** is the capacity of the Habitat Pods the building contains.
- **Trade** means the building opens places in that trade — see
  [Nerans and professions](Nerans-and-Professions.md#trades).
- **Contains a …** names a working block inside the building. A station or machine the colony builds
  for itself still needs power and inputs from you.

### Founding: the Starter Works

| Building | Category | Footprint (w × d × h) | Max | Unlocks and provides | Upgrades to |
| --- | --- | --- | --- | --- | --- |
| Founder's Lodge | Housing | 9 × 6 × 7 | 1 | housing for 4; trade: Builder | — |
| Homestead Farm | Farm | 9 × 9 × 3 | 1 | trade: Farmer; contains a Farm Station | — |
| Lumber Yard | Industry | 9 × 9 × 4 | 1 | trade: Forester | Lumber Yard II |
| Mine Head | Industry | 7 × 7 × 7 | 1 | trade: Miner | Mine Head II |

### Settled

| Building | Category | Footprint (w × d × h) | Max | Unlocks and provides | Upgrades to |
| --- | --- | --- | --- | --- | --- |
| Habitat Pod | Housing | 5 × 5 × 5 | 6 | housing for 2 | — |
| Neran Cottage | Housing | 9 × 7 × 8 | 8 | housing for 2 | Neran Cottage II |
| Neran Cottage II | Housing | 9 × 7 × 9 | upgrade only | housing for 4 | Neran Cottage III |
| Neran Cottage III | Housing | 9 × 7 × 11 | upgrade only | housing for 6 | — |
| Farm Plot | Farm | 5 × 5 × 2 | 2 | trade: Farmer; contains a Farm Station | Farm Plot II |
| Depot Shed | Storage | 5 × 5 × 5 | 2 | contains a Colony Depot | — |
| Granary | Storage | 9 × 7 × 9 | 2 | midday meal spot | — |
| Hauler's Depot | Storage | 11 × 7 × 9 | 1 | trades: Hauler, Porter; contains a Colony Depot | — |
| Canteen | Civic | 13 × 7 × 10 | 1 | trade: Cook; midday meal spot | — |
| Oxygen Hut | Life Support | 5 × 5 × 6 | 1 | contains a Colony Oxygen Generator | — |
| Needs Board Pavilion | Civic | 5 × 5 × 6 | 1 | contains a Needs Board | — |
| Gratitude Cache Pavilion | Civic | 5 × 5 × 6 | 1 | trade: Quartermaster; enables the Gratitude Cache; contains a Gratitude Cache | — |
| Planning Hall | Civic | 11 × 7 × 9 | 1 | trades: Lamplighter, and Engineers for [tagged machines](Your-Own-Machines.md); contains a Chief's Planning Table | — |
| Toolsmith's Forge | Industry | 11 × 7 × 11 | 1 | trade: Toolsmith; contains a Fabricator Station | — |
| Fishing Hut | Farm | 8 × 7 × 7 | 1 | trade: Fisher | — |
| Mill | Farm | 9 × 7 × 9 | 1 | trade: Miller | — |
| Research Cabin | Industry | 6 × 6 × 5 | 1 | trade: Researcher; contains a Research Station | — |
| Watch Post | Defence | 5 × 5 × 10 | 2 | trade: Guard; guard post | — |
| Kennel | Defence | 9 × 7 × 4 | 1 | trades: Beastkeeper, Rancher; keeps 2 guardian wolves | — |
| Well Plaza | Civic | 9 × 9 × 5 | 1 | evening gathering place | — |
| Trade Dock | Storage | 9 × 9 × 7 | 1 | trade: Porter; [trade lanes and expeditions](Trade-Lanes.md); contains a Trade Dock and three Storage Crates | Trade Dock II |

### Growing

| Building | Category | Footprint (w × d × h) | Max | Unlocks and provides | Upgrades to |
| --- | --- | --- | --- | --- | --- |
| Longhouse | Housing | 17 × 7 × 9 | 4 | housing for 8; needs research: Basic Shelter | — |
| Farm Plot II | Farm | 9 × 9 × 3 | upgrade only | trade: Farmer; contains a Farm Station | Farm Plot III |
| Greenhouse | Farm | 9 × 13 × 10 | 2 | trade: Farmer; contains a Hydroponics Station; needs research: Hydroponics | — |
| Stables Pasture | Farm | 15 × 11 × 7 | 1 | — | — |
| Mason's Yard | Industry | 9 × 7 × 5 | 1 | trade: Mason | — |
| Lumber Yard II | Industry | 13 × 13 × 4 | upgrade only | trade: Forester | Lumber Yard III |
| Mine Head II | Industry | 11 × 11 × 7 | upgrade only | trade: Miner | Mine Head III |
| Workshop Hall | Industry | 15 × 9 × 11 | 1 | trade: Builder; contains a Fabricator Station; needs research: Component Fabrication | — |
| Barracks | Defence | 13 × 7 × 9 | 2 | housing for 4; trade: Guard; guard post | — |
| Watchtower | Defence | 7 × 7 × 13 | 3 | trade: Guard; guard post | Watchtower II |
| Watchtower II | Defence | 7 × 7 × 22 | upgrade only | trade: Guard; guard post | Watchtower III |
| Watchtower III | Defence | 7 × 7 × 32 | upgrade only | trade: Guard; guard post | — |
| Med Bay | Civic | 11 × 7 × 9 | 1 | trade: Medic | — |
| School | Civic | 13 × 13 × 11 | 1 | trade: Teacher; [lessons](School-and-Masters.md) on 4 chairs; contains a School Board | School II |
| School II | Civic | 13 × 13 × 14 | upgrade only | trade: Teacher; 8 chairs; Nerans can become masters | School III |
| Inn | Civic | 19 × 14 × 13 | 1 | trade: Innkeeper; room for 3 [visitors](Visitors-and-the-Inn.md); contains a Reception Desk | Inn II |
| Inn II | Civic | 19 × 14 × 13 | upgrade only | trade: Innkeeper; room for 5 visitors | Inn III |
| Market Square | Civic | 15 × 15 × 5 | 1 | evening gathering place | — |
| Quarry Terrace | Industry | 13 × 11 × 8 | 1 | trade: Miner; contains a Refinery Station; needs research: Ore Refining | — |
| Golem Forge | Defence | 11 × 9 × 11 | 1 | trade: Beastkeeper; keeps 1 guardian iron golem | — |
| Windmill | Farm | 13 × 9 × 19 | 1 | trade: Farmer; contains a Farm Station | — |
| Trade Dock II | Storage | 13 × 13 × 9 | upgrade only | trade: Porter; contains a Trade Dock and six Storage Crates | Trade Dock III |

### Thriving

| Building | Category | Footprint (w × d × h) | Max | Unlocks and provides | Upgrades to |
| --- | --- | --- | --- | --- | --- |
| Farm Plot III | Farm | 13 × 13 × 3 | upgrade only | trade: Farmer; contains a Farm Station | — |
| Crystal Biodome | Farm | 25 × 25 × 13 | 1 | trade: Farmer; contains a Farm Station | — |
| Lumber Yard III | Industry | 17 × 17 × 4 | upgrade only | trade: Forester | — |
| Hydroponic Spire | Farm | 15 × 15 × 40 | 1 | trade: Farmer; contains a Hydroponics Station; needs research: Hydroponics | — |
| Mine Head III | Industry | 15 × 15 × 7 | upgrade only | trade: Miner | — |
| Observatory | Industry | 17 × 17 × 14 | 1 | trade: Researcher; contains a Research Station | — |
| Grand Town Hall | Civic | 23 × 21 × 39 | 1 | evening gathering place; contains a Needs Board, a Chief's Planning Table | — |
| Grand Bazaar | Civic | 27 × 19 × 13 | 1 | evening gathering place | — |
| Amphitheatre | Civic | 27 × 21 × 11 | 1 | evening gathering place | — |
| Colony Citadel | Defence | 31 × 31 × 14 | 1 | trade: Guard; guard post | — |
| Harbour | Civic | 25 × 17 × 10 | 1 | evening gathering place | — |
| Nexus Spire | Landmark | 21 × 21 × 40 | 1 | — | — |
| Lighthouse | Landmark | 11 × 11 × 32 | 1 | — | — |
| Sky Bridge | Landmark | 31 × 9 × 27 | 1 | — | — |
| School III | Civic | 13 × 13 × 16 | upgrade only | trade: Teacher (two places); 12 chairs | — |
| Inn III | Civic | 19 × 14 × 14 | upgrade only | trade: Innkeeper; room for 8 [visitors](Visitors-and-the-Inn.md) | — |
| Trade Dock III | Storage | 17 × 17 × 11 | upgrade only | trade: Porter; contains a Trade Dock and nine Storage Crates | — |

### Metropolis

| Building | Category | Footprint (w × d × h) | Max | Unlocks and provides | Upgrades to |
| --- | --- | --- | --- | --- | --- |
| Arcology Tower | Housing | 19 × 19 × 40 | 2 | housing for 16; needs research: Pressurised Modules | — |
| Grand Archive | Civic | 25 × 19 × 21 | 1 | trade: Researcher; contains a Research Station | — |
| Floating Garden | Landmark | 21 × 21 × 19 | 1 | — | — |
| Skyport | Landmark | 27 × 27 × 35 | 1 | — | — |
| Colossus | Landmark | 15 × 13 × 34 | 1 | — | — |

Every design is original to this mod; see [`CREDITS.md`](https://github.com/Neroland/nerocolonies/blob/main/CREDITS.md). Blueprints are datapack
content: the file format is on [Content format](Content-Format.md#blueprints).

## Buildings from other mods

Other mods can add buildings of their own. These are always built from supplied materials, start only
when their whole bill is in storage, are never a stage requirement and never hold up the queue. When
such a mod is removed, the colony forgets its buildings and leaves what stands as it is. Such a
building may contain NeroColonies' own habitat blocks and work stations, so it can house Nerans and
give them work. See [Mod buildings](Mod-Buildings.md).

## Configuration

| Key | Default | Effect |
| --- | --- | --- |
| `maxBlueprintFootprint` | 32 | Largest footprint, on either axis, the colony will build or let you plan |
| `maxBlueprintHeight` | 40 | Tallest blueprint the colony will build or let you plan |
| `landClearingEnabled` | true | Whether natural blocks are cleared from a site |
| `fluidClearingEnabled` | true | Whether water and lava are taken away from sites and finished buildings |
| `maxConcurrentPlans` | 4 | Hand-placed plans a colony may have queued |
| `maxAutoStructures` | 12 | Structures a Settled colony builds unprompted; multiplied at later stages |
| `buildHeightAbove` | 32 | Blocks above the beacon a colony may build |
| `buildHeightBelow` | 32 | Blocks below the beacon a colony may build |

See [Config](Config.md) for ranges.

Many of these buildings also make things you ask for. [Colony orders](Colony-Orders.md#what-each-building-makes) lists
which one makes what.

## See also

- [Construction](Construction.md) — build speed, supply and the needs list
- [Repairs](Repairs.md) — how damage to a finished building is found and put right
- [Progression](Progression.md) — the stages that gate these buildings
- [Nerans and professions](Nerans-and-Professions.md) — the trades buildings open
- [Roles and defence](Roles-and-Defence.md) — who may plan, and what the defence buildings do
- [Content format](Content-Format.md) — writing your own blueprints
- [Mod buildings](Mod-Buildings.md) — buildings shipped by other mods
