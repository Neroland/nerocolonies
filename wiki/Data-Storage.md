# Data storage

Everything NeroColonies saves about a player, where it lives, how long it stays, and how to get rid
of it. The formal statement is [`PRIVACY.md`](https://github.com/Neroland/nerocolonies/blob/main/PRIVACY.md); this page is the practical version.

> **The short version:** two stores hold player-shaped data — a colony's owner UUID and its access
> list in one, its Chief and Enemy lists in the other — and neither leaves the server as an id. Sixteen
> more stores hold items, buildings, counters, paths, work sites, wonders, trade, orders, streets, mines, walls, what Nerans
> learned and the guests of an Inn, and no player data. An optional access log is off by
> default. One erase request clears the lot, and every other Nero mod with it.

## The stores

All of them are saved on the **overworld**, so they are loaded even while a colony's own dimension is
not.

### 1. The colony index — `nerocolonies:colonies`

The one server-wide record of every colony. It holds per colony:

| Field | Example | Why |
| --- | --- | --- |
| colony id | `9b1f…` | a random id for the *place*, not a person |
| name | `Colony 3` | display text. New colonies get a neutral `Colony N`; a player may rename it. Sanitised and length-capped |
| dimension and beacon position | `minecraft:overworld`, `120, 71, -640` | **world data**: where a block of the world is, not where a person is |
| claim radius | `48` | the claim |
| **owner UUID** | one player UUID | the one identity a colony carries |
| **access list** | up to 64 UUIDs | the colony's members: its Allies and its Chiefs |
| state | morale, population, housing capacity, food stock, life support, research ids, outpost ids, timestamps | colony state; none of it is player-shaped |

The same store holds the **outpost** records (an outpost has no owner and no access list of its own
— it borrows its parent's) and the optional access-log rows described below.

A colony can be **ownerless**. The nil UUID in the owner slot means "the server owns this", which is
what an erasure request leaves behind under the default policy. Such a colony keeps running and can
be administered by operators; it simply has no player owner.

### 2. The colony stores — `nerocolonies:stores`

A colony's **goods**: its working stock and its export buffer, both keyed by colony id.

**Items only.** There is nothing player-shaped in this store at all, so it is out of scope for an
erasure request — erasing a player never touches a colony's goods. That is exactly what the
`transfer_to_server` ownership policy is for.

It is a separate store from the index on purpose: the colony record is a small value that is copied
on every morale tick, and two item lists, storage growing with the colony's boxes and the 54-slot export buffer, have no business being copied
that often. Empty slots at the end of a colony's storage are not saved.

**Where the goods are kept — `nerocolonies:storage_blocks`.** A small side index lists each colony's
Storage Crates and Colony Depots: dimension, block position and whether it is a crate. It sets how
much storage the colony has. Like the goods, it holds positions only, nothing player-shaped, and it
is forgotten with the colony. Crates from other mods that [touch those boxes](Construction.md#linked-crates) are
looked up while the colony runs and never saved.

The consequence worth knowing: dissolving a colony drops **and forgets** its store in one operation.
Doing either without the other would duplicate the goods or silently delete them.

### 3. The construction index — `nerocolonies:construction`

What each colony has built and is building:

- a count per blueprint id;
- every **finished building**: its blueprint, the position of its corner, which way it faces and its
  level, the building style it was built in and, for a building whose upgrades grow, the corner and
  size of its plot. Up to 512 per colony;
- the **building under way**: blueprint, corner, facing, how far down the build order it has got,
  banked fabrication credit, whether its materials were paid for, whether it is an upgrade and its
  plot, if it has one;
- the **queue of hand-placed plans**: blueprint, corner and facing for each. Up to 16 per colony.

Enough to resume a half-built structure after a restart, to know where the colony's buildings stand,
and to remember what its owner and Chiefs asked for.

**Nothing player-shaped.** It is keyed by colony id and holds blueprint ids, block positions and
counters. **A plan does not record who placed it.** The store is therefore out of scope for an
erasure request in exactly the way the goods are.

Dissolving a colony forgets its record; the retention sweep drops any record whose colony has gone
by some other route. **What a colony already built stays standing** — NeroColonies never demolishes
anything it put up.

### 4. The roles store — `nerocolonies:roles`

A colony's **Chief list** and **Enemy list**: two sets of player UUIDs per colony, at most 64 in
each. See [Roles and defence](Roles-and-Defence.md) for what the lists do.

This is the second place player ids are stored, and it is kept deliberately bare:

- **Ids only.** No names, no timestamps, no reasons, no record of who made the change.
- **A Chief is also on the access list** in the colony index; this store records only the extra
  rank. An Enemy is on no other list.
- **They live exactly as long as the colony.** Every way a colony can end — the beacon broken, the
  `colony dissolve` command, the retention sweep, an erasure request under the `dissolve` policy —
  removes its role lists at the same moment.
- **Erasure removes a player from every list of every colony**, the Enemy lists included. The
  gameplay rule that only the owner, a Chief or retribution can lift an enmity does not outrank a
  data-protection request.

It is a separate store from the colony index because the colony record has no room for more fields,
and so that erasure has one obvious extra place to look.

### 5. The life store — `nerocolonies:life`

Everything else a living colony accumulates, keyed by colony id:

| Field | What it is |
| --- | --- |
| stage | Founding to Metropolis |
| counters | stuck events reported by its Nerans, births, the game time of the last birth, retributions claimed against it |
| Gratitude Cache | the items in the cache, when it was last stocked, and whether the owner has shared it |
| prioritised need | one item id, or nothing |
| building style | one [style](Colony-Styles.md) id, or nothing for the standard look. Who chose it is not recorded |
| sandbox flag | set only for the [gallery](Gallery.md)'s colony |

**Nothing player-shaped.** The counters are counts: the retribution counter does not say who claimed
it. The cache holds items.

When a colony is dissolved, whatever is in its Gratitude Cache drops at the beacon along with the
colony's storage (and, like storage, is discarded if that chunk is not loaded).

### 6. The path store — `nerocolonies:paths`

The colony's [path network](Paths.md), keyed by colony id:

| Field | What it is |
| --- | --- |
| routed buildings | the corner position of each finished building whose route to the beacon is planned |
| unreachable buildings | corners no route was found for, tried again when the colony's building count changes |
| pending cells | ground blocks still to be laid, in route order. Up to 4096 per colony |
| trodden cells | dirt-path blocks the colony laid, kept so they can be paved once it is Thriving. Up to 4096 per colony |
| building count | how many buildings the colony had when the unreachable list was last cleared |
| laid cells | path blocks the colony laid itself, kept so a Lamplighter knows which paths to light. Up to 4096 per colony |
| lights | where the colony's Lamplighters set a light (a fence post with a lantern, or a torch), so the spacing holds and a light knocked down is set again. Up to 1024 per colony |

**Nothing player-shaped.** Every position is ground inside the colony's own claim that the colony
itself plans to change; nobody's movements are recorded. It is forgotten with the colony, and the
retention sweep drops a record whose colony has gone.

### 7. The work-site store — `nerocolonies:work_sites`

The colony's [work sites](Work-Sites.md), keyed by colony id. Up to 64 per colony, each with:

| Field | What it is |
| --- | --- |
| kind | `quarry`, `field` or `pen` |
| building | the corner position of the building the site belongs to |
| reserve | the ground set aside for the site: its corner and size |
| level | the size in use, 1 to 3 |
| dig progress | how far down the quarry's dig order the Miners are |
| fence progress | how many fence posts and lights are done |
| exhausted | whether the quarry is dug out at its biggest size |
| retiring ring | for a pen that has just grown: the smallest level whose old fence is still standing |

**Nothing player-shaped.** Every position is ground inside the colony's own claim that the colony
itself works. It is forgotten with the colony, a site is dropped once its building is gone, and the
retention sweep drops a record whose colony has gone.

### 8. The wonder store — `nerocolonies:wonders`

Since 1.0.0, the colony's [wonders](Wonders.md), keyed by colony id. Up to 32 per colony, each with:

| Field | What it is |
| --- | --- |
| wonder | the wonder's id |
| dimension and centre | where the wonder's building stands: the centre of its base |
| phases | how many completed phases have already been announced |
| ring | how far its terraform overlay has spread, in blocks |

**Nothing player-shaped.** It is forgotten with the colony, a record is dropped (and its overlay rolled
back) once its building or its wonder is gone, and the retention sweep drops a record whose colony has
gone.

### 9. The trade store — `nerocolonies:trade`

Since 1.10.0, the colony's [trade lanes](Trade-Lanes.md) and [expeditions](Expeditions.md), keyed by colony id:

| Field | What it is |
| --- | --- |
| sister colonies and requests | the ids of the colonies it is linked with or has asked, up to 16 each |
| dock | the dimension, position and level of its Trade Dock: a block of the colony |
| lanes | the other colony's id, the orders (item and amount), the reserve, both prices, whether it is paused, and the goods waiting on the dock |
| parcels | goods that arrived and are not in storage yet, the sending colony's id, and what is still owed |
| loads | what is on its way between two colonies: their ids, the item counts, the price and the carrier's ticket |
| expedition | the kind of trip, when it left and returns, the tool, and each Neran's trade, experience, founder mark, arrival time and name |
| totals | items sent, items received and expeditions finished |

**No player id anywhere.** It does not record who linked two colonies, wrote an order, set a price or sent an
expedition. A payment between two owners goes through the currency mod and is not kept here. A Neran's name comes
from the name pool, or is what a member wrote on a name tag. The store entry is forgotten with the colony, and the
retention sweep drops an entry whose colony has gone.

### 10. The order store: `nerocolonies:orders`

Since 2.0.0, the colony's [orders](Colony-Orders.md), keyed by colony id:

| Field | What it is |
| --- | --- |
| orders | each order's number, item, amount, whether to keep it in stock, and how many are made |
| goods | finished goods that wait at the Pickup Counter |
| counters | the dimension and position of each Pickup Counter: blocks of the colony |
| totals | how many one-time orders the colony has finished |

**Nothing player-shaped.** It does not record who placed an order or who took the goods. It is forgotten with the colony,
and the retention sweep drops an entry whose colony has gone.

### 11. The tagged machines: `nerocolonies:machines`

Since 2.0.0, the [machines players tagged](Your-Own-Machines.md), keyed by colony id:

| Field | What it is |
| --- | --- |
| position and block | where the machine stands, and which block it is |
| lines | what to keep in it: an item or a tag, whether it is fuel, how many, and how many stay in storage |
| sides | the side used for inputs, fuel and products |
| switches | whether products are taken out and whether colony power feeds it |
| budget | the most items moved in one colony cycle |

**No player id anywhere.** It does not record who tagged a machine or changed a setting. The store entry is
forgotten with the colony, and the retention sweep drops an entry whose colony has gone.

### 12. The building jobs: `nerocolonies:jobs`

Since 2.0.0, what a colony remembers about its [building jobs](Building-Jobs.md), keyed by colony id:

| Field | What it is |
| --- | --- |
| faction | the faction its goods go to |
| day, deliveries | how many deliveries went out today |
| notices | which of today's notices were done |
| switched off | the jobs switched off in this colony |
| next trip | when the next relic party may leave |

**No player id anywhere.** It does not record who did a notice, chose the faction or switched a job off. The owner's trophies
and standing are never written down. The store entry is forgotten with the colony, and the retention sweep drops an
entry whose colony has gone.

### 13. The own buildings: `nerocolonies:designs`

Since 2.0.0, the [buildings a colony's players designed](Your-Own-Buildings.md), keyed by colony id:

| Field | What it is |
| --- | --- |
| number | the design's number in this colony |
| name | the name of the building |
| use, trade | a home, a workplace and for which trade, or a meeting place |
| levels | one to three building plans: blocks only, packed by Neroland Core |
| retired | whether it was deleted while buildings of it still stood |

**No player id anywhere, and no place.** It does not record who drew a design or where the first house stood. The store
entry is forgotten with the colony, and the retention sweep drops an entry whose colony has gone.

A design somebody **saves** is a file in `nerocolonies/designs` in the world folder, one for each level, with the same
things in it: blocks, name and use. Such a file stays until somebody deletes it from the folder.

### 14. The streets: `nerocolonies:streets`

Since 2.0.0, a colony's [streets, bridges and tram line](Streets-and-Trams.md), keyed by colony id:

| Field | What it is |
| --- | --- |
| middles | the path cells that became a street: how wide each is to be, how wide it is, and whether it was drawn |
| lanes | the cells a street was widened by |
| queue, built | the blocks that are still to be laid and the ones that stand: what each is, where, and which way it faces |
| stops, line | where the tram stops stand, and the track between them |
| own line | whether the stops were chosen by hand |

Positions inside the colony's own claim only. **No player id anywhere.** It does not record who drew a street, set a stop or
rode the tram. How many steps Nerans took on a path, and where the tram is, are memory only. The store entry is
forgotten with the colony, and the retention sweep drops an entry whose colony has gone.

### 15. The Deep Mine: `nerocolonies:mines`

Since 2.0.0, each colony's [mine](Deep-Mine.md), keyed by colony id:

| Field | What it is |
| --- | --- |
| dimension and position | where the shaft is, a block of the colony |
| choices | how deep the next level lies, which ore to look for, and whether the Miners dig |
| progress | how far the shaft and every level are dug, and how many blocks are still to dig after the mine was not loaded |
| finds | caves and crystal pockets that were closed off: where in the mine, which kind, and whether it was opened |

**No player id anywhere.** It does not record who opened the mine, changed it or rode the lift. The store entry is forgotten
with the colony, and the retention sweep drops an entry whose colony has gone.

### 16. What Nerans learned: `nerocolonies:school`

Since 2.0.0, for each colony the [Nerans that learned something](School-and-Masters.md), by the Neran's own entity id:

| Field | What it is |
| --- | --- |
| talent and likes | the trade it has a talent for, and as a child how much it likes each trade |
| wish | the trade chosen for it at the School Board |
| known | the experience it has in trades it learned or left |
| trade and level | what it worked as when it was last seen, so that the colony knows it while it is away |
| mentor | the entity id of the Neran it learns beside |
| mastery | the trades it is a master of |
| lesson, visit | when the last ones were, and how many lessons it had |

**No player id anywhere, and no names.** It does not record who chose what a Neran learns. The row goes when the Neran dies or leaves, the
entry goes with the colony, and the retention sweep drops an entry whose colony has gone.

### 17. The walls: `nerocolonies:walls`

Since 2.0.0, each colony's [walls and alarm bells](Walls-and-Bell.md), keyed by colony id:

| Field | What it is |
| --- | --- |
| walls | the line each wall follows, its grade, where its gates are, and whether it goes round the colony |
| queue, built, leaving | the blocks still to be laid, the ones that stand and the ones to take down: what each is, where, and which way it faces |
| ground | how high the ground was under the wall |
| bells | where the colony's alarm bells stand |

Positions inside the colony's own claim only. **No player id anywhere.** It does not record who drew a wall, rang the bell or
went through a gate. Whether an alarm is on, and why, is memory only. The store entry is forgotten with the colony, and the
retention sweep drops an entry whose colony has gone.

### 18. Visitors: `nerocolonies:visitors`

Since 2.0.0, the [Inn](Visitors-and-the-Inn.md) of each colony, keyed by colony id:

| Field | What it is |
| --- | --- |
| fame | 0 to 100 |
| policy | whether visitors who want to move in ask, just do, or never do |
| next, day, today, payments | when the next visitor comes, and what was left today |
| till | coins that are not paid out yet |
| coins, parcels, came, stayed | sums since the colony was founded |
| guests | for each visitor: its own id, one of the mod's names, its kind, how it came, when it leaves, how happy it is, which buildings it saw, and the trade it offers |

**No player id anywhere.** Visitors are made up by the mod. It does not record who let somebody move in. The entry goes with the colony, and
the retention sweep drops an entry whose colony has gone.

### 19. The access log — optional, off by default

When `accessLogEnabled` is switched on (it is `false` out of the box), a colony records rows of
exactly three things:

- the acting player's existing Minecraft game **UUID**;
- one **action** from a closed list — `found`, `open`, `rename`, `access_grant`, `access_revoke`,
  `owner_change`, `dissolve`;
- a whole-second **timestamp**.

Five of the seven are written today: `rename` and `owner_change` are reserved, and no code path
records them yet.

That is the entire schema. Never a name, never an IP, never chat, and **never coordinates** — rows
are filed under a colony id, which is as precise as the location ever gets.

Its purpose is narrow and worth stating: a shared colony on a multiplayer server occasionally needs
an answer to "who dissolved it?" or "who took my access away?". It is not analytics, it is not a
behaviour record, and it does not exist unless an operator turns it on. Rows are capped at 256 per
colony, expire after `accessLogRetentionDays` (default 7), and go with the colony when it dissolves
— they only ever existed to explain what happened to a colony that still exists.

Putting somebody on the access list writes an `access_grant` row and taking them off writes an
`access_revoke` row, whichever role change caused it. The Chief rank and the Enemy mark themselves
are never logged.

### Nerans

A Neran is an entity in the world, saved with its chunk. It carries its colony id, home and
workplace positions, job, trade and experience, whether it is a founder or a child and when it
arrived or was born, a nine-slot carry inventory, and a name if names are switched on.

The name is drawn from a fixed pool in the language file. It is not a player's name and is not
derived from one. A Neran carries no player id of any kind and is never in scope for an erasure
request.

Guardian wolves and golems carry an entity tag naming their colony id, and nothing else.

### Kept in memory only

Two things are held per player while the server runs and are never written to disk, exported or
logged: which building a member has selected with the Colony Planner, and which colony's needs they
asked to see on screen. Each is forgotten
when they log out, and all of them when the server stops.

Per colony, the [repair](Repairs.md) queue (positions of damaged blocks in the colony's own
buildings, at most 512), where the repair survey has got to and when each work-site ring was last
checked are also memory only: nothing about a player, never saved, forgotten when the colony is
dissolved and when the server stops.

Which goods a Porter is carrying to a Trade Dock, which lanes are being loaded and which carrier a lane
leaves alone for a while (since 1.10.0) are memory only too. The caravans and travellers you see on the road
are a picture of a trip and are never saved.

Who is on a [tour](Colony-Tour.md) of a colony (since 2.0.0), which stop they are at and which Neran guides them, is memory only. It is
forgotten when the tour ends, when the player leaves and when the server stops. The guide and the pin save nothing about it.

What a Neran is making for an [order](Colony-Orders.md), and the plan of the steps (since 2.0.0), are memory only. After a
restart the parts a Neran carried go back to storage and the plan is worked out again.

Per [tended machine](Machine-Tending.md) (since 1.0.0), when an Engineer last tended it, which colony
cycle last served it and how many items moved this cycle are memory only in the same way. So is
[colony power](Colony-Power.md) (since 1.0.0): where each colony's power sources and consumers are and
what each source shared last cycle. So is the list of [colony crops](Colony-Crops.md) (since 1.0.0) a
colony's buildings bring, when a colony last made an [automatic export sale](Export-Sales.md) (since
1.0.0), and the bonus a colony's [morale buildings](Building-Morale.md) give (since 1.0.0).

### What is *not* stored, anywhere

No player names. No IP addresses. No chat. **No player coordinates and no position history** — the
positions in this mod are a colony's beacon and its buildings, which are blocks in the world rather
than facts about a person. No per-player research: research lives on the colony. No record of who
contributed what to a colony's needs, who planned a building or who opened the Gratitude Cache.

## What leaves the server

**No player id is ever sent to a client or a companion app.** A client is sent a colony's *state* —
morale, population, food, stage, needs — the viewer's own role, and three counts: Allies, Chiefs and
Enemies.

There is one case where **names** are sent, and only names: when the colony's view is sent to
somebody who may manage that colony's members — its owner, a Chief, or an operator.

For that viewer the server looks up a current name for each stored id — from the online player list,
or else from the server's own local profile cache, or `?` when it has neither — and includes the
list so the beacon's Roles tab can show who is already a Chief, an Ally or an Enemy. Nobody can be
asked to manage a list they cannot see. The names are not stored by this mod, not logged, and are
replaced by the next update; somebody who stops being a member is sent an empty view, which clears
them. An Ally is never sent them.

Commands never print a name or an id of a member: see [Commands](Commands.md#privacy).

## The boolean-only query surface

Anything outside the privileged server-side path — another mod, a command's suggestion provider, the
link module, a client sync payload — asks its questions through a public API that answers
**`true`/`false`**:

- is this position claimed?
- is a colony's beacon here?
- does a colony with this id exist?
- does this player own this colony?
- may this player act on this colony?
- may this player build here?

**No method on it returns an owner UUID or a player name**, and none ever will. The owner slot exists
so the server can answer "may this person do this?", not so anything can publish who lives where.
Non-identifying colony state — name, morale, population, food — has its own accessors, because that
is what a GUI and a companion app legitimately display.

## Erasure

NeroColonies registers with Neroland Core's shared per-player erasure hook, so one request purges you
across every Nero mod at once.

- **As a player:** `/neroland data eraseme`, or `/nerocolonies data erase`. Both run the same shared
  erasure.
- **As an operator:** `/neroland data erase <uuid>`

The hook is registered **early** — before any colony can exist and ahead of the stores it purges —
because registering late is the classic way an erasure request silently misses a store.

A player can appear in NeroColonies' data four ways, and all four are dealt with:

1. **Access lists.** The UUID is stripped from every colony that carries it.
2. **Chief and Enemy lists.** The UUID is stripped from every list in the roles store.
3. **Access-log rows.** Every row filed against the UUID is deleted, in every colony.
4. **Owned colonies.** Handled per `erasureOwnedColonyPolicy`.

### The owned-colony policy

| Value | Behaviour |
| --- | --- |
| `transfer_to_server` (**default**) | The colony is handed to the server. It keeps running, ownerless, and operators can administer or reassign it. |
| `dissolve` | The colony record is deleted outright, and with it, at once, its goods, its build record, its Chief and Enemy lists, its life record, its path network, its work sites, its wonders (their terraform overlays rolled back), its trade lanes, its orders, its streets and its walls. Goods of other colonies on the way to it turn round. |

**Why transfer is the default.** A colony is frequently shared. Deleting a settlement that three
other players live in because one of them exercised a data-protection right would turn an erasure
request into a griefing tool — and it is not required by either POPIA or the GDPR, which ask that
the *personal data* be erased, not that the world be rearranged. Removing the owner UUID removes the
personal data, and the colony's **name is replaced with a neutral `Colony N`** at the same time,
because a name the owner chose can contain their own name. The colony that remains identifies
nobody.

Under `dissolve` the goods are forgotten rather than dropped: an erasure request can arrive while
the colony's chunk is not loaded, and there is nowhere to drop them.

Worlds from before 0.3 named new colonies `<player>'s Colony`. On the first start after updating, a
one-time pass renames every colony whose name is still exactly its owner's current profile name in
that pattern (and every server-owned colony still in it) to a neutral `Colony N`. It logs a count,
never a name.

**Nothing on the erasure path logs who was erased** — only counts of colonies handled, memberships
removed, Chief and Enemy listings removed and rows deleted.

## Retention

Two mechanisms:

- **NeroColonies' own sweep.** The first time the colony index is read in a server session, and
  then **every hour** while the server runs, it deletes access-log rows older than
  `accessLogRetentionDays` (default 7). The start-of-session pass also removes colony and outpost
  records whose beacon block is gone, and outposts whose parent colony no longer exists, and then
  drops any build record, role lists, life record or path network whose colony no longer exists. It never loads a
  chunk: a colony in an unloaded chunk is left alone entirely, because an absent chunk is not
  evidence of anything.
- **Core's retention sweep.** Core calls the shared erasure hook above for players inactive longer
  than its own `DATA_RETENTION_DAYS` setting, which reaches everything the manual request reaches.

Both log **counts only**, never which colonies or which players.

Role lists have no expiry of their own. They are kept for as long as the colony exists, because the
feature cannot work without them, and no longer.

## Access (export)

```text
/nerocolonies data export
```

returns exactly one player's own colony-related records as JSON and nothing else:

| Field | What it lists |
| --- | --- |
| `owned_colonies` | ids of colonies they **own** |
| `member_of_colonies` | ids of colonies whose access list they are on |
| `chief_of_colonies` | ids of colonies they are a **Chief** of |
| `enemy_of_colonies` | ids of colonies that list them as an **Enemy** |
| `access_log` | their **own** access-log rows: colony id, action, timestamp |

**No other player's UUID appears anywhere in the result.** A member list is never included — the
export tells you which colonies you are in, not who else is.

A companion app shows a player their own colonies and their own role in each, scoped to the asking
player automatically — see [Link module](Link-Module.md).

## Resilience: saved-data recovery

Two layers protect the saved data:

- **One bad entry costs one entry.** Every list in every store loads entry by entry. An entry that
  cannot be read (an item from a mod that has been removed, a malformed id) is skipped and counted
  in the log, and everything else loads normally.
- **An unreadable file is kept.** If a whole file still cannot be read, the recovery guard first
  copies it to `<name>.dat.corrupt-<time>` beside the original, then starts that store empty, so the
  server starts instead of crashing on every load. An operator can repair the copy and put it back.

## Events and broadcasts

Colony food, oxygen, morale, structure and stage threshold crossings are published on Core's event
bus, scoped to a **colony id** and never to a person — a colony id identifies a place. That matters
because the event bus is a broadcast surface any mod can subscribe to. Switch the publishing off with
`thresholdEventsEnabled`.

Messages the colony sends to its own members — a stage reached, a retribution claimed — name the
colony and nobody else.

## Telemetry

Crash reporting is a separate thing entirely, contains no player data, and is opt-out. See
[Telemetry](Telemetry.md).

## See also

- [`PRIVACY.md`](https://github.com/Neroland/nerocolonies/blob/main/PRIVACY.md) — the formal statement
- [Roles and defence](Roles-and-Defence.md) — what the role lists are for
- [Colony basics](Colony-Basics.md) — the colony record in play
- [Commands](Commands.md) — `data export`, `data erase`
- [Link module](Link-Module.md) — the companion-app read path
- [Config](Config.md) — `accessLogEnabled`, `accessLogRetentionDays`, `erasureOwnedColonyPolicy`
