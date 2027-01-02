# Autonomous construction

A colony builds itself. You place a beacon, two founders arrive with it, you supply the four Starter
Works, and from then on the colony picks its own buildings and puts them up a few blocks at a time —
no build orders, no assignment screen. Your lever is **supply**: bring the materials and the same
structure goes up four times faster.

This page covers the founders, the pace of building, supply, the needs list and the levers an
operator has. *What* a colony builds and *where* is on [Buildings](Buildings.md).

## Founders

Placing a colony beacon puts `founderColonistCount` Nerans (default **2**) on the ground next to
it, immediately — not on the first colony cycle. They are the seed of the whole loop: housing is what
lets Nerans arrive, and building housing is what Nerans do, so without founders nothing can ever
start.

Founders are held on the roster **regardless of housing capacity**. That is a floor, not an
exemption:

- they still count toward `colonistsPerColony` and the server-wide `maxLoadedColonists`;
- they get exactly the same life support, food and morale treatment as anybody else — on an airless
  world the usual curve applies (life support fails → morale decays → work stops → Nerans idle),
  and **no Neran is ever removed for it**;
- a colony that drops below its founder count will replace them even while starving or without
  atmosphere. That exemption is deliberate: a colony with nobody left has nothing that can build the
  farm or the oxygen generator that would fix the problem, so gating the bootstrap on food and air
  would make such a colony permanently dead rather than merely in trouble. It is bounded by
  `founderColonistCount` and cannot grow a colony past it.

Set `founderColonistCount` to `0` to switch founders off. Autonomous construction then never starts
on its own — the colony waits for you to build the first housing by hand.

## The build loop

