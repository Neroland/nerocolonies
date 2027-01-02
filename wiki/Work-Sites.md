# Work sites

A Miner's quarry, a Farmer's field and a Beastkeeper's animal pen belong to the **building** they work at,
not to one Neran. Everyone who works at that building shares the same site, the site grows as the building is upgraded, and the
colony keeps the ground around it free so that it has room to grow. A finished site is fenced and lit by
its own workers.

## What a site is

| Kind | Who works it | Level 1 | Level 2 | Level 3 | Reserve |
| --- | --- | --- | --- | --- | --- |
| Quarry | Miners | 5 x 5 | 7 x 7 | 9 x 9 | 11 x 11 |
| Field | Farmers | 9 x 9 | 11 x 11 | 13 x 13 | 15 x 15 |
| Animal pen | Beastkeepers | 7 x 7 | 9 x 9 | 11 x 11 | 13 x 13 |

A shaft quarry goes down `miningDepth` layers (default 24). An open pit (`miningPattern=pit`) is always 16 blocks deep, whatever its size. A pen holds at most **6**, **10** or **14** animals of
each kind at level 1, 2 or 3, young ones included.

- The **level** in use is the owning building's level (see [Buildings](Buildings.md#upgrades)). A
  building without upgrade tiers counts as level 1.
- The **reserve** is the ground the colony sets aside for the site: room for the level-3 size plus a
  one-block rim for the fence. The area in use sits in the middle of the reserve, so the site widens
  evenly on every side as it grows.
- A site never shrinks. If its building is downgraded or rebuilt at a lower level, the site stays the
  size it is.

## Where a site goes

A site is found the first time a worker needs one, nearest the building first, within about 16 blocks
of the building's ground. A worker's workplace is its building's access spot, just outside the
footprint; that spot counts as the building's, so a building without a plot gets its site too. Its whole
reserve must be:

- inside the colony's claim, on ground in chunks that are already loaded (nothing is loaded for a
  site);
- at least two blocks clear of the building's own ground (its plot, if it has one), of every other
  building and building plot, of the site under construction, and of every other work site's reserve.

Quarries and fields also keep their old rules for the spot itself: a quarry needs mostly quarryable
ground (tag `nerocolonies:quarryable`) with no water or lava on top, and a field needs mostly ground that
can be tilled with open air above it. A pen needs flat, dry ground: no water anywhere on it, every fence
cell within a block of the same height, and most of the inside solid ground with open air or plants on
top.

If a full reserve fits nowhere, the colony settles for a **small reserve**: the level-1 size plus its
rim. A site on a small reserve works at level 1 for good. If nothing fits at all, the worker carries on
without a site and the colony looks again a minute later; a Farmer meanwhile keeps a 9 x 9 field of its
own near its workplace, when it finds room for one.

## What keeps off a site

Once a site is recorded, its whole reserve is treated like a building's ground:

