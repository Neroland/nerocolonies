# Commands

Everything NeroColonies exposes lives under one root, `/nerocolonies`. Most of it is reachable from
the colony beacon's own interface as well; the command tree exists for the things a keyboard does
better — managing roles for somebody who is offline, checking a datapack, and the two
data-protection commands.

The tree is built once in shared code and registered identically on Fabric, NeoForge and Forge, so
it is the same on every loader.

## At a glance

| Command | Who | What it does |
| --- | --- | --- |
| `/nerocolonies colony list` | anyone | Your colonies: id, name, dimension, morale, population |
| `/nerocolonies colony info [<colony>]` | member | One colony in detail. With no id, the one you are standing in |
| `/nerocolonies colony workers` | member | What each loaded Neran of the colony you stand in is working as, and why it might be idle |
| `/nerocolonies colony repairs` | member | How many blocks of the colony you stand in wait for repair, and how many wait for materials |
| `/nerocolonies colony clearfluids` | owner or Chief | Queues the water and lava round the finished buildings of the colony you stand in, for its Builders and Masons |
| `/nerocolonies colony rename <colony> <name>` | owner | Renames a colony |
| `/nerocolonies colony role ally add <colony> <player>` | owner or Chief | Makes a player an Ally |
| `/nerocolonies colony role ally remove <colony> <player>` | owner or Chief | Removes an Ally. Removing one who is a Chief takes the owner |
| `/nerocolonies colony role chief add <colony> <player>` | owner | Makes a player a Chief |
| `/nerocolonies colony role chief remove <colony> <player>` | owner | Unmakes a Chief; they stay an Ally |
| `/nerocolonies colony role enemy add <colony> <player> [confirm]` | owner or Chief | Marks a player as an Enemy |
| `/nerocolonies colony role enemy remove <colony> <player>` | owner or Chief | Clears an Enemy mark |
| `/nerocolonies colony role ally list <colony>` | member | How many Allies the colony has |
| `/nerocolonies colony role chief list <colony>` | member | How many Chiefs |
| `/nerocolonies colony role enemy list <colony>` | member | How many Enemies |
| `/nerocolonies colony access add <colony> <player>` | owner or Chief | The older spelling of `role ally add` |
| `/nerocolonies colony access remove <colony> <player>` | owner or Chief | The older spelling of `role ally remove` |
| `/nerocolonies colony access list <colony>` | member | The older spelling of `role ally list` |
| `/nerocolonies colony plan list <colony>` | owner or Chief | What the colony can plan, and what is queued |
| `/nerocolonies colony plan cancel <colony> <n>` | owner or Chief | Removes queued plan number *n* |
| `/nerocolonies colony cache share <colony> <true or false>` | owner | Shares the Gratitude Cache with members, or stops |
| `/nerocolonies colony need prioritise <colony> [<item>]` | owner or Chief | Puts one need first; with no item, clears it |
| `/nerocolonies colony style list` | anyone | The building styles this server offers |
| `/nerocolonies colony style set <colony> <style>` | owner or Chief | Picks the style the colony builds new buildings in |
| `/nerocolonies trade info` | member | The trade of the colony you stand in: links, lanes, loads on their way, expedition |
| `/nerocolonies trade link <name>` | owner or Chief | Links the colony you stand in with another one, asks it to link, or accepts its request |
| `/nerocolonies trade unlink <name>` | owner or Chief | Ends a link, takes back a request or turns one down |
| `/nerocolonies trade lane open <name>` | owner or Chief | Opens a trade lane to a linked colony |
| `/nerocolonies trade lane close <name>` | owner or Chief | Closes the lane to that colony |
| `/nerocolonies trade order <name> <item> <amount>` | owner or Chief | Keeps that many of an item in stock at the other colony; 0 takes it off the lane |
| `/nerocolonies trade reserve <name> <items>` | owner or Chief | How many of each item the lane leaves in your own storage |
| `/nerocolonies trade price <name> <credits>` | owner or Chief | What the other colony pays you per item |
| `/nerocolonies trade pay <name> <credits>` | owner or Chief | The most you pay per item on the lane that comes from that colony |
| `/nerocolonies trade pause <name>` and `trade resume <name>` | owner or Chief | Stops a lane for a while, and starts it again |
| `/nerocolonies trade expedition <forage, prospect or survey> <party>` | owner or Chief | Sends that many Nerans on an expedition |
| `/nerocolonies orders info` | member | The [orders](Colony-Orders.md) of the colony you stand in, and what each one lacks |
| `/nerocolonies orders makes` | member | Everything that colony can make right now |
| `/nerocolonies orders make <item> <amount>` | owner or Chief | Orders that many new ones, once |
| `/nerocolonies orders keep <item> <amount>` | owner or Chief | Keeps that many in stock |
| `/nerocolonies orders change <order> <amount>` | owner or Chief | Sets another number for an order |
| `/nerocolonies orders sooner <order>` and `orders later <order>` | owner or Chief | Moves an order up or down the list |
| `/nerocolonies orders cancel <order>` | owner or Chief | Cancels an order |
| `/nerocolonies orders collect` | member | Takes what waits at the Pickup Counter |
| `/nerocolonies machines list` | member | The tagged machines of the colony you stand in, and how each is doing |
| `/nerocolonies machines tag <machine>` and `machines untag <machine>` | owner or Chief | Puts a Machine Tag on the machine at that position, or takes it off |
| `/nerocolonies machines untag all` | owner or Chief | Takes every tag in the colony off |
| `/nerocolonies machines keep <machine> <amount> <leave> <item or #tag>` | owner or Chief | Keeps that many of an input in the machine and leaves that many in storage; amount 0 removes it |
| `/nerocolonies machines fuel <machine> <amount> <leave> <item or #tag>` | owner or Chief | The same for what the machine burns |
| `/nerocolonies machines side <machine> <input, fuel or output> <any, up, side or down>` | owner or Chief | Which side of the machine is used |
| `/nerocolonies machines output <machine> <on or off>` | owner or Chief | Whether its products are carried to storage |
| `/nerocolonies machines power <machine> <on or off>` | owner or Chief | Whether colony power feeds it |
| `/nerocolonies machines suggest <machine>` | owner or Chief | Puts the suggested settings back |
| `/nerocolonies designs info` | member | The [own buildings](Your-Own-Buildings.md) of the colony you stand in: number, name, use, levels and how many stand |
| `/nerocolonies designs materials <design> [level]` | owner or Chief | What one of them takes, and how much of it is in storage |
| `/nerocolonies designs read` | owner or Chief | Reads the building you marked with a Design Book and says what is wrong with it |
| `/nerocolonies designs load <file>` | owner or Chief | Takes a design from a file on the server instead |
| `/nerocolonies designs add home <name>` and `designs add social <name>` | owner or Chief | Adds what was read as a home or a meeting place |
| `/nerocolonies designs add work <trade> <name>` | owner or Chief | Adds it as a workplace for that trade |
| `/nerocolonies designs add level <design>` | owner or Chief | Adds it as the next level of a design |
| `/nerocolonies designs save <design>` | owner or Chief | Saves a design as a file on the server |
| `/nerocolonies designs delete <design>` | owner or Chief | Deletes a design; buildings that stand stay |
| `/nerocolonies mine info` | member | The [Deep Mine](Deep-Mine.md) of the colony you stand in: depth, levels and finds |
| `/nerocolonies mine open` and `mine close confirm` | owner or Chief | Opens a mine, or closes it for good |
| `/nerocolonies mine start` and `mine stop` | owner or Chief | The Miners dig on, or go back to the quarry |
| `/nerocolonies mine depth <blocks>` | owner or Chief | How deep the next level lies |
| `/nerocolonies mine ore any` and `mine ore <ore>` | owner or Chief | Which ore the Miners look for |
| `/nerocolonies mine explore <find>` | owner or Chief | Opens a cave or crystal pocket that was closed off |
| `/nerocolonies school info` | member | Who lives in the colony you stand in, their trades, [talents](School-and-Masters.md) and what they learn |
| `/nerocolonies school learn <neran> <trade>` and `school learn <neran> none` | owner or Chief | Chooses the trade a Neran learns, or none |
| `/nerocolonies inn info` | member | The Inn of the colony you stand in: its fame, its [visitors](Visitors-and-the-Inn.md) and who wants to move in |
| `/nerocolonies inn welcome <n>` and `inn decline <n>` | owner or Chief | Lets a visitor move in, or not |
| `/nerocolonies inn policy ask`, `open` or `closed` | owner or Chief | Whether visitors who want to move in ask first, just move in, or never do |
| `/nerocolonies tour` and `tour full` | anyone the colony shows around | A Neran shows you the [whole colony](Colony-Tour.md) |
| `/nerocolonies tour trade <trade>` | as above | A tour of the buildings where that trade works |
| `/nerocolonies tour mod <mod>` | as above | A tour of what another mod adds to the colony |
| `/nerocolonies tour next` and `tour stop` | whoever is on a tour | The next stop, or the end of the tour |
| `/nerocolonies jobs` | any member | Lists the [building jobs](Building-Jobs.md) of the colony you stand in and what each lacks |
| `/nerocolonies jobs switch <job> <on or off>` | owner or Chief | Switches one job off or on for this colony |
| `/nerocolonies jobs notices` | any member | Shows today's notices |
| `/nerocolonies jobs deliver <number>` | any member | Does a notice with what is in your inventory |
| `/nerocolonies jobs expedition <nerans>` | owner or Chief | Sends a relic party of that many |
| `/nerocolonies jobs embassy` | any member | Shows the factions the colony can deliver to |
| `/nerocolonies jobs embassy choose <faction>` | owner | Delivers to that faction from now on |
| `/nerocolonies jobs embassy none` | owner | Stops the deliveries |
| `/nerocolonies streets` | any member | Shows the colony's [streets and bridges](Streets-and-Trams.md) and what the next piece needs |
| `/nerocolonies streets draw <from> <to>` | owner or Chief | Draws a street between two places |
| `/nerocolonies streets remove <from> <to>` | owner or Chief | Takes a street away. Lamps and signs go back to storage |
| `/nerocolonies tram` | any member | Shows how the tram is doing |
| `/nerocolonies tram stop <place>` | owner or Chief | Adds a tram stop beside the street there |
| `/nerocolonies tram clear` | owner or Chief | Takes the tram line up. Track and stops go back to storage |
| `/nerocolonies tram auto` | owner or Chief | Lets the colony choose its stops again |
| `/nerocolonies walls` | any member | Shows the colony's [walls](Walls-and-Bell.md) and what the next block needs |
| `/nerocolonies walls around` | owner or Chief | Plans a wall around the colony |
| `/nerocolonies walls draw <from> <to>` | owner or Chief | Draws a wall between two places |
| `/nerocolonies walls upgrade <stone\|alloy>` | owner or Chief | Rebuilds the walls in place |
| `/nerocolonies walls gate <place>` | owner or Chief | Puts a gate into the wall there |
| `/nerocolonies walls remove <place>` or `all` | owner or Chief | Takes a wall down. Its blocks go back to storage |
| `/nerocolonies bell` | any member | Shows whether the alarm bell rings, and why |
| `/nerocolonies bell ring` | any member | Rings the alarm |
| `/nerocolonies bell clear` | any member | Gives the all clear |
| `/nerocolonies data export` | anyone | Prints your own stored records as JSON |
| `/nerocolonies data erase` | anyone | Erases you across every installed Nero mod |
| `/nerocolonies colony dissolve <colony>` | operator | Deletes a colony record and drops its goods |
| `/nerocolonies colony transfer <colony> <player>` | operator | Hands a colony to another player |
| `/nerocolonies colony tp <colony>` | operator | Teleports you to the colony's beacon |
| `/nerocolonies colony set-morale <colony> <value>` | operator | Nudges morale (0–100) |
| `/nerocolonies colony grant-research <colony> <node>` | operator | Unlocks a node with no cost |
| `/nerocolonies colony sell <colony>` | operator | Sells the colony's export buffer |
| `/nerocolonies admin list [<dimension>]` | operator | Every colony on the server, or in one dimension |
| `/nerocolonies reload-check` | operator | The datapack validation report |
| `/nerocolonies purge-stale` | operator | Runs the retention sweep now |
| `/nerocolonies gallery` | operator, in creative | Builds the showcase gallery around you |
| `/nerocolonies gallery release` | operator, in creative | Starts the gallery's held demonstrations |
| `/nerocolonies gallery clear` | operator, in creative | Removes the gallery |

