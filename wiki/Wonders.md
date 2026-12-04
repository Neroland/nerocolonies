# Wonders

Since 1.0.0 a colony can raise a **wonder**: a great building that goes up in phases, one phase after
another on the same plot, and does something for the whole colony once each phase stands. NeroColonies
ships the framework and no wonder of its own. Another mod, or a datapack in a loaded mod's namespace,
adds the wonders. Nerospace 2.9.0 adds the first one, the Terraforming Spire.

> **Status:** ships in 1.0.0; built and unit-tested, not yet run in a game client.

## What a wonder is

A wonder is two things:

- an ordinary **upgrade chain** of [blueprints](Content-Format.md#blueprints): phase 1 is a level-1
  blueprint, it upgrades to phase 2, and so on. The colony builds each phase in place of the one before,
  exactly as it upgrades any building;
- a **wonder file** that names those phases, the stage a colony must reach first, the colony types that
  may raise it, and its effect.

At most one of each wonder stands in a colony. A wonder never holds up the rest of the build queue.

## How a colony builds one

Wonder phases follow the same rules as [mod buildings](Mod-Buildings.md#how-a-colony-builds-one):

- **Supply only.** A phase is never built from scrap. It starts only when the whole bill for that phase
  is in the colony's storage.
- **It waits politely.** While a phase waits for its bill, it shows on the beacon's needs list with the
  reason `wonder`, and the colony carries on with other buildings.
- **Stage and type.** The first phase is offered only once the colony has reached the wonder's
  `min_stage` (Thriving unless the file says otherwise), and only to the colony types the wonder lists.
  Each later phase is the upgrade of the one before it, so it follows on its own once its bill is in.
- **The Colony Planner** may place a wonder's first phase by hand, under the same rules: the stage,
  the type, and one per colony.

The gallery shows every loaded wonder in a row of its own, phase by phase. See [Gallery](Gallery.md).

## The terraform effect

A wonder whose effect is `terraform` changes the ground around it, through Nerospace's terraforming
overlay. Without Nerospace the building still stands and still counts, but the effect does nothing.

Each completed phase has a **radius** and an **oxygen relief**:

- **The overlay spreads ring by ring.** Each colony cycle the overlay grows by at most
  `wonderRingStepPerCycle` blocks (2 by default) toward the completed phase's radius. It only grows
  while the wonder's chunk is loaded, and nothing is ever loaded for it. The overlay changes what
  Nerospace reports about the ground (its terraform stage); it places and breaks no blocks.
- **It spreads past the claim.** The overlay reaches each phase's full radius, even beyond the colony's
  own claim. A server can keep it inside the claim by turning off `wonderTerraformPastClaim`. Either way
  it always stops short of every other colony's claim and every other colony's outpost, and pulls back
  at once if a neighbour's claim comes closer.
- **It lifts oxygen demand.** A completed phase lowers the colony's [life support](Life-Support.md#the-demand)
  demand by its relief share. A wonder's final phase may lift all of it: a relief of 1 means the colony
  needs no oxygen at all.

When the wonder's building is gone (the colony is dissolved, the building is removed, or the mod that
shipped the wonder is uninstalled), the colony forgets the wonder and the overlay is rolled back.

## Signals

Each completed phase fires the Neroland Core threshold channel `nerocolonies:wonder_phase` once, with
the number of completed phases as the value and the colony as the scope. It never names a person. See
[NeroQuests integration](NeroQuests-Integration.md#threshold-channels-world-signals).

`/nerocolonies colony info` lists each standing wonder with its phase and how far its overlay has
spread.

## The wonder file

A wonder lives at:

```text
data/<modid>/nerocolonies/wonders/<name>.json
```

```json
{
  "phases": [ "examplemod:beacon_tower_1", "examplemod:beacon_tower_2" ],
  "min_stage": "thriving",
  "colony_types": [ "lunar_outpost" ],
  "effect": {
    "type": "terraform",
    "phases": [
      { "radius": 8, "oxygen_relief": 0.5 },
      { "radius": 24, "oxygen_relief": 1.0, "stage": 3 }
    ]
  }
}
```

| Field | Required | Meaning |
| --- | --- | --- |
| `phases` | yes | The phase blueprints, first to last. Up to 9 |
| `min_stage` | no | The stage a colony must reach before phase 1 is offered. Default `thriving`; never `founding` |
| `colony_types` | no | The colony types that may raise it, as in [Limiting content to colony types](Content-Format.md#limiting-content-to-colony-types). Empty means every type |
| `name` | no | A translation key for the display name. Default `wonder.<modid>.<name>` |
| `effect` | no | The effect. `type` is `terraform`; `phases` holds one step per phase |

Each terraform step:

| Field | Meaning |
| --- | --- |
| `radius` | The overlay radius once this phase stands, 1 to 256 blocks, never smaller than the phase before |
| `oxygen_relief` | The share of oxygen demand lifted, 0 to 1, never smaller than the phase before |
| `stage` | Optional. The terraform stage the overlay reports, 0 to 3. Default: the phase number, at most 3 |

### The rules

A wonder is dropped, with a reason in `/nerocolonies reload-check`, when:

- it is in the `minecraft` namespace (a wonder in a plain datapack namespace, or in a mod that is not
  installed, loads nothing and is skipped quietly);
- it has no phases, or more than 9;
- a phase is outside the wonder's own namespace, is named twice, belongs to another wonder, is not a
  loaded blueprint, has no layout, or is one of the Starter Works;
- the first phase is not level 1, a phase does not upgrade to the next one, or the last phase upgrades
  to anything;
- a phase is narrower or shallower than the phase before it;
- a terraform effect has a different number of steps than phases, or breaks the numbers above.

An effect of a type this version does not know is ignored, and the wonder is raised without it.

Every phase blueprint is a [mod building](Mod-Buildings.md), so it also keeps the purity rule. Check
both before you ship:

```text
python3 check_blueprints.py --mod <modid> <dir>
```

where `<dir>` is your `data/<modid>/nerocolonies/blueprints` folder. It checks the `wonders` folder
beside it too.

## Config

| Key | Default | Meaning |
| --- | --- | --- |
| `wonderTerraformPastClaim` | `true` | Let a terraform wonder's overlay reach past the colony's own claim (never into another claim) |
| `wonderRingStepPerCycle` | `2` | Blocks the overlay spreads per colony cycle, 0 to 16. `0` holds every overlay where it is |

See [Config](Config.md#wonders).

## Privacy

The wonder store, `nerocolonies:wonders`, holds a colony id, a wonder id, a dimension, the position of
the building and two counts. No player data at all. See [Data storage](Data-Storage.md).

## See also

- [Mod buildings](Mod-Buildings.md) — the rules every phase follows
- [Life support](Life-Support.md) — the oxygen demand a wonder lifts
- [Planetary colonies](Planetary-Colonies.md) — terraforming inside a claim
