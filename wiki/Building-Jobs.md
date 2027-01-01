# Building jobs

Since 1.15.0 a building of another Nero mod can give your Nerans a **real job**: a band plays at the NeroNotes
bandstand, a Cartographer draws charts in the NeroMaps survey office, an Envoy takes goods to a faction. Somebody in the
building does each job, where you can watch. If nobody has the trade yet, or you are somewhere else, the colony does it by
itself, so no job waits for a Neran or for you.

![A Host running a tournament in the arcade hall](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/jobs/nerocolonies_jobs_games.png)

## The jobs

| Job | Who does it | What happens | How often |
| --- | --- | --- | --- |
| Concerts (`music`) | Musician | Plays the NeroNotes disks in colony storage, one after the other, or a short song of its own. Lifts morale: 3 points with your disks, 1 without | 5 minutes |
| Tournaments (`games`) | Host | Up to eight grown-up Nerans play a knockout. Practice in a trade helps, luck decides. The winner learns a little, and morale goes up by 3 | 10 minutes |
| Charts (`charts`) | Cartographer | Draws a NeroMaps chart of the colony's ground from 4 paper and puts it in storage, for you to take away. Two lie ready at most | 5 minutes |
| Pattern Cards (`patterns`) | Porter | Every NeroLogistics Pattern Card of a crafting recipe in colony storage teaches the building that recipe. [Colony orders](Colony-Orders.md) then make it, parts included | always |
| Relic trips (`relics`) | Scout | Sends a small party out to look for relics. See [below](#relic-trips) | once a day at most |
| The watch (`watch`) | Lookout | Tells the colony's members who are online when a NeroEvents event is coming or begins, and rings a bell | 15 seconds |
| Notices (`notices`) | Clerk | Puts up a few things the Nerans ask for. See [below](#notices) | new ones each day |
| Deliveries (`deliveries`) | Envoy | Takes goods from storage to one NeroFactions faction. See [below](#deliveries) | 5 minutes |
| Trophies (`trophies`) | Curator | Honours the trophies the colony's owner has earned: up to 3 points of morale, all of them from 20 trophies on | 5 minutes |
| Robots (`robots`) | Mechanic | Mends damaged iron golems and NeroCompanion companions within 12 blocks, 5 hearts for one iron ingot | 15 seconds |

The times are for the usual colony cycle of five seconds. A "day" is 20 minutes of the world's age, so sleeping does not
bring new notices.

Which building has which job:

| Building | Mod | Job |
| --- | --- | --- |
| Bandstand | NeroNotes | concerts |
| Arcade Hall | NeroArcade | tournaments |
| Survey Office | NeroMaps | charts |
| Sorting Depot | NeroLogistics | Pattern Cards |

Any other mod or data pack can give its buildings a job with a small file: see [the duty file](#the-duty-file).
A building of several levels keeps its job on every level, and a colony uses its best one.

![A Cartographer in the survey office](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/jobs/nerocolonies_jobs_charts.png)

## How the jobs are going

`/nerocolonies jobs` lists every job of the colony you stand in, how it is going and what it lacks. What a job lacks is on
the colony's [needs list](Construction.md#the-needs-list) too. All jobs together lift morale by 8 points at most
(`jobMoraleCap`).

![The list of jobs](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/jobs/nerocolonies_jobs_command.png)

The owner and Chiefs can switch a job off and on for their colony: `/nerocolonies jobs switch music off`.

You can also right-click the Neran at work. A Clerk tells you the day's notices, a Lookout what is coming, and a Curator
shows the colony's owner their own trophies.

## Relic trips

![A Scout packing for a trip](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/jobs/nerocolonies_jobs_relics.png)

A relic trip is an [expedition](Expeditions.md) that leaves from its own building and needs no Trade Dock. Two Nerans set off
by themselves when

- storage holds three times the food they need and a lantern,
- enough Nerans can leave, and
- the last trip was at least a day ago.

They take a day and **always come home**. What they bring is up to the building's mod. The owner and Chiefs can send a
bigger party with `/nerocolonies jobs expedition <nerans>`. A colony has one expedition out at a time, whatever its kind.
With `relicAutoTrips` off, parties go only when you send them.

## Notices

![A Clerk writing notices](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/jobs/nerocolonies_jobs_notices.png)

Each day the hall puts up two, three or four things the Nerans ask for, by its level, each with a reward.
`/nerocolonies jobs notices` shows them. Hold what is asked for and right-click the Clerk, or use
`/nerocolonies jobs deliver <number>`. The goods go to colony storage and the reward to you. Any member of the colony can do
one, and each can be done once a day. The colony remembers that it was done, never by whom.

## Deliveries

![An Envoy packing a delivery](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/jobs/nerocolonies_jobs_deliveries.png)

Nothing is delivered until the colony's **owner** has chosen a faction: `/nerocolonies jobs embassy` shows which factions the
building deals with, `/nerocolonies jobs embassy choose <faction>` picks one and `embassy none` stops it. Then the colony
sends goods out of its storage, twice a day for each level of the building, and the owner gains standing with that
faction. Each line of goods has a reserve that always stays in storage.

## Settings

| Setting | Default | What it does |
| --- | --- | --- |
| `neranJobs` | `true` | All jobs of this page |
| `jobMoraleCap` | `8` | The most morale all jobs give together |
| `jobRelics`, `jobWatch`, `jobNotices`, `jobPatterns`, `jobCharts`, `jobMusic`, `jobDeliveries`, `jobTrophies`, `jobGames`, `jobRobots` | `true` | One kind of job |
| `relicAutoTrips` | `true` | Whether a relic party sets off by itself |

## Privacy

No job stores anything about a player. The owner's trophies and standing are read or changed at the moment they are needed,
through Neroland Core, and kept nowhere. The list of trophies is shown to the owner alone. What is kept for a colony is on
the page [Data storage](Data-Storage.md).

## The duty file

For mod and pack authors. A duty file gives buildings a job. It lives at

```text
data/<namespace>/nerocolonies/duties/<path>.json
```

A mod's file may name buildings of its own namespace and NeroColonies' own. Nothing else is needed: no Java, and no
dependency on NeroColonies. The building needs no special role, and the trade that does the job opens by itself, one place
for each building and two in a colony.

```json
{
  "buildings": [ "mymod:watch_post_1", "mymod:watch_post_2", "mymod:watch_post_3" ],
  "kind": "watch"
}
```

| Field | Type | Default | Meaning |
| --- | --- | --- | --- |
| `buildings` | list of 1 to 32 blueprint ids | required | the buildings that give the job; list every level |
| `kind` | text | required | `relics`, `watch`, `notices`, `patterns`, `charts`, `music`, `deliveries`, `trophies`, `games` or `robots` |
| `trade` | profession id | the one in the table above | who does it |
| `morale` | integer, 0 to 10 | 3 for `music`, `games` and `trophies` | the morale it gives at best; other kinds give none |
| `loot_table` | loot table id | the finds of a survey | `relics`: what a party brings home |
| `material` | `item` or `tag`, and `count` (1 to 64) | one `#c:ingots/iron` | `robots`: what one repair costs |
| `deliveries` | list | none | `deliveries`: what each faction takes |
| `jobs` | list | none | `notices`: what the Nerans may ask for |

The default trades are `nerocolonies:scout`, `lookout`, `clerk`, `porter`, `cartographer`, `musician`, `envoy`, `curator`,
`host` and `mechanic`.

A line of `deliveries`:

```json
{ "faction": "nerofactions:miner_union", "tag": "c:ingots/iron", "count": 32, "keep": 64, "reputation": 5 }
```

`count` (1 to 1024) goes out at once, `keep` always stays in storage, and `reputation` (1 to 100, default 5) is what the owner
gains.

A line of `jobs`:

```json
{ "item": "minecraft:oak_log", "count": 32, "reward": [ { "item": "minecraft:emerald", "count": 2 } ], "weight": 2 }
```

Each has one to four rewards, and a higher `weight` is asked for more often. Lines that name an item which is not installed are
left out. Both lists hold up to 128 lines.

What counts as a robot is the entity type tag `nerocolonies:repairable`. Add optional entries to it for robots of your own.

A file with a mistake is dropped and reported like any other
[bad content](Content-Format.md#bad-content-is-never-fatal). A file for a mod that is not installed does nothing.

## See also

- [Mod buildings](Mod-Buildings.md): the buildings themselves
- [Nerans and professions](Nerans-and-Professions.md): trades
- [Building morale](Building-Morale.md): buildings that raise morale by standing there
