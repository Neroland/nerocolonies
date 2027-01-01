# Machine tending

Since 1.0.0 a colony can keep machines running. A [mod building](Mod-Buildings.md) can hold its mod's
own machines (an ore processor, a generator, anything with an inventory), and a **tending file** tells
the colony what goes into each machine, what fuel it burns and what comes out. The colony's
**Engineer** carries the items, and the colony cycle moves them directly when no Engineer is at work.

Since 1.14.0 you can have machines you built yourself looked after as well: see
[Your own machines](Your-Own-Machines.md).

This page is for players who see an Engineer in their colony, and for mod and pack authors who want a
colony to run their machines.

## What a player sees

- A building whose machines are tended opens one place for the **Engineer** trade (four at most per
  colony). In the [gallery](Gallery.md) its label has a `Tended machines` line.
- The Engineer walks between the building's machines and colony storage. It takes the inputs and fuel
  a machine is short of, puts them in, takes out what the machine made and carries that to a Storage
  Crate or Colony Depot.
- When storage runs low on an input, the shortfall shows on the colony's
  [needs list](Construction.md#the-needs-list) with the reason `machines`.

Tending only moves items. It never opens a machine's screen, never breaks, replaces or turns a
machine, and never changes its settings. Tending itself does not supply energy; a
colony with a power house shares energy with its machines (see [Colony power](Colony-Power.md)).

## Who does the work

**The Engineer.** It handles one machine at a time, in turn. For each one it:

1. takes from colony storage exactly the inputs and fuel the machine is short of, but only what
   storage holds above each line's reserve;
2. walks to the machine;
3. puts the items in through the faces the machine offers and takes out what the machine made;
4. walks anything it still carries to a Storage Crate or Colony Depot.

A machine that is gone, or that the Engineer cannot reach in time, is given up, and whatever the
Engineer carried goes back to storage. If its work stops part way (night, morale, a lost trade), the
load goes straight back to storage. Goods are never lost or duplicated.

**The colony cycle.** If no Engineer has tended a machine in the last two colony cycles, the colony
cycle makes the same moves itself, straight between storage and the machine. A colony therefore keeps
its machines fed without an Engineer, as long as the beacon's chunk and the machine's chunk are
loaded. An Engineer just does it on foot, where you can see it.

A machine an Engineer has just tended is left alone by the cycle, and an Engineer may take a machine
over from the cycle at any time. Both only move items, against the same budget, so nothing is made twice.

**A budget per machine.** Each machine has a budget, the most items moved in and out of it in one
colony cycle (16 unless the tending file says otherwise). The Engineer and the colony cycle share it.

## Safety

Every access is checked again, every time, before an item moves. Tending touches a block only when all
of these hold:

| Check | So |
| --- | --- |
| The cell is one the finished building's own blueprint placed with that machine's block | A machine you place yourself is only tended with a tag: see [Your own machines](Your-Own-Machines.md) |
| The building belongs to this colony | One colony never reaches into another's building |
| The machine is in the colony's dimension and in a loaded chunk | Tending never loads a chunk |
| The machine is inside the colony's claim | — |
| The block there is still the machine's block | A machine replaced by something else is left alone |
| Its block entity holds items in the ordinary way (a container) | Anything else is left alone |

Items go in and come out only through the faces the machine allows, and only into slots that accept
them. Whatever a machine refuses goes back to storage; an output that storage cannot hold stays in the
machine.

## The tending file

A mod ships one file per group of buildings:

```text
data/<modid>/nerocolonies/tending/<name>.json
```

```json
{
  "buildings": [ "examplemod:relay_post", "examplemod:relay_post_2" ],
  "machines": [
    {
      "block": "examplemod:relay_core",
      "inputs": [ { "item": "examplemod:signal_crystal", "keep": 8, "reserve": 4 } ],
      "fuel": [ { "tag": "minecraft:coals", "keep": 4, "reserve": 2, "face": "side" } ],
      "outputs": [ { "item": "examplemod:signal_dust" } ],
      "budget": 24
    }
  ]
}
```

| Field | Type | Default | Meaning |
| --- | --- | --- | --- |
| `buildings` | list of blueprint ids | — | the buildings whose machines this file tends, 1 to 16, all in the file's own namespace |
| `machines` | list of machine rules | — | 1 to 16 rules, each for a different block |
| `machines[].block` | block id | — | the machine's block, in the file's own namespace or `nerolandcore` |
| `machines[].inputs` | list of stock lines | `[]` | what the machine works on |
| `machines[].fuel` | list of stock lines | `[]` | what the machine burns |
| `machines[].outputs` | list of [item targets](Content-Format.md#item-targets-and-item-amounts) | `[]` | what is taken out; with none listed, anything that is not an input or fuel |
| `machines[].output_face` | `up`, `down` or `side` | `down` | the face outputs come out through |
| `machines[].budget` | integer | `16` | most items moved in and out of one machine in one colony cycle, 1 to 256 (clamped) |
| `machines[].power` | object | none | marks the block as a power source with a `share`; see [Colony power](Colony-Power.md#marking-a-power-source) |

A **stock line** is an item target (`item` or `tag`) plus:

| Field | Type | Default | Meaning |
| --- | --- | --- | --- |
| `keep` | integer | — | how many to keep in the machine, 1 to 256 |
| `reserve` | integer | `0` | how many colony storage keeps back for itself, 0 to 100,000 |
| `face` | `up`, `down` or `side` | `up` for inputs, `side` for fuel | the face the line goes in through |

`side` means any of the four sides. A line is topped up only from what storage holds above its
reserve, and only while the machine has room for it: a machine with one input slot works on one
input at a time, and the others wait until that slot is empty. Each machine block must be placed by every building the file names. The Engineer is added
to the `unlocks` of every tended building when the file loads; the blueprint files themselves do not
change.

A file loads when its namespace is NeroColonies' own or a loaded mod's. A file in an absent mod's
namespace loads nothing; a file in `minecraft` is dropped.

### What is checked

| Problem | Result |
| --- | --- |
| No building, more than 16, a building outside the file's namespace, named twice, not loaded, or already tended by another file | DROPPED |
| No machine, more than 16, the same block twice | DROPPED |
| A machine block outside the file's namespace and `nerolandcore`, or a Storage Crate or Colony Depot | DROPPED |
| A machine that is not placed by every building named | DROPPED |
| A machine with no input, fuel, output or power | DROPPED |
| A `power` share outside 1 to 10,000,000 | DROPPED |
| A `keep` or `reserve` out of range, or an unknown face | DROPPED |
| A `budget` out of range | IGNORED — clamped to 1 to 256 |

Problems show in `/nerocolonies reload-check` like every other content problem
([Content format](Content-Format.md#bad-content-is-never-fatal)).

### Checking before you ship

```text
python3 tools/check_blueprints.py --mod <modid> <blueprint dir>
```

checks the `tending` folder beside the blueprint folder with the same rules, as well as the
blueprints.

## Privacy

Tending stores nothing. What it remembers about a machine (when an Engineer last tended it and how
much moved this cycle) is kept in memory only, holds nothing about any player, and is forgotten when the colony goes or the server stops.

## See also

- [Mod buildings](Mod-Buildings.md) — the buildings that hold tended machines
- [Nerans and professions](Nerans-and-Professions.md#trades) — the Engineer among the other trades
- [Construction](Construction.md#the-needs-list) — the needs list
- [Colony power](Colony-Power.md) — power sources and sharing energy
- [Content format](Content-Format.md) — the other content files