"Operator" means permission level 2 (`gamemaster`), the same level `/neroland` uses. "Member" means
the colony's owner, a Chief or an Ally. An operator may run every player-level command on any colony
and acts as its owner.

The roles themselves — what an owner, a Chief and an Ally may each do — are on
[Roles and defence](Roles-and-Defence.md).

## Arguments

**`<colony>`** is a colony id — the UUID shown by `colony list` and `admin list`. Tab-completion
offers your own colonies (or every colony, for an operator), with the colony's name as the hint, so
you rarely have to type one out.

A colony you are not a member of is answered exactly like one that does not exist: `No colony of
yours has that id.` The two answers together would let anyone probe for other people's colonies.
Only a member is ever told that their rank is the problem.

**`<player>`** is an **online player's name, or a raw UUID**. It is deliberately not an entity
selector, and a command never looks a typed name up in the server's profile cache:

- a colony's roles have to be manageable for somebody who is offline, and a selector cannot name a
  player who has left;
- turning an offline *name* into a UUID means consulting a store that correlates names with UUIDs.
  NeroColonies will not drive that lookup from text a player typed.

The practical consequence: **to act on somebody who is offline, use their UUID.** The colony
beacon's own role editor is online-only for the same reason.

**`<node>`** is a research node id such as `nerocolonies:industry/refining`. It is the last argument
of its subcommand and is read greedily, because an id contains `:` and `/`. A bare path is read as
`nerocolonies:`-namespaced, so `industry/refining` works too.

