# The gallery

`/nerocolonies gallery` builds a showcase: every building a colony can put up and one Neran of every
trade, laid out on a floor of its own around whoever ran the command. It is a creative-mode tool for
operators — for looking at the buildings before a colony has earned them, for checking a datapack's
blueprints, and for watching what Nerans do.

```text
/nerocolonies gallery            build the gallery around you
/nerocolonies gallery release    start the held demonstrations
/nerocolonies gallery clear      remove it completely
```

## Before you run it

> **Build it on flat, open ground you do not mind losing.** Everything standing above the floor
> inside the gallery's square — a hillside, trees, a building — is cut away to make room, and
> clearing the gallery later does **not** put it back.

All three commands need:

- **permission level 2** (the same level as the other operator commands);
- to be run by a **player**, not the console;
- that player to be in **creative mode**.

Building also needs all of these, and refuses with a message saying which one failed:

| Requirement | Why |
| --- | --- |
| No gallery exists yet | A server holds one at a time. Clear the old one first |
| The whole footprint is in loaded chunks | The gallery never loads a chunk. The refusal tells you how many blocks of loaded world it needs in every direction; raise your view distance and try again |
| The floor is at most 400 × 400 blocks | A datapack with enough large blueprints can exceed that, and is refused |
| There is build height for the tallest blueprint | — |
| The server is under `maxColoniesTotal` | The gallery is a colony record, and counts |
| The floor would not touch any colony's or outpost's claim | — |

On success the reply gives the size: how many buildings, how many Nerans, and the floor's dimensions.

## What is built

**The floor.** A square of smooth stone laid at the level of your feet, leaving the ground under it
as it was, with a light set into it every eight blocks so nothing spawns there. A short strip sticks
out past its south edge for one of the demonstrations. The beacon at the centre goes three blocks
north of where you stood.

**The buildings.** Every blueprint that has blocks is placed at once, complete, and recorded as a
finished building. An upgrade chain shows its top level only. Ordinary buildings stand in avenues
running west to east, sorted by stage and then category, the earliest stages nearest the centre and
all facing it. Landmarks and Metropolis buildings stand round the outer ring. Each has a floating
label: its name, its stage, category and level, and the trades it opens.

**Mod buildings.** Buildings added by other mods ([Mod buildings](Mod-Buildings.md)), landmarks
included, stand in a district of their own: extra avenues after the ordinary ones, grouped by mod.
Their label has one more line, `Mod building from <modid>`. With no such mod installed the gallery is
laid out exactly as before.

A chain shows its top level even when that level comes from another mod. With Nerospace 2.8.0 or
later installed, the twelve planetary buildings are shown as Nerospace's level III, in the Nerospace
district, together with its planetary farms and landmarks; without it they stand in the ordinary
avenues as level I.

**Wonders.** Each loaded [wonder](Wonders.md) stands in a row of its own after the mod district, every
phase side by side, first phase to the west. A phase's label adds `Wonder: <name>, phase <n> of <total>`.
With no wonder loaded the gallery is laid out exactly as before. The gallery's colony never raises an
overlay or fires a wonder signal.

**Tended machines.** A mod building whose machines are [tended](Machine-Tending.md) has one more label
line, `Tended machines: <machines> (Nerans keep them fed)`, and the Engineer among the trades it opens.
The machines stand in it as placed blocks; the gallery's colony never feeds them.

**Power sources.** A mod building whose tending file marks [power sources](Colony-Power.md) has a
`Shares power: <block> up to <share>` label line (since 1.0.0). The gallery's colony never shares power.

**Colony crops.** A mod building named in a [crops file](Colony-Crops.md) has a
`Colony crops: <seed> from field level <level>` label line (since 1.0.0). The gallery's colony is not
stocked with resource seeds, so its Farmers sow only food.

**Selling buildings.** A mod building named in an [export sales file](Export-Sales.md) has a
`Sells exports: up to <items> items every <cycles> colony cycles` label line (since 1.0.0). The gallery's
colony never sells anything.

**Morale buildings.** A mod building named in a [building morale file](Building-Morale.md) has a
`Raises morale: +<points>` label line (since 1.0.0). The gallery's colony gains no morale from it.

**The court**, in the middle:

