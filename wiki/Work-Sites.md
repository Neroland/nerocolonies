# Work sites

A Miner's quarry and a Farmer's field belong to the **building** they work at, not to one Neran. Everyone
who works at that building shares the same site, the site grows as the building is upgraded, and the
colony keeps the ground around it free so that it has room to grow. A finished site is fenced and lit by
its own workers.

## What a site is

| Kind | Who works it | Level 1 | Level 2 | Level 3 | Reserve |
| --- | --- | --- | --- | --- | --- |
| Quarry | Miners | 5 x 5 | 7 x 7 | 9 x 9 | 11 x 11 |
| Field | Farmers | 9 x 9 | 11 x 11 | 13 x 13 | 15 x 15 |

A quarry is always 16 blocks deep, whatever its size.

- The **level** in use is the owning building's level (see [Buildings](Buildings.md#upgrades)). A
  building without upgrade tiers counts as level 1.
- The **reserve** is the ground the colony sets aside for the site: room for the level-3 size plus a
  one-block rim for the fence. The area in use sits in the middle of the reserve, so the site widens
  evenly on every side as it grows.
- A site never shrinks. If its building is downgraded or rebuilt at a lower level, the site stays the
  size it is.

## Where a site goes

A site is found the first time a worker needs one, nearest the building first, within about 16 blocks
of the building's ground. Its whole reserve must be:

- inside the colony's claim, on ground in chunks that are already loaded (nothing is loaded for a
  site);
- at least two blocks clear of the building's own ground (its plot, if it has one), of every other
  building and building plot, of the site under construction, and of every other work site's reserve.

Quarries and fields also keep their old rules for the spot itself: a quarry needs mostly quarryable
ground (tag `nerocolonies:quarryable`) with no water or lava on top, and a field needs mostly ground that
can be tilled with open air above it.

If a full reserve fits nowhere, the colony settles for a **small reserve**: the level-1 size plus its
rim. A site on a small reserve works at level 1 for good. If nothing fits at all, the worker carries on
without a site and the colony looks again a minute later.

## What keeps off a site

Once a site is recorded, its whole reserve is treated like a building's ground:

- the colony does not choose a new building or a building plot on it, or within two blocks of it;
- a building placed by hand in the [Colony Planner](Buildings.md#the-colony-planner) cannot go on it;
- [paths](Paths.md) are routed round it, and path cells already queued on it are dropped.

A site is not counted as a built-up area: walking and land rules treat its ground as open ground.

## Working a site

- **Quarries.** Every Miner at the building digs the same pit from the same place in the dig order, so
  two Miners never dig the same block twice. The pit is dug a layer at a time from the top, with a
  spiral stair down from its north-west corner. When the building grows, the pit widens and the Miners
  start again from the top of the wider order; blocks already dug are passed over. A pit dug out at
  the biggest size its reserve allows is marked **exhausted** and is left alone.
- **Fields.** Every Farmer at the building tends the same field: harvesting, sowing and tilling it, with
  one water source in the middle. On a level 2 or level 3 field the outer rows may lie beyond that
  water's reach; they still grow, only more slowly.

Everything a site produces goes to colony storage, exactly as before. Nerans are never paid twice for
the same work.

## Fences and lights

When a site's workers find nothing to dig, harvest, sow or till, they fence and light it, one block per
visit:

- a fence in the colony style's look (spruce fence for the default look) all the way round the area in
  use;
- one **gap** left open as the way in, because Nerans cannot open fence gates. For a field the gap is
  in the middle of the side facing the building; for a quarry it is beside the top step of the stair,
  on the side nearer the building, so a Miner can always get in and out;
- a light on each of the four corner posts: a lantern when storage has one, otherwise a torch.

Every block placed takes one item from colony storage. With none in store, that post or light waits.
Fencing follows the land rules: only inside the claim, only into air or clearable plants (which go to
storage first), never in a cell where somebody is standing, and never replacing anything else. When a
site grows, its old fence and lights go back to storage and the wider ring is laid in their place.
Fencing never counts as productive work.

## When the building goes

A site is dropped once the building it belongs to no longer stands. The ground stays as it is: the pit,
the field and any fence are left in the world.

## Configuration

| Key | Default | What it does |
| --- | --- | --- |
| `workSitesEnabled` | `true` | Shared, building-owned sites. `false` sends Miners and Farmers back to their old one-worker sites; recorded sites stay recorded. |
| `workSiteDressing` | `true` | Whether workers fence and light their sites. |

See [Configuration](Config.md#work-sites).

## The gallery

The gallery's sandbox colony keeps its old fixed quarry and field. It records no work sites.

## Storage and privacy

Work sites are saved in the `nerocolonies:work_sites` store, keyed by colony id. Nothing in it is about a
player: every position is ground inside the colony's own claim. See
[Data storage](Data-Storage.md#7-the-work-site-store--nerocolonieswork_sites).

## See also

- [Nerans and professions](Nerans-and-Professions.md) — what Miners and Farmers do.
- [Buildings](Buildings.md) — levels, plots and where a colony builds.
- [Paths](Paths.md) — the walking routes, which go round the sites.
