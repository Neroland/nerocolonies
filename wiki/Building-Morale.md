# Building morale

Since 1.0.0 another mod can give a colony a building that lifts its Nerans' spirits. A
[mod building](Mod-Buildings.md) (a promenade or a park, say) is named in that mod's **building morale
file** with a bonus; while the colony has one of those buildings finished, its morale heads a few points
higher.

This page is for players who build a morale building in their colony, server admins, and mod and pack
authors who want their buildings to raise a colony's morale.

## What a player sees

- Once a morale building is finished, the colony's morale **target** gains that building's `bonus`, in
  morale points on the usual 0 to 100 scale. Morale then moves toward the new target at
  `moraleChangeRate` points per colony cycle, as it always does: it is never snapped.
- With several morale buildings only the **best** bonus counts. Bonuses never add up: three parks cheer a
  colony no more than its best one.
- The bonus is cut to the server's `moraleBuildingBonusCap` (10 by default, the largest bonus a file may
  give).
- Morale stays clamped to 0 to 100. A morale building cannot keep a colony working through a failed life
  support on its own; it is one term of the [morale sum](Colony-Basics.md#morale), next to the research
  morale bonuses.
- `/nerocolonies colony info` shows one line while the colony has a finished morale building: how many
  points it adds, or that building morale is off on this server.
- In the [gallery](Gallery.md) a morale building's label has a `Raises morale` line.

## The building morale file

A building morale file lives at `data/<modid>/nerocolonies/morale/<name>.json`, in the mod's own
namespace:

```json
{
  "buildings": [
    { "building": "examplemod:park_1", "bonus": 2 },
    { "building": "examplemod:park_2", "bonus": 3 },
    { "building": "examplemod:park_3", "bonus": 4 }
  ]
}
```

| Field | Meaning |
| --- | --- |
| `buildings` | One to 16 mod buildings of the file's own namespace that raise morale. Each building may be named by one building morale file only |
| `building` | The mod building |
| `bonus` | The morale points this building adds to its colony's morale target while it is the colony's best morale building, a whole number from 1 to 10. A research `morale_bonus` is 1 to 3 points, for scale |

### What is checked

The file is loaded after the blueprints. A file in an absent mod's namespace loads nothing; one in
`minecraft` or `nerocolonies` is dropped. A file is dropped, with the reason in the log and in
`/nerocolonies reload-check`, when it names no building, more than 16, one outside its namespace, one
twice, one with a `bonus` outside 1 to 10, one that is not a loaded mod building, or one an earlier
building morale file (by file id) already names.

### Checking before you ship

`check_blueprints.py --mod <modid> <blueprints folder>` also checks the `morale` folder beside the
blueprints folder, with the Python standard library only.

## Config

| Key | Default | Meaning |
| --- | --- | --- |
| `moraleBuildingBonus` | `true` | `false` turns building morale off; the buildings still stand and still do whatever else they do |
| `moraleBuildingBonusCap` | `10` | The most morale points a colony's buildings may add, 0 to 10. `0` adds nothing |

## Morale from jobs

Concerts, tournaments and trophies raise morale too, as long as somebody does them: see
[Building jobs](Building-Jobs.md). That is added on top of this bonus and has its own limit, `jobMoraleCap`.

## Privacy

Building morale stores nothing. Which bonus a colony's buildings give is worked out from its finished
buildings, kept in memory only, holds nothing about any player and is forgotten with the colony and when
the server stops.

## See also

- [Colony basics](Colony-Basics.md#morale) — the morale sum and what morale does
- [Mod buildings](Mod-Buildings.md) — the buildings a building morale file names
- [Export sales](Export-Sales.md), [Colony crops](Colony-Crops.md) and [Machine tending](Machine-Tending.md) —
  the other files a mod building can bring
- [Config](Config.md) — every configuration key