- the colony **beacon**, in all five of its looks and with its amber and red light (since 2.0.0);
- a **Gratitude Cache** holding one roll of every stage's gift table, a **Needs Board**, a
  **Chief's Planning Table**, a **Trade Dock**, and since 2.0.0 an [Order Board and a Pickup Counter](Colony-Orders.md)
  with finished goods on it, each labelled;
- **the trade road** (since 1.10.0): a full [Trade Dock](Trade-Lanes.md) beside a dirt road, with a loaded caravan and
  its two walkers heading out and a party of three leaving on an [expedition](Expeditions.md). They stand still;
- **a stall for every trade** (up to 36), with one Neran of that trade holding its tool at a small
  work area: ripe wheat for the Farmer, trunks for the Forester, a wounded patient for the Medic, a
  wounded guardian wolf for the Beastkeeper, a half-built site for the Builder, a small pond for the
  Fisher, a fenced sheep for the Rancher, a grindstone and hay for the Miller, a stonecutter and
  cobblestone for the Mason, a short lit path for the Lamplighter, barrels for the Porter and, for the
  Engineer, a furnace and a smoker with [tags](Your-Own-Machines.md) turning above them and a barrel. The nine trades of
  [building jobs](Building-Jobs.md) (since 2.0.0) have stalls too;
- **the door house**: a Neran whose home is inside and whose workplace is outside, so it uses the
  door at dawn and dusk;
- **the maze**: a workplace sealed behind glass at the end of a maze. The Neran walks the maze, fails
  to arrive, works through its recovery steps and gives up for half a minute, rather than pushing at
  the glass;
- **the claim edge**: a Neran held just outside the claim on the south strip;
- **the guard demonstration**: hostile mobs sealed in a glass pen and frozen in place, a guard
  post with a Guard, and a kennel yard with guardian wolves.
- **work sites and paths**, in a row along the south of the court, each labelled: a level-3
  [quarry](Work-Sites.md) cut a few layers into a stone mound (fenced, lit, with the gap by the top of
  its stair), a level-3 field (tilled, watered in the middle, sown, fenced and lit), a level-3
  [animal pen](Work-Sites.md#animal-pens) (a whole fence with its closed gate, lights, and a few cows,
  sheep, pigs and chickens inside), a strip each of trodden and paved [path](Paths.md), and a lit path
  with a fence-post lantern every eighth cell, as a Lamplighter sets them. South of the path strips,
  the [repairs](Repairs.md) exhibit: a stone-brick wall as built, beside the same wall with a few
  blocks missing, the damage a colony's Builders and Masons put back from storage. They show
  how these look; nobody works them. The quarry stands on the floor, so nothing is dug into the ground
  below it.
- **a street with a tram** (since 2.0.0): a [street](Streets-and-Trams.md) with kerbs, lamps and a sign, a bridge over a strip
  of water, a Porter with a handcart, and a tram at its stop. The tram stands still.
- **your own buildings** (since 2.0.0), two small houses south of the quarry: one [design](Your-Own-Buildings.md) as its
  owner drew it, and its second level in brick.

- **a classroom** (since 2.0.0), beside the mine: a [Teacher](School-and-Masters.md) at the board and a class on its chairs. They hold still.
- **the front desk of an Inn** (since 2.0.0), beside the classroom: an Innkeeper and four [visitors](Visitors-and-the-Inn.md), one of each kind. They hold still.

- **the Deep Mine** (since 2.0.0), south of the work sites: the [headframe](Deep-Mine.md) with its cage, and a piece of a tunnel with
  supports, lamps, track and an ore cart. The cage stands still, and nobody digs.

- **three walls** (since 2.0.0), south of the mine: a [wall](Walls-and-Bell.md) of wood, of stone and of alloy, each with two towers and a
  gate. The alloy one's gate is shut. An Alarm Bell stands beside them, and a Guard keeps watch. Nobody rings.

You can also have a Neran [show you around](Colony-Tour.md) (since 2.0.0): use the beacon, or type `/nerocolonies tour` inside the
gallery. `/nerocolonies tour mod <mod>` shows only what one mod adds.

![A tour of the gallery](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/tour/nerocolonies_tour_gallery.png)

![Three walls, in wood, stone and alloy](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/gallery/nerocolonies_gallery_18_walls.png)

![The front desk of an Inn with its visitors](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/gallery/nerocolonies_gallery_19_inn.png)

![The headframe of the Deep Mine and a piece of its tunnel](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/gallery/nerocolonies_gallery_16_deep_mine.png)