Every colony cycle (`colonyTickIntervalTicks`, default 100 ticks) a colony with room for another
site chooses what to build next and where, and starts. The order of choice — your
hand-placed plans, then upgrades, then its own pick — and the rules for a site are on
[Buildings](Buildings.md#what-gets-built-next). Thereafter it clears the site and lays blocks, bottom
layer first, until the structure is finished, then chooses again.

### Several sites at once

A colony keeps one site going for each Neran with the **Builder** trade, never fewer than one and never
more than `maxConcurrentBuilds` (default 3). A colony without Builders builds one thing at a time, as
before.

- Buildings still start in queue order. The next one starts only once **every** building already under
  way has been started (its first block worked), so nothing jumps ahead of a building that has not got
  going, such as Starter Works or a mod building still waiting for its materials.
- At most one new building starts per colony cycle.
- The Builders, and the adults with no trade of their own, are spread over the sites in turn. Each site
  has its own building credit and its own Builders-on-site bonus.
- Each site keeps the same street as a finished building: no other building, plot, path or work site is
  placed on it or within two blocks of it.
- What stands and what is under way count together against a blueprint's `max`, against
  `maxAutoStructures`, and against the one-of-each limit of a wonder. One building is upgraded at one site
  at a time, and only one new house is built at a time.
- The needs list asks for what all the sites still need, together. The beacon and the companion app show
  the oldest site; `/nerocolonies colony info` shows how many are under way.

### How fast it builds

```text
blocks per cycle = constructionBlocksPerCycle          (default 2)
                 × the growth multiplier               (1.0 for a new colony, towards 3.0 for a large one)
                 × (1 + 0.5 for each Builder on site)   (at most four Builders count)
                 × 1.0 if supplied, constructionUnsuppliedFactor if not   (default 0.25)
```

- The **growth multiplier** follows the colony's population and structure count — see
  [Progression](Progression.md#the-growth-curve).
- A **Builder on site** is a Neran with the Builder trade standing within 8 blocks of the spot in
  front of the building. Four of them triple the rate.
- Fractions carry over from one cycle to the next, so an unsupplied new colony still places a block
  every other cycle rather than none.
- Clearing a natural block out of the way costs the same as placing one.
- Water and lava in and around the site are taken away first, a few cells a cycle, at no cost to the
  build (see [Buildings](Buildings.md#water-and-lava)).

Deliberately slow at first. A colony growing visibly over minutes reads as a colony; one that snaps
into existence reads as a command block.

### Who lays the blocks

The Nerans do. Every Builder, and every adult without a trade of its own (the two founders, before
the colony has any workplaces), walks to the site and lays the building by hand, one block per
stroke, about one stroke a second each. The colony banks building credit at the rate below and the
Nerans on site spend it, so more hands do not build faster than the rate allows, but Builders on
site raise the rate. When nobody is working the site (its area is unloaded, or the colony is quiet)
the colony lays the blocks itself on its cycle, so a colony you are away from still grows.

### Supplied and unsupplied

Every cycle, a build looks for **what it still needs in colony storage**: each material of its
blueprint, less the share the blocks already laid have used. If all of it is there the build is
*supplied* and runs at full rate, and each cycle takes from storage only the share of each material
that cycle's blocks used. The rest stays in storage, where you can see it and take it back out. If it
is not all there, the Nerans fabricate from scrap instead: the same structure, free, at
`constructionUnsuppliedFactor` of the rate.

Taking materials back out of storage part way through makes the build short again: the needs list
asks for them again and the build drops to the scrap rate, or pauses if it is a Starter Work.
(Builds started before 0.8 paid for all their materials up front and keep running at full rate.)

From the Settled stage on, nothing is ever *blocked* on materials. A colony left entirely alone still
grows, just slowly — a colony that stops dead waiting for iron is a colony you have to babysit.

**The Starter Works are the exception.** While a colony is Founding, its four Starter Works are not
fabricated from scrap: they wait for your materials, and before that for a **Storage Crate** (or
Colony Depot) in the claim to keep them in. See [Progression](Progression.md#the-starter-works).
`SPEED` modules in the beacon make every build faster.

The check runs every cycle, not only when the build starts, so **putting materials into colony
storage part way through speeds up the build already under way**.

> Materials go into **colony storage**, which you reach through a Storage Crate or Colony Depot
> inside the claim, through a Needs Board, or through any pipe or hopper inserting into the beacon.
> See [Colony storage](#colony-storage). They do **not** go
> in the beacon's six supply slots — those are the food intake and refuse anything that is not food.

A blueprint with no materials list always builds at full speed.

### When it stops

Construction pauses (never cancels, never demolishes) when:

- `constructionEnabled` is `false`;
- morale has fallen below `moraleWorkStopThreshold` and work has stopped;
- life support is `FAILED`;
- `constructionRequiresColonist` is set (the default) and the colony's roster is empty;
- the colony is Founding and has no Storage Crate or Colony Depot in its claim;
- the colony is Founding and the current Starter Work is not supplied (including when its
  materials were taken back out of storage);
- for the colony's own picks only: it has reached its structure cap, or nothing is eligible, or no
  site fits.

The beacon's Colony tab names the reason. The lines are listed on
[Progression](Progression.md#colony-tab-why-nothing-is-being-built).

**Nothing NeroColonies built is ever demolished automatically.** A half-built structure whose
blueprint was removed from the datapack, or reshaped by a reload, is abandoned in place, not torn
down.

### The builder

While something is being built, every Neran with the **Builder** trade is sent to the spot in front
of the site. If the colony has no Builders, one adult with nothing else to do stands there instead,
so you can still see where the colony is working.

**Nobody is ever built into a wall.** A block is never placed into a cell where any living thing is
standing: Nerans in the way are moved to the spot in front of the site, and anyone else — a player,
an animal — is simply waited for. Arrivals never appear inside the structure being built.

Block placement is colony-cycle logic and does not wait for anybody to arrive.
`constructionRequiresColonist` asks whether the colony *has* anybody, never whether anybody reached
the site, so a Neran that cannot find a path cannot stall a colony's growth. Builders who do arrive
make it faster; that is all.

### While nobody is there

Offline [catch-up](Colony-Basics.md#while-nobody-is-there-the-offline-catch-up) advances a colony's
**fabrication credit and places no blocks at all**. Laying a backlog's worth of blocks on the tick a
chunk loads would be a visible stutter and a lighting-update storm at exactly the worst moment.

The credit is capped at four cycles' worth, so a returning player sees the build resume briskly for a
few cycles and then settle to the normal rate. A colony never *starts* a new structure while nobody
is there, and an unsupplied Starter Work gains nothing.

## The needs list

A colony keeps a list of what it is short of. The list is never stored: it is worked out afresh each
time anyone looks, from these things.

| Source | What appears |
| --- | --- |
| **Construction** | The unpaid materials of the building under way — or, while Founding with nothing started, of the next Starter Work. Since 2.0.0 also the materials the first [planned building](Buildings.md) waits for before it starts |
| **Food** | The shortfall when the food stock plus the food in colony storage is below ten cycles of what the colony eats |
| **Tools** | One line per kind of tool that tradespeople are missing and colony storage cannot cover |
| **Repairs** | Materials for damaged blocks of finished buildings that colony storage cannot cover (since 1.0.0, see [Repairs](Repairs.md)). Never a morale effect |
| **Machines** | Inputs and fuel a [tended machine](Machine-Tending.md) wants while colony storage is at or below the line's reserve (since 1.0.0). Never a morale effect |
| **Crops** | The `keep` of each [colony crop](Colony-Crops.md) the colony's fields may grow while storage holds none of their seeds and none is growing (since 1.0.0). Never a morale effect |
| **Mine** | Supports, lights, stone or a deep pickaxe the [Deep Mine](Deep-Mine.md) waits for (since 2.0.0). Never a morale effect |
| **Orders** | Parts of an [order](Colony-Orders.md) that the colony lacks and cannot make (since 2.0.0). Never a morale effect |

A need you have prioritised comes first; after that, Starter Works materials, other construction
materials, food, tools, repairs, machines, crops, the mine, then parts for [orders](Colony-Orders.md).

### Two estimates

Every line says how much the colony has against how much it wants, and how long it will take.

- **Alone** is how long the colony's own tradespeople will take to gather the rest at their present
  rate. If no trade gathers that item the line reads `needs your help` instead. Planks, doors and
  lanterns are in that group: Foresters bring in logs, not planks.
- **With help** is no time at all. Hand it over and the need is met.

The beacon's Needs tab adds an estimate for the whole building: `Build: alone ~40 min, helped
~6 min`, or `Build: needs your help, then ~6 min` for a Starter Work. "Alone" is the quicker of
gathering everything and then building at full speed, or fabricating from scrap. The estimates do not
count Builders on site, so a staffed site finishes sooner than it says.

### Where to see it

- **The beacon's Needs tab** shows the next milestone, the whole needs list (up to eight lines, each
  with how much the colony has, how much it wants and an estimate), and the build estimate. Hover a
  line to read it in full if its name was shortened.
- **While you play**: press **Show colony needs** on the Needs tab and the top six needs stay in a
  small panel in the top-left corner of the screen, refreshed every two seconds. Press **Hide colony
  needs** to close it. It is for one colony at a time and only for its members. It stays on when you
  leave and come back: your game remembers which colonies you had it on for (their ids only, in
  `config/nerocolonies-needs-overlay.txt` on your own computer) and switches it back on when you rejoin.
  It switches off for good when you hide it or stop being a member. Other Nero mods' on-screen
  notifications stack below the panel instead of covering it.
- **A Needs Board** (`nerocolonies:needs_board`) prints the list in chat when a member uses it
  empty-handed, up to eight lines.
- **A companion app** — see [Link module](Link-Module.md).

The Needs Board is crafted from three paper, four wooden slabs and an iron ingot. The colony also
builds one for itself in its Needs Board Pavilion.

### Colony storage

A colony keeps its goods in **Storage Crates** and **Colony Depots** inside its claim (or an
outpost's). Every crate and depot opens onto the same shared stock, so it does not matter which one
you use; what each adds is room:

| Block | Storage it adds |
|---|---|
| Storage Crate | 27 slots |
| Colony Depot | 27 slots |
| `CAPACITY` module in the beacon | 9 slots (only while the colony has a crate or depot) |

There is no fixed total: every crate or depot you place adds its slots, so a colony with 40 crates has
1,080 slots. (The only ceiling is 32,400 slots, 1,200 crates' worth, which is what the storage screen
can count.) A crate or depot opens like a chest, on its own slots: three rows of
nine, titled `Storage Crate 2 (this one)`. The arrows in the title bar look
into the colony's other crates and depots, then the room its capacity modules add (`Beacon
modules`), then anything left in slots that are no longer unlocked (`Over capacity`, which you can
take from but not put into). Click the `2 / 6` between the arrows to go back to the box you opened.
Every box shows part of the same shared stock, in the order the colony found them, so a crate's
slots can change when an earlier crate is broken and the goods are repacked. Under the slots a bar shows how full storage is
(`48 / 108 slots used`); it turns amber at 90% and red when full, and hovering it shows how many
slots are unlocked. A colony with no crate or depot has **no storage**: its first need is a crate,
it cannot be handed materials, and its Starter Works wait. Colonies that grow on their own build
depots into some of their buildings (the Depot Shed and Hauler's Depot), which count too.

Breaking a crate or depot moves the goods into the colony's other crates and depots; only what no
longer fits drops where the broken block stood. Breaking the last one drops everything. Removing a
`CAPACITY` module drops nothing: goods past the new limit stay where they are and can still be taken
out.

The Storage Crate is crafted from a chest, two barrels and two iron ingots.

### Linked crates

![A colony's own storage and work blocks, where a linked crate would stand](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/gallery/nerocolonies_gallery_09_colony_blocks.png)

With [NeroStorage](https://github.com/Neroland/nerostorage) installed, a Freight Crate of any tier that **touches** a
Storage Crate or Colony Depot (on any side, inside the claim or an outpost's) is linked to the colony. The colony
counts what is in it for everything it pays for or eats, exactly like its own storage.

- It empties its own storage first and turns to linked crates only for what is missing.
- It never puts anything into a linked crate, and a linked crate does not add slots to colony storage. The colony
  still needs a Storage Crate or Colony Depot of its own.
- A crate that touches no box stays yours: the colony neither sees nor uses it.
- To keep a touching crate out, close the side that faces the box to output with Neroland Core's Configurator.
- Only crates in loaded chunks count, up to 64 for each colony. A crate you place or move is noticed within a few
  seconds. `/nerocolonies colony info` shows how many are linked.

Pack makers can add other container blocks to the block tag `nerocolonies:linked_crates`, and a server can switch
linking off with [`linkedCrates`](Config.md#linked-crates).

### Contributing

Every need is paid from **colony storage**, and there are three ways to put something there. Any
member of the colony may use them. All three need a Storage Crate or Colony Depot in the claim.

- **At the beacon: the `Give needed items` button.** It sits above your inventory on every tab of the
  beacon's screen. Carry the items to the beacon, open it and press the button: the colony takes
  everything in your hotbar and inventory that the needs list wants, and no more of each thing than it
  is short of. The button lights up only when you are carrying something on the list, and on the
  Needs tab (the tab the beacon opens on) each need you can pay towards gets a green pip. What you
  give goes into the colony's crates, where you can take it back out if you need it.
- **A Needs Board.** Use it while holding something on the list. The colony takes as much of the
  stack as it still needs and thanks you; if it does not need the item it says so and takes nothing.
- **A Storage Crate or Colony Depot.** Open it and put the items in. It is a door onto colony
  storage itself, so it takes anything, needed or not. Hoppers and pipes into a crate, a depot or the
  beacon work too.

Neither the button nor the board stores anything itself, and neither takes more than is wanted.
Food they take goes into colony storage, which the colony eats from. If colony
storage is full the colony takes what fits and says so; another Storage Crate, or a `CAPACITY`
module in the beacon, makes it bigger.

### Prioritising a need

The owner or a Chief can put one need first. The trades that gather it then work **half as fast
again** until the priority is cleared or moved.

- At the beacon: click the need on the Needs tab; click it again to clear it.
- By command: `/nerocolonies colony need prioritise <colony> <item>`, or with no item to clear it.
- From a companion app: the `prioritise_need` action.

At the beacon any line can be clicked, including one that stands for a tag — any logs, any planks,
food. Prioritising a tag speeds up every trade that gathers something in it. The command and the
companion app take a single item, such as `minecraft:oak_log`, whether or not it is on the list
today. There is one priority per colony: setting a new one replaces the old.

## Watching it happen

The beacon's **Colony** tab has a **Construction** section. Its heading shows how many structures
the colony has built (`3 built`), and under it:

- `Building Habitat Pod`, a percentage and a progress bar — supplied, running at full rate;
- `Fabricating Habitat Pod`, a percentage, an amber progress bar and a note that there are no
  materials — unsupplied, running at `constructionUnsuppliedFactor`. Put the materials in colony
  storage;
- when nothing is being built, the reason, in full.

A completed structure also:

- publishes Core's `nerocolonies:structures` threshold crossing, scoped to the **colony id** and
  carrying the new total, so a quest objective in another mod can key off "this colony has built its
  third structure" with no coupling to this one;
- pushes a `construction` event to companion sessions ([Link module](Link-Module.md));
- triggers an immediate housing rescan, so a finished home raises capacity within seconds rather
  than at the next scheduled sweep;
- may advance the colony's stage on the same cycle.

## Blueprints

Every building is plain datapack JSON at
`data/<namespace>/nerocolonies/blueprints/<path>.json`. The format, its limits and how bad content is
handled are on [Content format](Content-Format.md#blueprints). The buildings that ship with the mod
are listed on [Buildings](Buildings.md#shipped-buildings).

The stations and machines a colony builds for itself still need **power and inputs** from you. A
colony can put up a refinery; it cannot run a cable to it.

## Configuration

| Key | Default | Effect |
| --- | --- | --- |
| `founderColonistCount` | 2 | Nerans that arrive with a new beacon. `0` disables the bootstrap |
| `constructionEnabled` | true | Master switch |
| `constructionBlocksPerCycle` | 2 | Blocks placed per colony cycle before the multipliers |
| `constructionUnsuppliedFactor` | 0.25 | Rate multiplier without materials. `0` means an unsupplied colony never builds |
| `constructionRequiresColonist` | true | Whether an empty roster stops building |
| `growthMaxBuildMultiplier` | 3.0 | Ceiling of the growth multiplier |
| `maxAutoStructures` | 12 | Structures a Settled colony builds unprompted; multiplied at later stages |
| `buildHeightAbove` | 32 | Blocks above the beacon a colony may build |
| `buildHeightBelow` | 32 | Blocks below the beacon a colony may build |
| `fluidClearingEnabled` | true | Whether water and lava are taken away from sites and finished buildings |

See [Config](Config.md) for the full table.

## Privacy

Nothing on this page involves player data. A build record is keyed by a **colony id** — a place, not
a person — and holds blueprint ids, block positions and counters. A hand-placed plan does not record
who placed it. The threshold channel is colony-scoped by contract; the companion event names no
player. See [Data storage](Data-Storage.md).

## See also

- [Buildings](Buildings.md) — what is built, where, the Colony Planner and every shipped building
- [Progression](Progression.md) — stages, the Starter Works and the growth curve
- [Nerans and professions](Nerans-and-Professions.md) — the Builder trade, and what trades gather
- [Colony basics](Colony-Basics.md) — founding, housing, population, the colony cycle
- [Content format](Content-Format.md) — the blueprint schema
- [Config](Config.md) — every key named here
- [Link module](Link-Module.md) — what a companion app sees
