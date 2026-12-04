# Colony power

Since 0.22.0 a colony can share power. A [mod building](Mod-Buildings.md) that holds generators or
storage cells (a power house) can be marked as a **power source** in its mod's
[tending file](Machine-Tending.md#the-tending-file). Once every colony cycle the colony draws a little
energy from each power source and passes it to the energy-using blocks in its other buildings and to its
oxygen generators.

This page is for players who build a power house in their colony, server admins who want to limit
sharing, and mod and pack authors who want their buildings to share power.

## What a player sees

- Energy-using blocks in the colony's other finished buildings (tended machines, life-support buildings
  and so on) and the colony's oxygen generators are topped up from the power house, a little every colony
  cycle.
- `/nerocolonies colony info` lists each power source the colony reached last cycle: its block, how much
  energy it shared and how many blocks that reached, or that it is empty.
- In the [gallery](Gallery.md) a power building's label has a `Shares power` line with each source block
  and its share.

Sharing only adds energy. A colony without a power house, or with sharing switched off, works exactly as
before: life support never waits on it, and nothing is locked behind it.

## How the energy moves

Once each colony cycle, as long as the beacon's chunk is loaded:

1. The colony finds its power sources: every block its own finished power buildings' blueprints placed
   with a block the tending file marks as a power source.
2. It finds its consumers: every block that keeps a block entity in the colony's *other* finished
   buildings (at most 256), and the oxygen generators in its claim. A power building never feeds another
   power building.
3. It asks, without moving anything, how much each source can give (never more than its `share` for this
   cycle) and how much each consumer can take.
4. It takes that much from the sources, in order, and splits it evenly over the consumers that want it. A
   consumer that wants less than its even share leaves the rest to the others; any odd unit goes to the
   first consumers in order.
5. Anything a consumer did not take goes straight back to the source it came from.

A block hands over only so much energy in one go, so the colony repeats this up to 20 times in a cycle,
stopping as soon as nothing moves. The same colony shares the same way on every server.

The whole colony shares at most `colonyPowerPerCycle` energy each cycle (see [Config](Config.md#colony-power)).

## Safety

Every access is checked again, every time, before any energy moves:

| Check | So |
| --- | --- |
| The cell is one the colony's own finished building placed (or an oxygen generator in the claim) | Blocks you place yourself are never drawn from or fed, oxygen generators aside |
| The block is in the colony's dimension and in a loaded chunk | Sharing never loads a chunk |
| The block is inside the colony's claim | One colony never reaches into another's ground |
| The block there is still the block the blueprint placed | A block replaced by something else is left alone |
| The block offers Neroland Core energy (or standard Forge Energy on NeoForge and Forge) on one of its faces | Energy moves only through the faces the block allows |

Oxygen generators are the one kind of block a player places that sharing touches: the colony already
relies on them for [life support](Life-Support.md), and sharing only ever puts energy into them.

The gallery's colony never shares power.

## Marking a power source

A power source is a machine rule in a tending file with a `power` field:

```json
{
  "buildings": [ "examplemod:power_shed" ],
  "machines": [
    { "block": "examplemod:battery", "power": { "share": 4000 } }
  ]
}
```

| Field | Type | Meaning |
| --- | --- | --- |
| `machines[].power` | object | marks the block as a power source |
| `machines[].power.share` | integer | the most energy the colony may draw from one such block in one colony cycle, 1 to 10,000,000 |

A rule may have a `power` field as well as inputs, fuel and outputs (a generator the Engineer keeps fuelled
that also shares power), or only a `power` field (a storage cell). A rule with only a `power` field is not
tended for items, and a file whose rules are all power-only adds no Engineer to its buildings.

All the other [tending file rules](Machine-Tending.md#what-is-checked) apply. A `power` field without a
`share`, or with a `share` outside 1 to 10,000,000, drops the file with a reason in
`/nerocolonies reload-check`. `tools/check_blueprints.py --mod` checks it too.

## Privacy

Sharing stores nothing. What it remembers (where the power sources and consumers of each colony's
buildings are, and what each source shared last cycle) is kept in memory only, holds nothing about any
player, and is forgotten when the colony goes or the server stops.

## See also

- [Machine tending](Machine-Tending.md) — the tending file the `power` field belongs to
- [Mod buildings](Mod-Buildings.md) — the buildings that hold power sources
- [Life support](Life-Support.md) — the oxygen generators sharing can top up
- [Config](Config.md#colony-power) — the two server keys
