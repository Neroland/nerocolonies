# NeroColonies Wiki

NeroColonies supports Minecraft 1.20 through 1.20.6, 1.21.1, 1.21.3, 1.21.4, 1.21.5, 1.21.8, 1.21.10, 1.21.11, 26.1, 26.1.1, 26.1.2, 26.2, 26.3, 26.4 and 26.4.1. Fabric has every version, Forge every version but 1.20.5 (Forge has not released it), and NeoForge 1.20.2 and later. NeoForge 1.20.1 uses the Forge 1.20.1 jar. These builds require matching Neroland Core 1.39.0 or newer (below 2.0).


Player- and contributor-facing documentation for **NeroColonies**, the settlement layer of the
Neroland sci-fi Minecraft mod ecosystem. Built on **Neroland Core**.

NeroColonies turns a place into a colony. You plant a **colony beacon**, it claims the ground
around it, and everything after that is the colony's rather than any one block's: one shared store
of goods, one population of **Nerans**, one morale figure, one research tree, one export buffer. Job
stations do not run their own recipes — the colony's own cycle drives them, on one budget, so twenty
stations stay a design choice rather than a server problem.

**The colony grows through five stages.** Two founders arrive with the beacon. You supply the
materials for the four Starter Works — a lodge, a farm, a lumber yard and a mine head — and from then
on the colony chooses its own buildings, clears its own ground and hands out trades to the people
who arrive. Your lever is supply, not command: leave a Settled colony alone and it still builds,
slowly, from scrap; bring the materials and the same structure goes up four times faster. When you
do want a say, the Colony Planner lets you put a building exactly where you want it.

**Nerans have a day.** They work a trade, eat at midday, gather in the evening and sleep at home.
Farmers keep fields, Foresters fell and replant trees, Miners dig quarries, Guards patrol, and a
colony nobody is watching still gets its share of each trade's goods.

**A colony has roles.** Its owner can promote Chiefs, admit Allies and mark Enemies. Guards and
guardian animals fight hostile mobs and, if the server allows it, marked Enemies — and nobody else.

The failure curve is deliberately gentle and it always stops short of destruction. Life support
that fails decays morale; morale that collapses stops work and leaves Nerans idle; an unpowered job
station is slow rather than stopped. **No Neran is ever removed as a punishment and nothing a colony
produced is ever silently voided.** A colony that has gone wrong is a problem to solve.

Minecraft 1.20.5 on NeoForge requires loader 20.5.21-beta.

## Contents

### Playing

- [Colony basics](Colony-Basics.md) — founding, claims and spacing, dissolving, housing and the
  housing sweep, population, morale, feeding, and what happens to a colony while nobody is there.
- [Progression](Progression.md) — the five stages, the Starter Works, the growth curve, births and
  children, and what to check when a colony has stopped growing.
- [Nerans and professions](Nerans-and-Professions.md) — the Neran's day, status symbols, names,
  doors and stuck recovery, and the thirty trades.
- [Buildings](Buildings.md) — how a colony chooses and places buildings, the Colony Planner,
  upgrades, land clearing, and a reference table of every shipped building.
- [Colony styles](Colony-Styles.md) — choosing how a colony's buildings look, and making your own
  style from a structure block save.
- [Construction](Construction.md) — founders, the build loop, supplied versus fabricated builds, and
  the needs list.
- [Paths](Paths.md) — the walking routes a colony plans from its buildings to the beacon, the
  trodden and paved grades, and the Nerans' speed on them.
- [Work sites](Work-Sites.md) — the quarries and fields that belong to a building, how they grow with
  it, the ground kept clear for them, and their fences and lights.
- [Streets and trams](Streets-and-Trams.md): busy paths that become streets, drawing your own, bridges and steps,
  handcarts, and the tram you can ride.
- [Walls, gates and the alarm bell](Walls-and-Bell.md): a wall around your colony in wood, stone or alloy, gates that
  shut at night, and a bell that calls Nerans indoors and Guards to the wall.
- [Repairs](Repairs.md) — how a colony notices damage to its buildings, paths and work-site rings,
  and how its Builders and Masons put it right from storage.
- [Roles and defence](Roles-and-Defence.md) — Owner, Chief, Ally and Enemy, who may do what, guards
  and guardian animals, and the retribution rule.
- [Gratitude cache](Gratitude-Cache.md) — the colony's gifts to its owner.
- [Life support](Life-Support.md) — the Colony Oxygen Generator, Core's gas system, the
  OK → DEGRADED → FAILED state machine, and exactly what a dimension being airless means with and
  without a planet mod installed.
- [Jobs & research](Jobs-and-Research.md) — job stations, the throughput formula, job slots, the
  job board, the research station and the research node graph.
- [Exports & outposts](Exports-and-Outposts.md) — the export buffer as a plain item capability,
  selling for credits, the export tables, and planetary outposts.
- [Trade lanes](Trade-Lanes.md) — sister colonies, the Trade Dock, standing orders, prices, and the
  caravans, trains, ships and rockets that carry the goods.
- [Colony orders](Colony-Orders.md): the Order Board and the Pickup Counter, making things once or keeping
  them in stock, what each building makes, and the making file for mod and pack authors.
- [Expeditions](Expeditions.md) — sending Nerans out to forage, prospect and survey, what it takes and
  what they find.
- [Planetary colonies](Planetary-Colonies.md) — the six colony types a colony founded on a planet
  takes, their buildings, jobs and research, terraforming inside a claim, and the `colony_types`
  datapack filter.