**`<item>`** is an item id such as `minecraft:oak_log`. It is also last and read greedily. It has to
name a real item.

## The player commands

### `colony list`

The colonies you own or are a member of — one line each with the id, the name, the dimension,
morale and population. Nothing else's, and no owners.

### `colony info [<colony>]`

One colony in full:

- where its beacon is and its claim radius;
- morale and whether work has stopped, population against housing capacity, food stock;
- life-support state and how many oxygen generators are feeding it;
- job slots in use, job stations, research count;
- export buffer fill and worth, and how many outposts it has;
- its **stage**, how many **structures** it has built, how many **stuck events** its Nerans have
  reported and how many **births** it has had;
- how many members have access and whether it still has an owner;
- how many **Allies**, **Chiefs** and **Enemies** it has;
- one line per standing [wonder](Wonders.md): its phase and how far its terraform overlay reaches;
- one line per [power source](Colony-Power.md) the colony reached last cycle: its block, how much energy it
  shared and how many blocks that reached, or that it is empty (since 1.0.0). No positions.
- one line per [colony crop](Colony-Crops.md) its buildings bring: the seed, how many are in colony storage
  and the smallest field level it is sown in (since 1.0.0).
- while it has a finished [selling building](Export-Sales.md): how many export items an automatic sale
  takes and every how many colony cycles, or that automatic selling is off on this server (since 1.0.0).
