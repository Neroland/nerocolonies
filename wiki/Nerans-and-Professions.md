# Nerans and professions

The people of a colony are called **Nerans**. This page covers who they are, how they spend a day,
what the symbols over their heads mean, and the thirty trades a colony hands out.

In commands and datapacks the entity id is still `nerocolonies:colonist`, and a few configuration
keys keep the old word (`colonistsPerColony`, `founderColonistCount`). Everywhere else they are
Nerans.

## What a Neran is

A Neran belongs to one colony. It has a home, a workplace, a trade and some experience in it, a
small carry inventory of nine slots for its tool, and, if names are switched on, a name. It records
whether it arrived as a founder and when, and whether it is a child.

It carries nothing about any player. A Neran does not know who owns its colony, so it is never in
scope for a data-erasure request.

Nerans are ordinary mobs with 20 health. They can be hurt, and one that dies returns whatever it was
carrying to colony storage; the colony takes a new arrival when its usual conditions allow. What a
colony never does is remove a Neran as a punishment — see
[Colony basics](Colony-Basics.md#nerans-are-never-removed-as-a-punishment).

## The day

Nerans follow the dimension's clock, not the sky, so a thunderstorm does not send everyone indoors.

| Clock time (ticks) | Phase | What a Neran does |
| --- | --- | --- |
| 0 – 6,000 | Work | Walks to its workplace and works its trade. An adult with no workplace walks home |
| 6,000 – 7,000 | Meal | Walks to the nearest granary or canteen |
| 7,000 – 11,000 | Work | As above |
| 11,000 – 12,500 | Evening | Gathers at the nearest plaza, or at the beacon if the colony has no gathering place yet |
| 12,500 – 23,500 | Night | Walks home and stays there |

Details that matter:

- **The meal is a walk, not a transaction.** What the colony eats is taken from its food stock on the
  colony cycle, wherever anyone is standing. A colony with no meal spot skips the walk; its Nerans
  wander for that hour and go back to work afterwards.
- **Work stops with morale.** Below `moraleWorkStopThreshold` nobody walks to work and nothing is
  gathered.
- **Work can take a Neran away from its workplace.** A Forester walking to a tree, a Miner in its
  quarry or a Hauler on a delivery may go beyond its trade's work radius, up to 96 blocks, but never
  outside the claim.
- **Night has a one-second margin** either side, so nobody turns round on the threshold tick.
- **Dimensions with no day/night cycle** are all working day, or all night if `fixedTimeIsDay` is
  `false`.
- Home is one of the housing blocks the colony's housing sweep found. A Neran with no home has
  nowhere to go at night and stays where it is.

## Status symbols

A Neran that is doing something worth knowing about shows a small symbol in front of its name when
you are within 12 blocks.

| Symbol | Status | Meaning |
| --- | --- | --- |
| `⚒` | Working | At its workplace, working, with its trade's tool |
| `❓` | No tool | At its workplace but without its trade's tool. It still works, `untooledWorkPace` times more slowly (default three), and takes a tool from colony storage as soon as one is there |
| `⇄` | Hauling | Carrying goods: food to the beacon, a tool to a Neran who lacks one, or what it gathered to a Storage Crate or Colony Depot |
| `⇉` | Herding | A Beastkeeper driving an animal into its pen |
| `≈` | Fishing | A Fisher at the water, waiting for a bite |
| `✚` | Repairing | A Builder or Mason putting back a damaged block of a colony building (see [Repairs](Repairs.md)) |
| `⚔` | Guarding | A Guard on patrol or in a fight |
| `☺` | Social | Heading for the gathering place |
| `♨` | Hungry | Heading for its meal while the colony's food stock is empty |
| `☾` | Sleeping | It is night for this Neran |
| `✎` | Learning | On its way to a lesson, in class, or watching a skilled Neran (see [School](School-and-Masters.md)) |
| `✍` | Teaching | The Teacher at the board |
| `⚑` | Guiding | Showing somebody around (see [The colony tour](Colony-Tour.md)) |
| `✕` | No path | It gave up trying to reach where it was going and will try again in half a minute |

No symbol means nothing in particular: walking somewhere, or idle.

The name also says the current task (Mining, Felling, Harvesting, and so on) when you are within 12 blocks. Right-click a Neran, empty-handed, to be told the task, the last thing it finished, and how much it has gathered since it was loaded. `/nerocolonies colony workers` prints the same for every Neran loaded in the colony you are standing in. A member is the only one told; the count is for this session and is not saved.

`/nerocolonies debug workers` (permission level 2) turns on a trace. Chat lists every loaded Neran with why its work goal can or cannot run, whether it has a path, and the block it is walking to. The reason is the check that failed: `no ai`, `no colony`, `phase sleep`, `no trade`, `too far`, `no member in 64, nearest 90`, and so on. The same line is written to the server log when it changes, and it is drawn after the Neran's name until you run the command again.

## Names

When `neranNamesEnabled` is on (the default), each new Neran is given a name drawn at random from a
pool of 64 in the language file. The pool is translation keys `neran.nerocolonies.name.0` to
`neran.nerocolonies.name.63`, so a resource pack can replace it. Two Nerans can draw the same name.

Switching the key off stops new Nerans being named. It does not rename anyone who already has a
name.

A member of the colony can rename a Neran with a name tag. Anybody else who tries is told they are
not a member and nothing happens.

## Children

Children are born once a colony is Growing — see
[Progression](Progression.md#arrivals-births-and-children). A child is drawn small, has no trade,
spends the working day at the gathering place or wandering, and sleeps at home at night. After
`childGrowthDays` in-game days (default 2) it grows up and the colony gives it a trade.

In a colony with a [School](School-and-Masters.md) (since 2.0.0) children go to class in the morning, visit somebody at work in the
afternoon, and grow up with a talent.

## Doors, paths and getting stuck

Nerans are built not to trap themselves.

- **Doors.** They open wooden doors, walk through and close them behind them, so a house with a door
  is a home.
- **Water.** They float rather than drown on a path.
- **Standing spots.** Homes, workplaces and the beacon are solid blocks. A Neran walks to a spot it
  can stand on beside the block, not into the block.
- **Staying in the claim.** One that strays past the claim edge walks back towards the beacon.
- **Giving up.** A Neran checks every couple of seconds whether its walk is getting anywhere. If it
  is not, it works through a short list: plan the path again, try a different side of the target,
  take a short hop to shake loose from a corner, and finally give up. That takes roughly ten seconds.
  It then shows `✕`, leaves that target alone for 30 seconds and does something else.
- **Rescue.** If a Neran gives up while it is inside, or right against, a building the colony
  finished or is putting up, and there is no cell beside it that it could step onto, it is moved to
  the nearest safe spot within 8 blocks, inside the claim and outside any building. That is the only
  case. A Neran stuck out in the open is never moved; it waits and tries again.
- **Buildings.** The colony never places a block into a cell somebody is standing in. Nerans in the
  way of a build are moved to the spot just outside the site, and a finished building that turns out
  to have no way in has a doorway opened for it. See [Buildings](Buildings.md#the-entrance-check).

Each give-up adds one to the colony's **stuck events** count, which `/nerocolonies colony info`
prints. It is a count and nothing more: a number that keeps climbing points at a workplace or a home
nobody can reach.

## Quiet mode

A Neran thinks at full rate only while a member of its colony — the owner or anyone on its access
list — is within `aiActiveRadius` blocks (default 64). It checks every two seconds.

With no member nearby it goes *quiet*: it may start a new walk or a new piece of work only during a
short window that comes round about twice a second. A walk already under way always finishes.

Quiet mode costs the colony nothing. A Neran that is not working for real is covered by the colony
cycle (see [What a trade gathers](#what-a-trade-gathers)), and Guards look for targets whether or not
a member is near. Setting `aiActiveRadius` to `0` makes every Neran quiet all the time.

## Trades

A colony has thirty trades. A trade is opened by buildings: each finished building opens a number of
places in every trade it unlocks, up to the trade's maximum for one colony.

| Trade | Opened by | Tool | Gathers each cycle | Places per building | Colony maximum |
| --- | --- | --- | --- | --- | --- |
| Farmer | Homestead Farm, Farm Plot, Greenhouse, Windmill, Crystal Biodome, Hydroponic Spire | `minecraft:iron_hoe` | `minecraft:wheat`, `minecraft:potato`, `minecraft:carrot`, `minecraft:wheat_seeds` (50% chance) | 2 | 8 |
| Forester | Lumber Yard | `minecraft:iron_axe` | `minecraft:oak_log`, `minecraft:stick` (40% chance) | 2 | 8 |
| Miner | Mine Head, Quarry Terrace | `minecraft:iron_pickaxe` | 2 × `minecraft:cobblestone`, `minecraft:coal`, `minecraft:raw_iron` (30% chance) | 2 | 8 |
| Fisher | Fishing Hut | `minecraft:fishing_rod` | `minecraft:cod` (30% chance) | 2 | 6 |
| Builder | Founder's Lodge, Workshop Hall | `minecraft:iron_shovel` | — | 2 | 8 |
| Cook | Canteen | — | — | 2 | 8 |
| Miller | Mill | — | `minecraft:bread` (15% chance) | 2 | 4 |
| Hauler | Hauler's Depot | — | — | 2 | 8 |
| Porter | Hauler's Depot, Trade Dock | — | — | 2 | 4 |
| Mason | Mason's Yard | — | 2 × `minecraft:stone_bricks` (20% chance) | 2 | 4 |
| Toolsmith | Toolsmith's Forge | — | — | 2 | 8 |
| Guard | Watch Post, Barracks, Watchtower, Watchtower II, Watchtower III, Colony Citadel | `minecraft:iron_sword` | — | 3 | 8 |
| Beastkeeper | Kennel, Golem Forge | — | `minecraft:bone` (5% chance) | 2 | 8 |
| Rancher | Kennel | `minecraft:shears` | `minecraft:white_wool` (15% chance) | 1 | 4 |
| Researcher | Research Cabin, Observatory, Grand Archive | `minecraft:book` | `minecraft:redstone`, `minecraft:glass` (10% chance) | 2 | 8 |
| Quartermaster | Gratitude Cache Pavilion | — | — | 1 | 2 |
| Lamplighter | Planning Hall | — | `minecraft:torch` (5% chance) | 1 | 2 |
| Medic | Med Bay | — | — | 2 | 8 |
| Engineer | A [mod building](Mod-Buildings.md) whose machines are [tended](Machine-Tending.md) (since 1.0.0); Planning Hall, one for every eight [tagged machines](Your-Own-Machines.md) (since 2.0.0) | — | — | 1 | 4 |
| Scout | A building with the job [relic trips](Building-Jobs.md) (since 2.0.0) | — | — | 1 | 2 |
| Lookout | A building with the job [the watch](Building-Jobs.md) (since 2.0.0) | — | — | 1 | 2 |
| Clerk | A building with the job [notices](Building-Jobs.md) (since 2.0.0) | — | — | 1 | 2 |
| Cartographer | A building with the job [charts](Building-Jobs.md) (since 2.0.0) | — | — | 1 | 2 |
| Musician | A building with the job [concerts](Building-Jobs.md) (since 2.0.0) | — | — | 1 | 2 |
| Envoy | A building with the job [deliveries](Building-Jobs.md) (since 2.0.0) | — | — | 1 | 2 |
| Curator | A building with the job [trophies](Building-Jobs.md) (since 2.0.0) | — | — | 1 | 2 |
| Host | A building with the job [tournaments](Building-Jobs.md) (since 2.0.0) | — | — | 1 | 2 |
| Mechanic | A building with the job [robots](Building-Jobs.md) (since 2.0.0) | — | — | 1 | 2 |
| Teacher | [School](School-and-Masters.md), School II, School III (since 2.0.0) | — | — | 1 (2 in School III) | 2 |
| Innkeeper | [Inn](Visitors-and-the-Inn.md), Inn II, Inn III (since 2.0.0) | — | — | 1 | 1 |

The table is in the order places are filled. Every colony cycle:

1. an adult who has a trade keeps it, as long as a place for it still exists;
2. an adult without a trade takes the trade of its [talent](School-and-Masters.md) when that has a place open, and otherwise the first
   trade in the table that has one;
3. children have no trade.

Two things follow from that. A small colony fills its Farmer, Forester, Miner and Builder places
before anything else, so the trades lower down need more adults than those four have places for. And
places come from the colony's record of finished buildings, not from the blocks: breaking part of a
building does not close its trade.

A Neran that does lose its trade, because a datapack change removed the place, hands its tool back
to colony storage and starts again from no experience in whatever it takes next.

A Neran's **workplace** is the spot in front of the nearest building that opens its trade.

Some trades may also staff a job station, which then becomes the workplace instead:

| Trade | Job stations it may staff |
| --- | --- |
| Farmer | Farm Station, Hydroponics Station |
| Miner | Refinery Station |
| Builder | Fabricator Station |
| Toolsmith | Fabricator Station |

An adult with no trade may staff any station. See [Jobs & research](Jobs-and-Research.md#staffing).

### Tools

A trade with a tool wants every one of its Nerans to hold it. While a Hauler or a Toolsmith is at
work, tools are carried over by hand: a Hauler takes a stored tool to a Neran who lacks one, and a
Toolsmith does the same or makes the tool at its forge first. Otherwise, each colony cycle a
tradesperson without the tool is given one from colony storage if there is one, or, if the colony has
a Toolsmith, has one made from storage.

A tool a Toolsmith makes costs its real recipe: an iron hoe or sword two iron ingots, an axe or
pickaxe three, a shovel one, each with its sticks; a book three paper and a leather; a fishing rod three sticks and two string;
shears two iron ingots. A trade tool
added by a datapack that is not one of these costs one iron ingot.

A Neran with its tool holds it in its hand. One without shows `❓` at work and still works, only
`untooledWorkPace` times more slowly. Missing tools appear on the colony's needs list, so you can
hand them over at a Needs Board.

Tools are never lost: when a Neran changes trade or dies, what it carried goes back to colony
storage, and is dropped on the ground only if storage is full.

A Miner, Farmer or Forester is paid by the blocks they break. The colony cycle does not also drop
those goods into storage, so watching them work and opening a crate shows the same items. Other
trades still have their cycle rolls. A block takes several swings: the cracks show, you hear the
hit, and then it drops. What they gather is carried to the nearest Storage Crate or Colony Depot.

A building that is already standing has a work place derived from its saved corner, footprint and
level: the mine just past its east side, the field just past its south side. Nothing has to be
rebuilt, and the Nerans do not have to be hired again. Loading a world seats the work goal again
after the saved trade is read.

A Neran that is working takes its tool from colony storage when it is not already holding one. With
`toolWear` on (the default) each block it breaks, each crop it harvests, each tree it fells and each
block a Builder or Mason places wears that tool by one. A tool that breaks is replaced from storage
when another is there. With `toolWear` off, tools are not damaged. Without a tool the Neran keeps
working, only less often (`untooledWorkPace`). Members near the beacon are told, at most once every
five minutes, when storage has no tool left or no room for a deposit. The same two facts sit on the
colony needs panel until they are dealt with.

### What a trade gathers

Nerans gather for real (see [What they do](#what-they-do)): what a Farmer harvests, a Forester fells
or a Miner digs goes into colony storage. A Miner, Farmer or Forester does not also roll those goods
on the colony cycle. The "gathers" column for every other trade is the fallback that keeps a colony
producing when its Nerans are not working for real: unloaded, quiet, waiting for a path, or with
nothing to do. On every colony cycle that falls in the daytime, while work has not stopped, each of
those other tradespeople that has **not** put goods in storage itself in the last two colony cycles
rolls once. On a success, one of each item listed goes into colony storage. A Neran that is working
for real is skipped, so its goods are never counted twice.

```text
chance = the trade's chance
       × the colony's morale multiplier
       × 1.0 with the tool, 0.5 without
       × (1 + 0.15 for each level above the first)
       × 1.5 if the trade gathers the colony's prioritised need
```

A chance above 100% means whole extra batches. If storage has no room, that batch is simply not
produced.

Three things to know:

- **Gathered food goes to colony storage, not to the food stock.** Wheat in storage feeds nobody.
  A Cook turns it into rations, or you can move it to the beacon's supply slots yourself.
- **The colony has to be loaded.** Trades gather on the colony cycle, which runs only while the
  beacon's chunk is loaded, and offline catch-up does not include them.
- This is how a colony slowly fills its own [needs list](Construction.md#the-needs-list). The times
  shown there are worked out from these rates.

### Levels

A Neran earns one point of experience for each daytime cycle it works and one more for each piece of
work it does. Levels cost a little more each time: with the shipped `xp_per_level` of 100,
level 2 comes at 100 points, level 3 at 300, level 4 at 600 and level 5, the highest, at 1,000.

Each level above the first adds 15% to the trade's gathering chance. Experience belongs to the trade:
a Neran that changes trade starts again in the new one.

Since 2.0.0 a Neran learns faster in the trade of its talent and beside a skilled Neran, and the best become masters. What it knows of
an old trade is kept for when it goes back. See [School and master crafters](School-and-Masters.md).

### What they do

When a Neran is at its workplace in working hours it does its trade's job, one piece every second or
so. A Neran starts work when a member is near enough for it to be active, and carries on until the
work phase ends. Everything it breaks goes to colony storage (and onto the ground only if storage is
full), and every block it changes follows the colony's land rules:

- inside the claim, checked for every block;
- never a block in the `nerocolonies:protected` or `nerocolonies:living_trees` tag, and never a block with a block entity (chests,
  furnaces, machines);
- never into a cell where somebody is standing;
- fields and quarries are never laid out on or beside the colony's own buildings or the building
  site; at a building, they are that building's [work site](Work-Sites.md).

| Trade | What it does |
| --- | --- |
| Farmer | Harvests ripe crops and replants them, around its workplace (the farm buildings' farmland) and in its building's field. Lays out the field (9 × 9, growing to 11 × 11 and 13 × 13 as the building is upgraded) on flat grass or dirt near the building, puts a water source in the middle if there is no water in it, tills it to farmland and sows it with wheat seeds, carrots, potatoes and beetroot seeds: first the ones it carries (from its harvest or cut grass, before it walks them to a box), then the colony's stored ones. With none carried and none in storage it cuts wild grass for some and sows what it gets. Since 1.0.0 it also sows, harvests and replants [colony crops](Colony-Crops.md) in the field's outer ring when the colony has a building that teaches them. Every few strokes it breeds livestock: in the colony's animal pen when there is one within 48 blocks, otherwise near its workplace, like a Beastkeeper |
| Forester | Walks to the nearest tree in the claim (20 blocks from its workplace, or `jobWorkRadius` when that is set), fells the whole tree one log at a time, replants a sapling of the same kind from storage where the trunk stood, and gathers the saplings, sticks and apples the leaves drop. With `foresterFellsLeaves` it also breaks up to 48 natural leaves of that tree. Player-placed leaves are left alone |
| Miner | Digs its building's quarry beside the building. The quarry is 5 × 5, growing to 7 × 7 and 9 × 9 as the building is upgraded. By default the Miner sinks a one-block shaft at the centre and, every 4 layers, a short branch toward each side, stopping at the edge of that square, down to `miningDepth` (default 24). A dark branch floor gets a torch from storage when `mineLighting` is on. `miningPattern=pit` digs the open pit instead, 16 layers deep, with a spiral stair down the rim. Since 2.0.0 Miners dig the colony's [Deep Mine](Deep-Mine.md) first when it has one |
| Builder | Stands at the building site and works the block being laid next. Builders near the site speed the build (see below). With nothing under construction it first [repairs](Repairs.md) damaged blocks of the colony's buildings, then lays the colony's [paths](Paths.md), one block per stroke |
| Hauler | Carries food from colony storage to the beacon's food supply slots when the colony's rations are short, and takes stored tools to Nerans who lack them |
| Cook | Cooks raw meat, fish, potatoes and kelp from colony storage, and bakes bread from three wheat. With nothing to cook it carries food to the beacon like a Hauler |
| Toolsmith | Makes the trade tool a Neran lacks at its forge, from colony storage, and hands it over |
| Researcher | Works at the colony's research station (or its own building) and prepares the next research: for research the colony could take next but cannot yet pay for, it turns what storage holds into what the cost is missing |
| Quartermaster | Walks between the colony's crates and depots, the beacon and the Gratitude Cache pavilion, merging part stacks and closing gaps in colony storage so its goods take fewer slots |
| Guard | Walks between the colony's guard posts, and fights |
| Beastkeeper | Heals the colony's wounded guardian wolves and golems. Then it keeps its building's [animal pen](Work-Sites.md#animal-pens): fences it with a closed gate, herds cows, sheep, pigs and chickens from the claim into it one at a time, breeds them up to the pen's cap (6, 10 or 14 of a kind by level), culls one grown animal of a kind that is over the cap, and gathers what lies in the pen. Without a pen it breeds the colony's livestock where it stands: two grown animals of a kind in the claim are fed their breeding food from colony storage, up to 12 head of a kind within 16 blocks. Tame or owned animals, guardians, animals on a lead, named animals and ridden animals are left alone; an untamed, ownerless tamable animal of a kind in `nerocolonies:penned` is kept like any other |
| Medic | Heals the nearest wounded Neran of its own colony |
| Fisher | Looks for a shore cell it can stand on beside open water near its hut: at least three connected source water cells with air above, inside the claim. It stands there (status `≈` Fishing) and lands one fish every 20 to 40 seconds: cod (60%), salmon (25%), pufferfish (13%) or tropical fish (2%). The catch is carried on foot. It changes no block; with no water in reach it stands its post and looks again now and then |
| Rancher | Works its Kennel's [animal pen](Work-Sites.md#animal-pens) from outside the fence: picks up items lying in the pen, shears a sheep that has wool, and milks one cow per round when an empty bucket is in colony storage (the bucket is taken, a milk bucket stored). Babies, named, tame or owned, leashed and ridden animals are left alone. It never fences or sites a pen: that is the Beastkeeper's |
| Miller | At its Mill, turns wheat into bread (three to a loaf), bones into bone meal and sugar cane into sugar, one batch at a time. It always leaves 16 wheat, 4 bones and 8 sugar cane in storage, and stops making a product at 64 |
| Mason | At its Mason's Yard, first makes the colony style's paving block when it can be made from something the colony gathers (sandstone from sand, smooth stone, bricks or stone), then cobblestone into stone bricks, stone into smooth stone and four clay balls into bricks. It always leaves 64 cobblestone in storage for building and paving, and makes no more than 128 of a product. With nothing to make it [repairs](Repairs.md) damaged blocks of the colony's buildings |
| Lamplighter | Walks the [paths](Paths.md#lighting) the colony has laid and sets a light beside roughly every eighth cell, from colony storage: a fence post with a lantern when storage holds both, otherwise a torch |
| Engineer | Keeps the colony's [tended machines](Machine-Tending.md) and the [machines you tagged](Your-Own-Machines.md) running, one machine at a time: takes the inputs and fuel a machine is short of from colony storage (never below a line's reserve), walks them over, puts them in through the machine's faces, takes out what the machine made and walks that to a Storage Crate or Colony Depot. It only moves items and never changes a machine. Without an Engineer, or while it is not working, the colony cycle moves the same items directly |
| Scout | Packs for the next [relic trip](Building-Jobs.md#relic-trips) at its own building |
| Lookout | Keeps an eye out for NeroEvents events and rings the bell before one begins. Right-click it to hear what is coming |
| Clerk | Writes up what the Nerans ask for each day. Right-click it with the goods in hand to do a [notice](Building-Jobs.md#notices) |
| Cartographer | Draws NeroMaps charts of the colony's ground from paper |
| Musician | Plays your NeroNotes disks, or a song of the band's own |
| Envoy | Packs goods for the faction the owner chose |
| Curator | Looks after the trophies. Right-click it to see your own, if you are the colony's owner |
| Host | Runs the tournaments that other Nerans play in |
| Mechanic | Mends golems and companions near its workshop |
| Teacher | Teaches the morning class in the [School](School-and-Masters.md) |
| Innkeeper | Looks after the [visitors](Visitors-and-the-Inn.md) at the Reception Desk |
| Porter | Carries goods from storage to the [Trade Dock](Trade-Lanes.md) when a lane is loading (since 1.10.0). Picks up loose items lying in the claim near its depot (at least five seconds old, not in an animal pen, and not within four blocks of a player), and takes over the load of a Miner, Farmer or Forester carrying 16 or more items so they can keep working. It never takes their tool. All of it counts as productive work |

Details that matter:

- **Fields.** A field is taken only where at least 60% of its cells are grass, dirt or farmland with
  nothing but air or plants above them. The water goes in only where it cannot spill: solid ground
  below and on all four sides. A field has one water source, in the middle, at every size, so on the
  wider fields the outer rows are not kept moist by it. A Farmer keeps 16 carrots and 16 potatoes back
  from the Cook and the Hauler as seed.
- **Trees.** A tree is at most 64 connected logs standing on dirt with natural leaves on it. Logs with
  only player-placed leaves, or a mass of more than 64 logs, are someone's build and are left alone,
  as are logs inside the colony's own buildings or the building site. Keep log builds of your own out
  of the claim, give them placed leaves, or add their blocks to `nerocolonies:protected`.
  Living trees from other mods (`nerocolonies:living_trees`) are never felled.
- **Quarries.** A quarry is sited near its building, where at least 60% of its top layer is quarryable.
  A Miner breaks only blocks in the `nerocolonies:quarryable` tag (stone, deepslate, netherrack and the
  like, ores, dirt, sand, gravel, clay; a datapack can change it) and never a block with water or lava
  in or beside it, and never a block of the colony's own buildings. A quarry dug out at its biggest size
  is left as it is and marked exhausted: its Miners stand their post and the colony's fallback production
  carries on. With `miningPattern=shaft` (the default) the dig is a shaft and branches inside the
  footprint, and the Miners light dark branch floors from stored torches. With `miningPattern=pit` it is
  an open pit: mind the edge (its Miners fence it when they have the fences).
- **Work sites.** A building's quarry or field is saved and shared by everyone who works there, and
  its workers fence and light it when they have nothing else to do. See [Work sites](Work-Sites.md).
  With `workSitesEnabled` off, or at a workplace that is not inside a building, each Miner and Farmer
  keeps a pit or field of its own for the session instead, and a Miner whose pit is finished starts
  another.
- **Carrying.** A Hauler or Cook takes goods out of colony storage exactly as they are and puts them
  into the beacon's supply slots or the other Neran's inventory. Anything it cannot deliver goes back
  to colony storage; nothing is lost and nothing is copied.
- **Goods on foot.** See [below](#goods-on-foot).
- **Workshops.** The Miller and the Mason take a batch's inputs out of storage only when the product
  is known to fit, so nothing is lost if storage is full.

### Goods on foot

When the colony has a Storage Crate or Colony Depot in the dimension, a Miner, Farmer or Forester does
not send what it gathers straight to storage. The stone and ore it digs, the crops it harvests, the
grass it cuts and the logs it fells go into its nine-slot carry inventory, and it walks the load to the
nearest crate or depot (status `⇄` Hauling) and hands it in there:

- when its inventory has no free slot for the next drop;
- when it carries 32 items or more; or
- when it has nothing else to do in its round.

A Farmer replants a harvested crop from the seed in its pocket before taking any from storage. The rest
is unchanged: the goods end up in the same colony storage, the work still counts as productive work, and
the colony's fallback production is untouched.

Nothing is ever lost on the way. A drop that does not fit the inventory goes straight into storage. A
walk that takes more than two minutes or gets nowhere is given up, and the load goes straight into
storage where the Neran stands; so does a load whose colony has no box in the dimension, and so does
whatever a Neran carries when its working day ends. A Neran's own tool is never handed in. A Neran that
dies, changes trade or leaves for lost housing returns everything it carries to colony storage; a Neran
whose colony is dissolved drops what it carried on the ground. With `carryGoodsOnFoot` off, or with no
crate or depot standing, every drop goes straight to storage as it did before.

A Fisher, a Rancher and a Porter carry their goods the same way. A Porter also takes loads over: when a
Miner, Farmer or Forester carries 16 items or more and is not already walking them in, a Porter walks to
it and the stacks move into the Porter's inventory exactly (what does not fit stays with the gatherer).
With `porterEnabled` off the Porter stands its post.

Since 1.10.0 a Porter also loads the colony's Trade Dock: it takes a stack a [trade lane](Trade-Lanes.md)
needs out of storage, walks it to the dock and puts it down there. What the lane no longer wants goes back
into storage. Nerans who are away on an [expedition](Expeditions.md) keep their trade and do no work until
they are home.

- **Researchers prepare, they do not choose.** They refine sand to glass, raw iron, copper and gold to
  ingots, sugar cane to paper, paper and leather to books, cobblestone to stone, stone to smooth stone
  and oak logs to charcoal, one batch at a time and only while the next research is short of it.
  Unlocking a node is still your choice at the research station.

### Labourers

An adult without a trade (the two founders, before the colony has any workplaces, or anyone the
colony has no place for yet) is a labourer. While something is being built, labourers go to the
site and lay it by hand with the Builders. A labourer sent to a job station works as the trade that
station belongs to (a farm or hydroponics station farms around it, a refinery station digs a quarry
beside it). Otherwise labourers gather wood like a Forester, anywhere in the claim. A labourer earns
no trade experience. `/nerocolonies colony workers` shows what each Neran is working as.

### The special trades

Some trades do more than gather.

| Trade | What it does on the colony cycle |
| --- | --- |
| **Builder** | Every Builder is sent to the building site. Each one standing within 8 blocks of the site's access spot adds 50% to the build speed, up to four of them. With no Builders, one idle adult stands at the site instead and adds nothing. Between buildings, Builders lay the colony's [paths](Paths.md); in a cycle when none of them laid a path block, the colony lays a few itself (`pathCellsPerCycle`) |
| **Hauler** | While at work, carries tools over by hand instead of the colony issuing them. Construction materials are still paid from colony storage directly |
| **Toolsmith** | Lets the colony make a missing tool from the tool's cost when no Toolsmith is at work |
| **Cook** | In the daytime, each Cook takes one item of colony food from colony storage and adds 3 rations to the food stock |
| **Medic** | In the daytime, each Medic lifts morale by 0.5, to a total of at most 2.0 per cycle |
| **Quartermaster** | Stocks the [Gratitude Cache](Gratitude-Cache.md) |
| **Beastkeeper** | Replaces missing guardian animals: a wolf for 2 bones, an iron golem for 4 iron blocks, one animal per cycle, taken from colony storage |
| **Guard** | The only trade that fights. See [Roles and defence](Roles-and-Defence.md#guards-and-guardians) |

"Colony food" is anything in the `nerocolonies:colony_food` item tag — see
[Colony basics](Colony-Basics.md#feeding-a-colony).

Trades are datapack content. The file format is on
[Content format](Content-Format.md#professions).

### Making things to order

Since 2.0.0 Nerans also make what the colony has [orders](Colony-Orders.md) for. A Builder, Forester, Miller, Farmer, Cook,
Mason, Toolsmith or Researcher whose building can make a part fetches what it needs, works at its workplace and carries
the result to the Pickup Counter or to storage. It counts as productive work.

## See also

- [Progression](Progression.md) — stages, births and the growth curve
- [Buildings](Buildings.md) — which building opens which trade
- [Roles and defence](Roles-and-Defence.md) — Guards, guardians and who they attack
- [Jobs & research](Jobs-and-Research.md) — job stations and how they are staffed
- [Config](Config.md) — `aiActiveRadius`, `fixedTimeIsDay`, `neranNamesEnabled`, `childGrowthDays`
