# Mod buildings

Since 1.0.0 another mod can add buildings to NeroColonies' colonies. It ships them as ordinary
[blueprints](Content-Format.md#blueprints) in its own namespace, and a colony builds them like any other
building, with a few extra rules that keep a colony safe when that mod is later removed.

This page is for players who see a building from another mod in their colony, for server owners who
add or remove such mods, and for mod and pack authors who want to write one.

## Where the files go

A mod puts its blueprints in its own resources:

```text
data/<modid>/nerocolonies/blueprints/<name>.json
```

The format is exactly the blueprint format in [Content format](Content-Format.md#blueprints). There is
no extra field to mark a mod building.

## What counts as a mod building

A blueprint is a mod building when its namespace (the `<modid>` folder):

- is not `nerocolonies`,
- is not `minecraft`, and
- belongs to a mod that is loaded.

A file in the `nerocolonies` namespace is a plain datapack override of a shipped blueprint and is not a
mod building. A mod building therefore cannot replace one of NeroColonies' own buildings; it can only
add new ones.

## The purity rule

A mod building has to stand up from its own mod, Neroland Core and NeroColonies alone, so that
removing the mod leaves nothing a colony cannot explain. A mod building:

| Rule | Detail |
| --- | --- |
| Places only its own blocks, Neroland Core's blocks, NeroColonies' blocks and air | Air, cave air and void air are allowed. Vanilla blocks and other mods' blocks are refused |
| Names only its own, Neroland Core's or NeroColonies' items as materials | — |
| Uses only tags in its own namespace, `nerolandcore` or `neroland` | `c:` tags and vanilla tags are refused: they can match blocks from any mod |
| Lists at least one material | A building with no materials would be built for nothing |
| Is not a Starter Works | No blueprint with `"stage": "founding"`: a colony never needs another mod to start |
| Upgrades only within its own namespace | `upgrade_to` must name a blueprint of the same mod |

A blueprint that breaks any rule is **dropped** at load time with the reason in the log, like any other
[bad content](Content-Format.md#bad-content-is-never-fatal). The rest of the mod's blueprints still
load.

NeroColonies' own blocks are allowed because a building's function comes from them: a
building houses Nerans only through habitat blocks (Habitat Pod, Module or Block) and gives work only
through the work stations (Farm, Hydroponics, Refinery, Fabricator). They are always there when a mod
building loads, since NeroColonies is what loads it.

Two more things follow from the rule:

- A [colony style](Colony-Styles.md) from another namespace never restyles a mod building, and a
  style's block swaps skip mod buildings. A style in the mod's own namespace may.
- A blueprint made from a structure file has its blocks checked in game, once the structure has loaded.

## How a colony builds one

- **Supplied, never scrap.** A colony never builds a mod building from scrap or substitutes. Every
  block comes from the materials you put in storage, and the building's materials are used block by
  block as for any [supplied build](Construction.md).
- **Only with the whole bill in storage.** The colony does not start a mod building until every
  material on its bill is in storage at once. Until then it is invisible to the colony's own choice and
  does not appear on the needs list.
- **Never in the way.** A mod building is never a stage requirement and never holds up the queue. A mod
  building you placed by hand with the Colony Planner keeps its place while it waits for its bill, and
  the plans behind it go first.
- If materials are taken out of storage after a mod building has started, it pauses and waits for them,
  like any supplied build.

A mod building can also make things for a colony's orders. A
[making file](Colony-Orders.md#the-making-file) lists what, and opens places for the trade that does it.

Once finished, a mod building is an ordinary building: it opens its trades, counts towards the
colony's structure cap and is [repaired](Repairs.md) from storage.

## When the mod is removed

When a mod that shipped buildings is removed, its blueprints go with it. On the first colony cycle
after the server starts, and after every `/reload`, each colony checks its buildings against the
loaded blueprints and forgets every building whose blueprint is gone:

- the building record and its plot,
- a build or upgrade under way,
- hand-placed plans for it,
- its [work sites](Work-Sites.md), its [path](Paths.md) routes and the colony's repair queue.

What happens to the rest:

- **Nerans are never removed.** A Neran whose trade came from a forgotten building loses that trade at
  the next trade assignment and looks for another.
- **Housing is recounted** by the next housing sweep.
- **Blocks in the world are never touched.** Minecraft itself removes the removed mod's blocks as their
  chunks load; whatever is left, usually the Neroland Core shell, stays as a ruin you can clear by hand.
- Members online are told once, by blueprint id, and the server log says the same. Nothing about a
  player is logged.

A building whose upgrade levels are gone but whose own level still resolves is kept and simply stops
upgrading.

## Levels from another mod

The upgrade rule above is about mod buildings. A NeroColonies building may itself name a mod building
as its next level: the twelve [planetary buildings](Planetary-Colonies.md) are level I of
chains whose levels II and III Nerospace ships. Without that mod the next level simply does not exist:
the building has no upgrade, its plot covers only its own footprint, and the load notes it quietly
instead of warning on every reload. With it, the plot is reserved for the largest level that loads, as
for any chain. NeroColonies' own buildings are never forgotten this way, and a content load that failed
forgets nothing.

A colony is checked only when it runs a cycle, which needs its beacon loaded. A datapack that shipped
buildings under its own namespace and is then disabled is treated like a removed mod.

## Checking blueprints before you ship

From a checkout of NeroColonies:

```text
python3 tools/check_blueprints.py --mod <modid> <dir>
```

`<dir>` is the folder holding the mod's blueprint JSON. The script checks the purity rule (NeroColonies
blocks and items included), the starter and upgrade rules, the stage and the palette keys, prints one
line per problem and exits with a non-zero code on any.

Mod authors with NeroColonies on the test classpath can call `ModBuildingValidator.validateDirectory`
from a unit test for the same check in Java; it also parses each file with the real blueprint codec
and refuses a layout that places no blocks.

## In the gallery

The [gallery](Gallery.md) puts every mod building in a district of its own, after the ordinary avenues,
grouped by mod. Each one's label says which mod it comes from.

## Wonders

A mod can also chain its buildings into a [wonder](Wonders.md): a great building raised in phases,
each phase an ordinary mod building that upgrades to the next. Every phase keeps the rules on this
page. `check_blueprints.py --mod` checks the mod's `wonders` folder as well.

## Tended machines

A mod building can hold the mod's own machines, and a tending file tells a colony how to keep them fed:
what goes in, what fuel they burn and what comes out. The colony's Engineer does the carrying, and the
colony cycle does it directly when no Engineer is at work. See [Machine tending](Machine-Tending.md).
`check_blueprints.py --mod` checks the mod's `tending` folder as well. A tending file can
also mark blocks as power sources, so a power house shares energy with the colony's other buildings: see
[Colony power](Colony-Power.md).

## Colony crops

A crops file (since 1.0.0) names some of a mod's buildings and the mod's own crops. While a colony has
one of those buildings finished, its Farmers sow those crops in the outer ring of their fields from the
seeds in colony storage. See [Colony crops](Colony-Crops.md). `check_blueprints.py --mod` checks the mod's
`crops` folder as well.

## Export sales

An export sales file (since 1.0.0) names some of a mod's buildings and how many export items each sells
at a time. While a colony has one of those buildings finished, it sells part of its export buffer on its own
every few colony cycles, through the same sale as the beacon's Sell button. See
[Export sales](Export-Sales.md). `check_blueprints.py --mod` checks the mod's `export_sales` folder as well.

## Building morale

A building morale file (since 1.0.0) names some of a mod's buildings and how many morale points each adds.
While a colony has one of those buildings finished, its morale target rises by the best one's bonus, never a
sum, capped by the server. See [Building morale](Building-Morale.md). `check_blueprints.py --mod` checks the
mod's `morale` folder as well.

## Jobs

A duty file (since 2.0.0) gives some of a mod's buildings a real job for Nerans: concerts, charts, relic trips,
deliveries and more. A Neran of the right trade does it, and the colony does it by itself when there is none. See
[Building jobs](Building-Jobs.md#the-duty-file).

## The colony tour

Your buildings are part of the [colony tour](Colony-Tour.md#for-mod-and-pack-authors) (since 2.0.0) without any work, and a player can ask for
a tour of your mod alone. A file under `data/<modid>/nerocolonies/tour/` lets the guide say something of your own at each.

## See also

- [Buildings](Buildings.md) — how a colony chooses and places buildings
- [Content format](Content-Format.md#blueprints) — the blueprint format
- [Wonders](Wonders.md) — buildings raised in phases
- [Machine tending](Machine-Tending.md) — keeping a mod building's machines fed
- [Colony power](Colony-Power.md) — power houses that share energy
- [Colony crops](Colony-Crops.md) — crops a mod building teaches the Farmers
- [Export sales](Export-Sales.md) — mod buildings that sell the export buffer
- [Building morale](Building-Morale.md) — mod buildings that raise a colony's morale
- [Building jobs](Building-Jobs.md): a real job for Nerans in a mod building
- [Construction](Construction.md) — supplied builds and the needs list
- [Gallery](Gallery.md) — the creative showcase