- while it has a finished [morale building](Building-Morale.md): how many morale points its best morale
  building adds, or that building morale is off on this server (since 1.0.0).

The member, access and role lines are **counts**, not rosters, and that is true for operators as well — see
[Privacy](#privacy) below.

Run with no id while standing inside a claim and it uses that colony (an outpost resolves to its
parent).

### `colony workers`

One line per loaded Neran of the colony you are standing in: the trade it works as (its own, or as
a labourer: builder at a site, the station's trade at a job station, forester otherwise), its job,
how far it is from its workplace, its part of the day, whether its AI is asleep (no member nearby)
and its status. Useful when a Neran seems idle: Nerans only work in the `work` part of the day, and
only while a colony member is near.

### `colony repairs`

Counts for the colony you are standing in: how many damaged blocks are queued for repair and how many
of them wait for materials in storage. Counts only, never positions. With `selfRepairEnabled` off it
says so. See [Repairs](Repairs.md).

### `colony clearfluids`

Owner, Chief or operator, standing in the claim. Queues the water and lava in and one block round every
finished building of the colony (in loaded chunks) on the repair queue, and says how many cells it
queued round how many buildings. Nothing is removed at once: the colony's Builders and Masons clear the
cells one by one. Fluid fed from beyond the band or the claim, and buildings that place fluid themselves,
are left alone. With `selfRepairEnabled` or `fluidClearingEnabled` off it says so. See
[Repairs](Repairs.md#water-and-lava).

### `colony rename`

Owner only. The name is cleaned of formatting codes and control characters and cut to 32 characters.

### `colony role`

```text
/nerocolonies colony role ally|chief|enemy add <colony> <player>
/nerocolonies colony role ally|chief|enemy remove <colony> <player>
/nerocolonies colony role ally|chief|enemy list <colony>
/nerocolonies colony role enemy add <colony> <player> confirm
```

`add` and `remove` take a name or a UUID. On success the answer is `Roles updated.` followed by the
colony's three counts. It says what happened and never to whom.

`list` answers with how many players hold that role, the limit (64), and your own role. Any member
may ask.

Marking somebody who is currently a **member** as an Enemy is refused the first time, with an
explanation, and goes through when `confirm` is added. Nothing changes on the refused attempt.

A change that is not allowed answers with the reason:

| Answer | Meaning |
| --- | --- |
| `Your rank in this colony does not allow that.` | For example a Chief making a Chief, or an Ally changing anything |
| `That player owns this colony.` | Nobody changes the owner's role |
| `You cannot change your own role.` | — |
| `Server operators cannot be marked as enemies.` | The target is online and is an operator |
| `That player already has that role.` | — |
| `That player does not have that role.` | On a remove |
| `That list is full.` | 64 members, or 64 Enemies |

Putting somebody on the access list, or taking them off, is recorded in the optional access log,
which is **off by default** — see [Data storage](Data-Storage.md). The Chief rank and the Enemy mark
themselves are never logged.

### `colony access add|remove|list`

The spelling from before roles existed. It is the Ally branch under its old name: same handlers,
same rules, same answers. `list` used to be owner-only and is now open to any member, because all it
gives is a count.

### `colony plan list|cancel`

For the owner and Chiefs.

`plan list` prints what the [Chief's Planning Table](Buildings.md#the-chiefs-planning-table) prints:
up to twelve buildings the colony can plan, with their footprints, then the buildings that are not
available yet and what they wait for, and then the queue of hand-placed plans in order, each with
the materials it still waits for. It has to be run by a player.

`plan cancel <colony> <n>` removes queued plan number *n*, counting from 1 as `plan list` does. A
building that has already started is not a queued plan and cannot be cancelled this way.

### `colony cache share`

Owner only. `true` lets every member open the [Gratitude Cache](Gratitude-Cache.md); `false` makes
it the owner's alone again. The same switch is on the beacon's Roles tab.

### `colony need prioritise`

For the owner and Chiefs. Names the item whose gatherers should work half as fast again; with no
item, clears the priority. The item has to exist, but it does not have to be on the needs list
today, so you can line up what the next building will want. See
[Construction](Construction.md#prioritising-a-need).

### `colony style list|set`

`style list` prints every building style the server offers, starting with the standard look, and
how many buildings each one restyles. `style set` picks the style a colony builds its **next**
buildings in; buildings that already stand keep their look. `nerocolonies:standard` returns to the
standard look. See [Colony styles](Colony-Styles.md).

### `trade ...`

Everything the [Trade Dock](Trade-Lanes.md#the-trade-dock)'s own screen does, for the colony you are standing in.
`<name>` is the **name of the other colony**. Tab-completion offers the colonies yours is linked with,
those with an open request, and the others you manage. In `order`, `reserve`, `price` and `pay` a name
with a space in it goes in quotes, as completion writes it:

```text
/nerocolonies trade link High Ridge
/nerocolonies trade lane open High Ridge
/nerocolonies trade order "High Ridge" minecraft:iron_ingot 256
/nerocolonies trade expedition forage 3
```

`link` takes effect at once when you manage both colonies or when the other one has asked already;
otherwise its Owner or a Chief has to agree. When several colonies share a name, the one with a tie to
yours is meant, then one you manage; if that still leaves more than one, none is picked.

`price` and `pay` only matter on a server with an economy mod.

### `orders ...`

Everything the [Order Board](Colony-Orders.md#the-order-board)'s own screen does, for the colony you are standing in.
`<order>` is the number that `orders info` shows in front of each order. Tab-completion offers only what the colony can
make.

```text
/nerocolonies orders make minecraft:iron_pickaxe 3
/nerocolonies orders keep minecraft:oak_planks 64
/nerocolonies orders info
```

`collect` puts the goods in your inventory; what does not fit stays at the counter.

### `machines ...`

Everything a [Machine Tag](Your-Own-Machines.md) and its screen do. `<machine>` is a position, and looking at the
machine offers it as you type.

```text
/nerocolonies machines tag ~ ~ ~1
/nerocolonies machines keep ~ ~ ~1 16 0 minecraft:raw_iron
/nerocolonies machines fuel ~ ~ ~1 8 16 #minecraft:coals
/nerocolonies machines output ~ ~ ~1 on
```

The first number after the position is how many to keep in the machine, the second how many always stay in
storage.

### `designs ...`

What the [Design Book](Your-Own-Buildings.md) does, for the colony you are standing in. `<design>` is the number that
`designs info` shows in front of each design. Mark the corners and the front with the book first.

```text
/nerocolonies designs read
/nerocolonies designs add work nerocolonies:farmer Old barn
/nerocolonies designs materials 1
```

### `jobs ...`

The [jobs of a colony's buildings](Building-Jobs.md). A job is named by its short name: `relics`, `watch`, `notices`,
`patterns`, `charts`, `music`, `deliveries`, `trophies`, `games` or `robots`.

```text
/nerocolonies jobs
/nerocolonies jobs switch music off
/nerocolonies jobs deliver 1
/nerocolonies jobs expedition 3
/nerocolonies jobs embassy choose nerofactions:miner_union
```

![The list of jobs](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/jobs/nerocolonies_jobs_command.png)

### `mine ...`

What the [Mine Desk](Deep-Mine.md) does, for the colony you are standing in. `<find>` is the number that `mine info` shows in
front of each find. `mine close` asks you to add `confirm`, because it can't be undone.

```text
/nerocolonies mine open
/nerocolonies mine depth 40
/nerocolonies mine ore nerocolonies:iron
/nerocolonies mine explore 1
```

### `inn ...`

What the [Reception Desk](Visitors-and-the-Inn.md) does, for the colony you are standing in. `<n>` is the number that `inn info` shows in
front of each visitor.

```text
/nerocolonies inn info
/nerocolonies inn welcome 2
/nerocolonies inn decline 2
/nerocolonies inn policy open
```

### `school ...`

What the [School Board](School-and-Masters.md) does, for the colony you are standing in. `<neran>` is the number that `school info` shows
in front of each Neran.

```text
/nerocolonies school info
/nerocolonies school learn 3 nerocolonies:toolsmith
/nerocolonies school learn 3 none
```

### `tour ...`

Takes you on a [tour](Colony-Tour.md) of the colony you are standing in.

```text
/nerocolonies tour
/nerocolonies tour trade nerocolonies:miner
/nerocolonies tour mod nerospace
/nerocolonies tour stop
```

### `data export`

Prints, to you and nobody else, what NeroColonies has stored about you: the ids of the colonies you
own, of the colonies you are a member of, of the colonies you are a Chief of and of the colonies
that list you as an Enemy, and your own access-log rows. No other player's UUID appears anywhere in
it.

This is the data-access half of the mod's POPIA/GDPR position. It works for the calling player only;
there is deliberately no "export somebody else" subcommand. See
[Data storage](Data-Storage.md#access-export).

### `data erase`

Erases you. This routes through Neroland Core's shared erasure hook, so **one request purges you
across every installed Nero mod**, not just this one. Core's own `/neroland data eraseme` is the
same call from the other end; either is enough.

Within NeroColonies it strips your UUID from every access list, every Chief list and every Enemy
list, deletes your access-log rows, and deals with the colonies you own according to the
`erasureOwnedColonyPolicy` config key — by default transferring them to the server so a shared
settlement keeps running, ownerless, rather than vanishing out from under the people who live in it.

## The operator commands

### `colony dissolve <colony>`

Deletes the colony record, and with it the colony's build record, role lists, stage and counters.
The colony's goods are dropped at its beacon when that chunk is loaded, and discarded when it is
not — there is nowhere to drop items in an unloaded chunk, and leaving the store behind would leak
it forever. The contents of its Gratitude Cache are handled the same way. This is the one
subcommand that announces itself to other operators; the announcement carries a colony name and
nothing else.

### `colony transfer <colony> <player>`

Sets a new owner. If the new owner was on the access list they are removed from it, because owner
and member are separate slots, and any Chief rank or Enemy mark they carried in that colony is
cleared. The previous owner is not kept on as a member.

### `colony set-morale <colony> <value>`

A nudge, not a pin. Morale is recomputed toward its target on the next colony tick, so this is
useful for testing a threshold rather than for holding a colony happy.

### `colony grant-research <colony> <node>`

Unlocks a node with no cost, no power and no prerequisite check. It still refuses a node the colony
already has, and still refuses an id that is not loaded.

It does **not** check a node's `colony_types` filter (see [Planetary colonies](Planetary-Colonies.md)):
an operator may grant a planetary node to any colony. Granting one to a colony of another type changes
nothing, though: a node filtered to another type contributes no effect, unlocks no job and is not shown
in that colony's research lists.

### `colony sell <colony>`

Runs the same sale the beacon's Sell button does. It refuses, without taking anything, when the
colony has no owner to pay or when no economy mod is installed to pay with. A colony with a finished
[selling building](Export-Sales.md) also makes this sale on its own, a few items at a time.

### `admin list [<dimension>]`

Every colony record, or every record in one dimension: id, name, dimension, morale, population, and
a marker when life support has failed. **No owners.** The output is capped at 100 rows, and the last
line reports how many outposts exist server-wide. A [gallery](Gallery.md), if one exists, appears
here as `Gallery`.

### `reload-check`

The command to run after `/reload`. It re-reads the colony content if the datapacks have changed,
and reports how much of each kind loaded, then what was rejected. The report has this shape:

```text
Colony content: 4 job(s), 8 research node(s), 3 housing tier(s), 3 export entr(ies), 60 blueprint(s).
Professions: 12.
Building styles: 2.
No validation issues.
```

The numbers in the example are how many definitions of each kind ship with the mod. The counts are
of definitions that **loaded**, so a number lower than you expect means something was dropped.

When something was rejected, the last line becomes `N validation issue(s):` followed by up to 100
lines, each marked **DROPPED** (the definition is not loaded at all) or **IGNORED** (it loaded, but
part of it was skipped), with the resource id and the reason. If the datapacks had changed since the
content was last read it also says so.

Anyone with a colony screen open is then re-sent the new content, so nobody has to close and reopen
it.

Bad content is never fatal in NeroColonies: a malformed job, a dangling prerequisite, a blueprint
naming a block that is not installed or a trade no building unlocks drops or flags the offending
entry and the rest of the pack still loads. This command is how you find out that happened without
reading the server log. What each kind of content is checked for is on
[Content format](Content-Format.md#what-is-checked).

### `purge-stale`

Runs the retention sweep immediately instead of waiting for the next server start: expired
access-log rows, colony records whose beacon block is gone, and outposts whose parent has been
dissolved. It reports those three counts. The sweep also drops build records, role lists and
stage records left behind by colonies that no longer exist.

### `gallery`, `gallery release`, `gallery clear`

A creative-mode showcase of every building and trade. All three need an operator who is a player in
creative mode. They are described on [Gallery](Gallery.md); read its warning about terrain before
building one.

## Privacy

- **No command prints an owner, a member or an enemy** — not a name and not a UUID. `admin list`
  reports places and state; `colony info` and the `role … list` commands report counts; a role
  change answers with what happened and never to whom. An operator who genuinely needs to know who
  plays where has the server's own player data, not this mod's.
- The one place membership is shown by name is the beacon's Roles tab, to somebody who may manage
  that colony's members. See [Roles and defence](Roles-and-Defence.md#at-the-beacon-the-roles-tab).
- **Output goes to the invoker alone.** Every command sends its result without the "broadcast to
  operators" flag, so results stay out of `latest.log` under the `logAdminCommands` game rule. The
  one exception is `colony dissolve`, which is destructive and therefore announced — and announces a
  colony name, which is player-chosen text about a place.
- **`data export` and `data erase` act on the calling player only.**
- An unexpected failure inside a subcommand is caught, reported politely, and sent to the opt-out
  crash reporter with the **subcommand name only** — never its arguments, which may name a player or
  a colony.

## See also

- [Roles and defence](Roles-and-Defence.md) — what the roles mean
- [Admin guide](Admin-Guide.md) — the operator's wider view
- [Gallery](Gallery.md) — the gallery commands
- [Data storage](Data-Storage.md) — what is stored, and for how long
- [Config](Config.md) — every configuration key
