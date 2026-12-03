# Paths

A colony that has settled in starts to wear paths between its buildings. Each finished building gets a
walking route from its front door to the beacon, the routes join up into a network of streets, and the
colony's Builders lay them a block at a time whenever nothing is being built. Nerans walk faster on
them.

## When it happens

Path work runs when all of these hold:

- the colony has reached the **Settled** stage (see [Progression](Progression.md));
- **nothing is under construction** — buildings always come first;
- work has not stopped (morale and life support are fine; see [Life support](Life-Support.md));
- `pathsEnabled` is on (it is by default).

The colony plans the route for **one building per colony cycle**, nearest the beacon first. An existing
colony that updates therefore grows its network gradually, building by building.

## How a route is chosen

A route starts on the cell just outside the middle of the building's front face (for a building on a
reserved [plot](Buildings.md#plots), the middle of the plot's front edge, because the plot is kept free
for the building's bigger levels). It ends on any cell within two blocks of the beacon.

- It moves between neighbouring blocks only, and only where the ground rises or falls by **at most one
  block**. A two-block step is never taken; the route goes round instead.
- Ground that already carries a path, or is already queued for one, is much cheaper to cross than open
  ground, so new routes **join the streets that are already there** instead of running alongside them.
- The search stays inside the claim and gives up after a fixed amount of work. A building with no
  route is tried again after the colony finishes another building.
- **Nothing is ever loaded for a path.** If part of the claim is not loaded the colony plans again on a
  later cycle.

## Where a path may go

A path block is only ever laid where all of these hold:

| Rule | Detail |
| --- | --- |
| Inside the claim | And in a loaded chunk |
| Off the buildings | Never on a building's ground (its plot, or its footprint) or on the site under construction |
| Off the work sites | Never through a quarry's or field's reserve (see [Work sites](Work-Sites.md)). A path may run right beside one |
| Natural ground | The ground block is in the tag `nerocolonies:path_ground` (grass, dirt, sand, gravel, stone and the like, plus Nerospace planet ground when Nerospace is installed), or is already a path |
| Nothing of yours | Never a block in `nerocolonies:protected`, never a block with a block entity |
| Dry | No water or other fluid in the ground block or just above it |
| Room to walk | The two blocks above are air or plants the colony may clear (`nerocolonies:clearable_vegetation`). A tree trunk is never cut for a path |

Plants in the way are cleared into colony storage as the block is laid. Every rule is checked again just
before a block is laid; a queued cell that no longer passes them (a building was sited there, say) is
simply dropped. The same goes for a queued cell on ground that has since become a work site.

## What gets laid

| Grade | From | What |
| --- | --- | --- |
| **Trodden path** | Settled | Grass and dirt (tag `nerocolonies:trodden_ground`) become a dirt path, free. Like a shovel, this yields nothing. Sand, stone and planet ground wait for the paved grade |
| **Paved road** | Thriving | The colony's [style](Colony-Styles.md) look of cobblestone: cobblestone in the standard look, sandstone in Dune Outpost, cobbled deepslate in Void Station. Each block takes **one of that block from colony storage**; the block it replaces goes into storage |

With no paving block in storage a cell simply waits; nothing complains and nothing is fabricated. Once a
colony is Thriving, its Builders also go back over the dirt paths it laid earlier and pave them, after
the new cells.

The laid blocks are in the tag `nerocolonies:paths`, which a datapack can extend.

## Who lays them

**Builders**, between buildings: each one walks to the next queued cell and lays it, one block per
stroke, and that counts as its work (see
[Nerans and professions](Nerans-and-Professions.md#the-special-trades)). In any colony cycle in which no
Builder laid a block — nobody is nearby, or the colony has no Builder yet — the colony lays up to
`pathCellsPerCycle` blocks itself.

A colony queues at most 4096 path cells at a time; a route waits until there is room for all of it.

## Walking faster

A Neran standing on a block in `nerocolonies:paths` inside its own colony's claim walks
`pathSpeedBonusPercent` percent faster (20% by default). It never applies to players, and the bonus is
never saved: it is worked out afresh as the Neran walks.

## Configuration

| Key | Default | What it does |
| --- | --- | --- |
| `pathsEnabled` | `true` | Plan and lay paths at all. Paths already laid stay when it is turned off |
| `pathCellsPerCycle` | `4` | Blocks the colony lays per cycle when no Builder did (0–32; 0 leaves it all to the Builders) |
| `pathSpeedBonusPercent` | `20` | The Nerans' speed bonus on a path (0–50) |

See [Config](Config.md) for every key.

## What is stored

One store, `nerocolonies:paths`: which buildings have their route planned and which ground blocks are
still to be laid or paved. Positions inside the colony's own claim only, nothing about any player. See
[Data storage](Data-Storage.md#6-the-path-store--nerocoloniespaths).
