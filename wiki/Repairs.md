# Repairs

Since 1.0.0 a colony looks after what it has built. It notices when a block of one of its buildings
goes missing (a creeper, a fire, a block knocked out by somebody passing through), and its Builders and
Masons put it back, one block at a time, from colony storage. Laid paths, path lights and the fences
round quarries and fields are kept up too.

Self-repair is on by default. A server can turn it off with `selfRepairEnabled` (see
[Config](Config.md#self-repair)).

## How damage is found

Every colony cycle the colony checks part of its finished buildings against their blueprints, in the
[style](Colony-Styles.md) each one was built in:

- It looks at up to `repairSurveyBlocksPerCycle` blocks a cycle (2048 by default), one building after
  another, and picks up where it stopped on the next cycle. A large colony is checked over several
  cycles.
- **Nothing is ever loaded for it.** A building in a chunk that is not loaded is passed over until a
  later round.
- A building being upgraded, and a building whose [plot](Buildings.md#plots) is the active
  construction site, are skipped. So is every block inside the active site.
- The [gallery](Gallery.md)'s sandbox colony is never checked.

A block counts as **damaged** only when the blueprint expects a block there and the cell now holds one
of these:

| Found in the cell | What happens |
| --- | --- |
| The block the blueprint expects, in any orientation or state | Nothing: the cell is sound. |
| Air | Repaired. |
| Fire | Repaired (the fire is put out by the new block). |
| A plant, snow or anything else that gives way | Repaired. |
| A fluid that gives way (water or lava flowing in) | Repaired. |
| **Any other block** | **Left alone for good.** |

That last row is the important one: if you, an ally or the world put a different block in a building
— a window where a wall was, a door, a chest — the colony treats it as a deliberate change and never
"corrects" it. Blocks with contents (chests, furnaces) and protected blocks are never touched.

Damaged blocks wait on the colony's **repair queue**, at most 512 at a time. A queued block that turns
out sound (or that somebody else has changed) leaves the queue on the next check.

## Who repairs

| Trade | When it repairs |
| --- | --- |
| **Builder** | When nothing is under construction, before it lays [paths](Paths.md). |
| **Mason** | When its workshop has no batch to make (see [Nerans and professions](Nerans-and-Professions.md)). |

The Neran picks the nearest queued block whose material is in store, walks to it and puts the block
back — one block per stroke, laid the same way the build loop lays blocks. While it does, its status
symbol is **Repairing** (✚). A block it cannot reach in a while goes to the back of the queue.
Nobody is ever built into: a block waits while anyone stands in its cell.

A repair counts as the Neran's productive work, so a colony that is busy repairing is not also paid
the trade's fallback output for that Neran. The colony cycle itself never repairs; with no Builder or
Mason, damage waits.

## What a repair costs

Every repaired block takes **one item** from colony storage:

1. the building's own blueprint material that the block is (one plank for an oak-plank wall, one
   stone brick for a stone-brick wall), or else
2. one of the block's own item (a stair for a stair, a glass pane for a pane).

A block that has no item of its own is never queued. Nothing is taken until the block is laid.

When a queued block's material is not in store, the block waits and the material shows on the
colony's **Needs** list with the reason *repair* (see [Construction](Construction.md)). Repairs never
cost morale.

## Water and lava

Alongside the block survey, a second pass with the same budget checks each finished building's band —
its footprint and one block round it, up to its height — for water and lava (with `fluidClearingEnabled`
on, the default). What the colony may take away goes on the same repair queue, and the Builders and
Masons clear it one cell per stroke, like any repair but with nothing taken from storage. What counts,
and what is always left (fluid fed from past the band or the claim, other people's waterlogged blocks,
buildings that place fluid themselves), is on [Buildings](Buildings.md#water-and-lava).

To have the colony deal with existing water and lava at once, an owner, a Chief or an operator can run
`/nerocolonies colony clearfluids` standing in the claim: it queues every such cell round the colony's
finished buildings (in loaded chunks, up to the queue's 512). Nothing is removed by the command itself;
the Builders and Masons do the work. See [Commands](Commands.md#colony-clearfluids).

## Paths and lights

- A little of the colony's laid [path](Paths.md) is checked every cycle. A path cell that was dug up
  or turned back into plain ground, and is still ground a path may go on, is put back on the list of
  path cells to lay; the Builders lay it again the normal way. Anything else (a block built on it, a
  pit, a building sited over it) and the colony forgets it.
- A path light that no longer stands leaves the colony's list of lights, so the Lamplighter sets it
  again (from storage, as always).

## Work-site rings

A working [quarry or field](Work-Sites.md) whose ring loses a fence post or a corner light is fenced and
lit again by its own Miner or Farmer, as low-priority work between digging or farming. The ring is
checked at most once a colony cycle, and only when the missing post or light could be set again now
(the cell is free and the item is in store). A dug-out quarry is never fenced again. Animal pens were
already kept whole before 1.0.0.

## Checking on repairs

`/nerocolonies colony repairs`, standing in the claim, tells the colony's members how many blocks are
queued and how many of them wait for materials. Counts only. See [Commands](Commands.md).

## What is stored

Nothing. The repair queue, the survey's position and the ring checks are memory only; after a restart
the survey finds the damage again. Nothing about a player is read or kept. See
[Data storage](Data-Storage.md).