- the colony does not choose a new building or a building plot on it, or within two blocks of it;
- a building placed by hand in the [Colony Planner](Buildings.md#the-colony-planner) cannot go on it;
- [paths](Paths.md) are routed round it, and path cells already queued on it are dropped.

A site is not counted as a built-up area: walking and land rules treat its ground as open ground.

## Working a site

- **The Deep Mine.** Since 2.0.0 the Miners leave the quarry while a [Deep Mine](Deep-Mine.md) has work for them, and come back
  to it when the mine is finished, stopped or short of something.
- **Quarries.** Every Miner at the building digs the same quarry from the same place in the dig order, so
  two Miners never dig the same block twice. With `miningPattern=shaft` (the default) that order is a
  one-block shaft at the centre, then a branch toward each side every 4 layers, each branch stopping at
  the edge of the square. The Miner stands in the shaft to start a branch, and places a torch from colony
  storage on a dark branch floor when `mineLighting` is on. With `miningPattern=pit` the order is the open
  pit, a layer at a time, with a spiral stair down from its north-west corner. When the building grows, the
  quarry widens and the Miners start again from the top of the wider order; blocks already dug are passed
  over. A quarry dug out at the biggest size its reserve allows is marked **exhausted** and is left alone.
- **Fields.** Every Farmer at the building tends the same field: harvesting, sowing and tilling it, with
  one water source in the middle. On a level 2 or level 3 field the outer rows may lie beyond that
  water's reach; they still grow, only more slowly. Since 1.0.0 a field's outer ring can grow
  another mod's crops when the colony has a building that teaches them: see
  [Colony crops](Colony-Crops.md).
- **Animal pens.** See [Animal pens](#animal-pens) below.

Everything a site produces goes to colony storage. Miners and Farmers carry it there on foot when the
colony has a Storage Crate or Colony Depot (see
[Goods on foot](Nerans-and-Professions.md#goods-on-foot)). Nerans are never paid twice for the same work.

## Fences and lights

When a site's workers find nothing to dig, harvest, sow or till, they fence and light it, one block per
visit:

- a fence in the colony style's look (spruce fence for the default look) all the way round the area in
  use;
- one way in. On a quarry or a field it is a **gap** left open. For a field the gap is in the middle of
  the side facing the building; for a quarry it is beside the top step of the stair, on the side nearer
  the building, so a Miner can always get in and out. A pen's way in, in the middle of the side facing
  the building, holds a **fence gate** instead (the colony style's look of spruce fence gate, or the gate
  that matches its fence), kept closed, so the ring is whole;
- a light on each of the four corner posts: a lantern when storage has one, otherwise a torch.

Every block placed takes one item from colony storage. With none in store, that post or light waits.
Fencing follows the land rules: only inside the claim, only into air or clearable plants (which go to
storage first), never in a cell where somebody is standing, and never replacing anything else. When a
quarry or field grows, its old fence and lights go back to storage and the wider ring is laid in their
place. When a pen grows, the wider ring, gate included, is laid in full **first**, and only then does the
old ring go back to storage, so the animals inside never have a gap to leave by. A pen that loses a post
is walked round again until it is whole. A working quarry or field that loses a post or a corner light is
fenced and lit again too, checked at most once a colony cycle (since 1.0.0, see
[Repairs](Repairs.md#work-site-rings)); a dug-out quarry is not. Fencing never counts as productive work.

## Animal pens

A pen belongs to the building its Beastkeepers work at (a Kennel or a Golem Forge). Until the ring is
whole the Beastkeepers fence it, and breed livestock where it stands as they always have. Once it is
whole, a Beastkeeper with no guardian to heal does one of these per visit, in this order:

1. **Gathers** what lies in the pen (eggs, wool, anything dropped) into colony storage, unless a
   Rancher works at the same building: then the gathering is the Rancher's.
2. **Culls** (with `penCulling` on): when a kind is **over** the pen's cap, it kills one grown animal of
   that kind. Never a young one, never a named one, and never one of the last two grown animals of the
   kind. The drops are gathered on the next visits.
3. **Breeds** two grown animals of a kind inside the pen on their food from colony storage, while that
   kind is under the cap (young ones count).
4. **Herds** one animal at a time into the pen: an animal of a kind in the `nerocolonies:penned` entity
   tag (cows, sheep, pigs and chickens) that is inside the claim, outside the pen, near it (within the
   trade's work radius of its fence), and whose kind is under the cap. The Beastkeeper walks behind it and
   drives it to the gate and in. Nothing is ever teleported. It opens the colony's own gate only while the
   herded animal is within 4 blocks of it, and shuts it as soon as the animal is not, as soon as the herd
   ends, and whenever it gives up (after a minute, or when the animal is gone). A Beastkeeper that dies,
   leaves or stops work shuts the gate too.

A Beastkeeper works the pen from outside its fence; it never goes in. It always leaves alone somebody's
pet (a tame animal, or one with an owner), any of the colony's guardian wolves and golems, any animal on a
lead, any named animal and any animal being ridden. An animal of a kind that can be tamed but is untamed and
has no owner is penned like any other when its kind is in `nerocolonies:penned`. The pen never tames an
animal or gives it an owner: a pair is bred with no player behind it, so the young are born wild. The
Beastkeeper does not shear; the Rancher does.

An animal the colony may handle that stands inside a whole pen is marked as kept, so it does not despawn
when nobody is near (the same flag a name tag sets). Nothing else is recorded about it.

### The Rancher

A Kennel also opens one Rancher place. A Rancher works its building's pen once the ring is whole, from
outside the fence like the Beastkeeper, and does one of these per visit, in this order:

1. **Gathers** what lies in the pen, carrying it on foot to a Storage Crate or Colony Depot.
2. **Shears** a grown sheep that has wool; the wool is gathered like any other drop.
3. **Milks** one grown cow per round (every 30 seconds at most) when colony storage holds an empty
   bucket: the bucket is taken from storage and a milk bucket put back.

It leaves alone the same animals the Beastkeeper does, never fences, sites, herds, breeds or culls, and
with no whole pen (or `animalPensEnabled` off) it stands its post. All three count as productive work.

Loose items inside a pen are never picked up by a Porter; they are the pen's workers' to gather.

Every one of these counts as productive work, so the colony tick's rolled Beastkeeper output (the odd
bone) is skipped for a Beastkeeper that has done any of them lately, exactly as for the other gathering
trades. A Beastkeeper with no pen, or with no animals to tend, works and produces as before.

**Farmers** breed in the pen too: a Farmer whose colony has a whole pen within 48 blocks of its workplace
breeds the animals in that pen (under the same cap) instead of the livestock around its workplace.

The `nerocolonies:penned` tag is datapack content; add a kind to it and pens herd and keep that kind too.
Other mods add their own livestock to it (`"replace": false`); NeroCreatures adds its four livestock
species, for example. Breeding uses each animal's own food check, and gathering takes whatever lies in the
pen, so a mod's animals that lay eggs or drop goods in the pen have them gathered like any other drop. The
Rancher's shearing and milking are for sheep and cows only.

## When the building goes

A site is dropped once the building it belongs to no longer stands. The ground stays as it is: the pit,
the field, the pen and any fence are left in the world. A pen's gate is shut first, and so is every pen
gate of a colony that is dissolved, so no animal walks out.

## Configuration

| Key | Default | What it does |
| --- | --- | --- |
| `workSitesEnabled` | `true` | Shared, building-owned sites. `false` sends Miners and Farmers back to their old one-worker sites; recorded sites stay recorded. |
| `workSiteDressing` | `true` | Whether workers fence and light their sites. A pen is only used once it is fenced. |
| `animalPensEnabled` | `true` | Whether Beastkeepers keep an animal pen. `false` sends them back to breeding where they stand; recorded pens stay recorded. |
| `penCulling` | `true` | Whether a Beastkeeper culls a kind that is over its pen's cap. |

See [Configuration](Config.md#work-sites).

## The gallery

The gallery's sandbox colony keeps its old fixed quarry and field, and its Beastkeeper breeds the old way.
It records no work sites. The gallery shows a level-3 quarry, field and pen as exhibits along the south
of its court; they are placed as they look and are not worked. See [Gallery](Gallery.md).

## Storage and privacy

Work sites are saved in the `nerocolonies:work_sites` store, keyed by colony id. Nothing in it is about a
player: every position is ground inside the colony's own claim. See
[Data storage](Data-Storage.md#7-the-work-site-store--nerocolonieswork_sites).

## See also

- [Nerans and professions](Nerans-and-Professions.md) — what Miners, Farmers and Beastkeepers do.
- [Buildings](Buildings.md) — levels, plots and where a colony builds.
- [Paths](Paths.md) — the walking routes, which go round the sites.
- [Colony crops](Colony-Crops.md) — other mods' crops in a field's outer ring.
- [Repairs](Repairs.md) — how missing posts and lights are put back.