- [Mod buildings](Mod-Buildings.md) — buildings other mods add to a colony, why they are always
  supplied, and what a colony forgets when such a mod is removed.
- [Wonders](Wonders.md) — great buildings raised in phases, the terraform effect that spreads from
  them, and the wonder file format.
- [Machine tending](Machine-Tending.md) — machines inside mod buildings that a colony keeps fed, the
  Engineer, the fallback on the colony cycle, and the tending file format.
- [Building jobs](Building-Jobs.md): concerts, tournaments, charts, relic trips and the other real jobs that
  buildings of other mods give your Nerans, and the duty file format.
- [Your own buildings](Your-Own-Buildings.md): the Design Book: build a house once, and the colony can build, upgrade
  and repair it, and how to share a design.
- [The Deep Mine](Deep-Mine.md): a shaft with a lift under the Mine Head, levels with tunnels, the ores to look for, caves
  and crystal pockets, and the ore file format.
- [School and master crafters](School-and-Masters.md): lessons, talents, apprentices, and masters who sign what they make.
- [Visitors and the Inn](Visitors-and-the-Inn.md): guests, fame, what they leave behind, and letting somebody move in.
- [The colony tour](Colony-Tour.md): a Neran shows you around and tells you what needs attention, and the tour file format.
- [Your own machines](Your-Own-Machines.md) — the Machine Tag: let the colony fill, fuel and empty machines
  you built yourself, and the preset file format.
- [Colony power](Colony-Power.md) — power houses that share energy with a colony's other buildings and
  its oxygen generators, and the `power` field of a tending file.
- [Colony crops](Colony-Crops.md) — crops another mod's buildings teach a colony's Farmers to grow in
  the outer ring of their fields, and the crops file format.
- [Export sales](Export-Sales.md) — buildings another mod adds that sell a colony's export buffer on
  their own, through the beacon's own sale, and the export sales file format.
- [Building morale](Building-Morale.md) — buildings another mod adds that raise a colony's morale, the
  best one counting and never a sum, and the building morale file format.

### Running a server

- [Commands](Commands.md) — the `/nerocolonies` command tree.
- [Admin guide](Admin-Guide.md) — the operator's view: performance levers, broken datapacks, the
  retention sweep.
- [Config](Config.md) — every configuration key, its default, its range and what it does.
- [Gallery](Gallery.md) — a creative-mode showcase of every building and trade.
- [Demo World](Demo-World.md) — a ready-built colony in Neroland Core's Nero Mods Demo world.
- [Data storage](Data-Storage.md) — what NeroColonies persists, erasure, retention and export, in
  practical terms.
- [Telemetry](Telemetry.md) — opt-out crash reporting: what it sends, what it never sends, and how
  to switch it off.

### Extending

- [Content format](Content-Format.md) — the datapack JSON schemas for jobs, research, housing,
  exports, blueprints and professions, with worked examples, and what happens to bad content.
- [Colony styles](Colony-Styles.md#making-a-style-step-by-step) — a tutorial for building-style
  packs.
- [Mod buildings](Mod-Buildings.md#where-the-files-go) — shipping colony buildings from another mod:
  the purity rule and the offline check.
- [Wonders](Wonders.md#the-wonder-file) — shipping a wonder: its phases, its effect and the rules.
- [Link module](Link-Module.md) — what a Neroland companion app can see and do.
- [Maps](Maps.md) — your colonies' borders, buildings, outposts, laid paths and trade lanes on a map, the beacon card
  and enemy alerts.
- [NeroQuests integration](NeroQuests-Integration.md) — the Colony Chronicle quest chapter, the
  record gates and threshold channels behind it, and the two rewards a quest can send to a colony.
- [Create compatibility](Create-Compatibility.md) — the optional contraption tag that keeps
  position-bound colony blocks out of Create contraptions.

## Requirements

- **Neroland Core** — required, and the only hard dependency. NeroColonies uses Core's registration
  seam, machine base and side config, config framework, energy and gas systems, upgrade modules,
  currency API, freight API, progression gates, threshold event bus, space dimension tags,
  entity registration seam and data-erasure hook.
- **Everything else is optional.** With no planet mod installed every dimension is breathable, so
  life support machinery builds and runs but has nothing to hold back; with no economy mod installed
  exports still accumulate but cannot be sold; with NeroQuests installed the Colony Chronicle
  chapter appears in the quest book. NeroColonies never *requires* a progression gate to be open,
  and it hard-depends on no third-party mod.

## Privacy

A colony record holds its owner's Minecraft game UUID and the UUIDs on its access list, and a
separate store holds the UUIDs on its Chief and Enemy lists. They are kept only while the colony
exists, and one erasure request removes a player from all of them. Commands answer with counts and
the public query surface answers boolean questions ("is this claimed?", "may this player build
here?"); neither returns an identity. The one place member names are shown is the beacon's Roles
tab, to somebody who may manage that colony's members. An optional access log is **off by default**.
Research is colony-local, not personal. See [Data storage](Data-Storage.md) for the practical
version and [`PRIVACY.md`](https://github.com/Neroland/nerocolonies/blob/main/PRIVACY.md) for the formal statement. Crash reporting is opt-out,
PII-free and covers this mod's own crashes only ([Telemetry](Telemetry.md)).

## See also

- [Changelog](https://github.com/Neroland/nerocolonies/blob/main/CHANGELOG.md)