![A class in front of the School Board](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/gallery/nerocolonies_gallery_17_school.png)

![A design of a colony's own and its second level](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/gallery/nerocolonies_gallery_14_own_designs.png)

![The street, bridge, tram and handcart](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/gallery/nerocolonies_gallery_15_street_and_tram.png)

![Lookouts, Clerks and their neighbours at their stalls](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/gallery/nerocolonies_gallery_13_building_jobs.png)

## `gallery release`

Two of the demonstrations wait until you are watching. `release` lets the held mobs go:

- the pen's hostile mobs wake up, the pen's wall and the kennel yard's gate open, and the Guard and
  the wolves deal with what comes out;
- the Neran outside the claim edge walks back in.

Stand near the one you want to watch. If any held mob is within 64 blocks of you, only the ones
that near are released; from anywhere else, everything is released at once. The reply is a count,
or `Nothing in the gallery is waiting to be released.`

## `gallery clear`

Removes the gallery: every block from the floor upwards across the whole floor (the work-site and path
exhibits included), every label, mob, animal and Neran the gallery put there, any items lying on it, and
every record kept for it.

- It finds the gallery from its own records, so it works after a restart.
- It **never loads a chunk**. If part of the floor is not loaded, the loaded part is cleared and you
  are told how many chunks remain: move closer and run it again. The gallery's records are kept until
  the last chunk is done.
- The ground one block below the floor is left as it was. **What was cut away to make room is not
  restored.**
- It removes *everything* above the floor, including anything built or stored there since. Containers
  are removed with their contents and nothing is dropped. Do not keep things in the gallery.
- Players are never moved or touched.

## The sandbox colony

Behind the gallery is one colony record, named `Gallery`, owned by the server, set to Metropolis with
every research node unlocked. Its claim is exactly the floor.

**It never runs a colony cycle.** A real beacon block stands at its centre but is not bound to the
record, and the beacon is what drives a colony. So the sandbox has none of the following:

| Not done | So |
| --- | --- |
| Housing sweep, arrivals, departures, births | The Nerans you see are the ones it was built with |
| Trade assignment, simulated gathering, job stations | Nobody changes trade and nothing accumulates in storage |
| Construction, upgrades | The half-built site in the Builder's stall stays half built |
| Work sites and paths | It records none. The quarry, field, pen and paths on show are placed blocks only, and its Miner, Farmer and Beastkeeper work the old way |
| Repair survey | Nothing is checked or repaired; the damaged wall on show stays damaged |
| Machine tending | No machine is fed or emptied |
| Colony power | No energy is shared |
| Trade lanes and expeditions | No goods move and nobody leaves. The dock's screen shows an example |
| Colony orders | Nobody works on an order, and the goods on the counter are for show |
| Food, morale, life support | Nothing decays |
| Gratitude Cache stocking | The cache holds its opening rolls and no more |
| Stage advance, progression gates, threshold events | No quest or progression trigger in another mod ever fires for it |
| Companion-app events and alerts | It reports nowhere |

The Nerans themselves still think. Walking, visible work, door use and guarding are the Neran's own
behaviour, not the colony cycle, which is what makes the stalls and the demonstrations worth
watching. Nerans are quiet unless a member of their colony is near, and the sandbox has no members,
so expect them to act a little less often than in a colony of your own.

### Counted, and not counted

- The gallery's Nerans **count** towards the server-wide `maxLoadedColonists`. A full gallery leaves
  that much less room for arrivals in real colonies until it is cleared.
- The record **counts** towards `maxColoniesTotal`.
- It counts towards nobody's `maxColoniesPerPlayer` and appears in nobody's `colony list`: it has no
  owner and no members.
- It does appear in `/nerocolonies admin list`, as `Gallery`.

## Privacy

Nothing about the player who ran the command is stored or logged. The sandbox colony has no owner, no
access list and no role lists. Replies and log lines are counts and sizes.

## See also

- [Buildings](Buildings.md) — the buildings on show
- [Nerans and professions](Nerans-and-Professions.md) — what the stalls demonstrate
- [Trade lanes](Trade-Lanes.md) and [Expeditions](Expeditions.md) — what the trade road shows
- [Work sites](Work-Sites.md) and [Paths](Paths.md) — the exhibits along the south of the court
- [Roles and defence](Roles-and-Defence.md) — the rule the guard demonstration follows
- [Commands](Commands.md) — the rest of the `/nerocolonies` tree
