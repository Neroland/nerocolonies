# Your own machines

Since 1.14.0 a colony can look after machines **you** built. Put a **Machine Tag** on a furnace, and the
colony brings it ore and coal and carries the iron to its storage. Any machine that holds items will do, from
Minecraft or from another mod.

![A furnace, a smoker and a brewing stand, each with a tag turning above it](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/machines/nerocolonies_machines_tags.png)

## Tag a machine

1. Craft a **Machine Tag** from paper, redstone and a copper ingot. You need only one: it is a tool and is never used up.
2. Use it on a machine that stands inside your colony's claim. The colony's Owner and its Chiefs can do this.
3. The settings open. For machines the colony knows they are filled in already, and you are done.

To change the settings, use the tag on the machine again. To take the tag off, sneak and use it, or press
**Take the tag off**. The machine and everything in it stay as they are.

While you hold a Machine Tag, a small tag turns above every tagged machine near you. Its light tells you how the
machine is doing:

| Light | Meaning |
| --- | --- |
| Green | It has what it needs |
| Amber | It waits for something storage does not have, or storage is too full for its products |
| Dark | It is not set up yet, nobody is near, or the server has switched tagged machines off |

## The settings

![The settings of a tagged furnace](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/machines/nerocolonies_machines_furnace.png)

- **Kept in the machine.** One line for each thing the machine works on (**+ Input**) or burns (**+ Fuel**), up
  to eight. The number is how many to keep in the machine: change it with the two buttons (hold Shift for 16),
  or click it to type one. Click the small text below to choose how many of that item always stay in storage for
  the rest of the colony.
- **Input, Fuel and Output.** Which side of the machine is used: top, sides, bottom, or any.
- **Products.** Whether what the machine makes is carried to storage. Switch it off for a machine whose products
  another machine or a hopper takes.
- **Colony power.** Whether the colony's [power buildings](Colony-Power.md) feed this machine. Only for machines
  that run on energy.
- **Suggested settings.** Puts back the usual settings for this machine.

A machine the colony does not know starts empty. Add what it works on and what it burns, and the work begins.

When storage has run out of something, the settings say so, and it is on the colony's
[needs list](Construction.md#the-needs-list) too:

![A smoker that waits for raw food](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/machines/nerocolonies_machines_waiting.png)

## Who does the work

![An Engineer at work between a tagged furnace and a smoker](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/machines/nerocolonies_machines_engineer.png)

An **Engineer** does. The [Planning Hall](Buildings.md) opens one place for an Engineer for every eight tagged
machines, and an Engineer from another building helps as well. They take what a machine is short of out of storage, walk over,
put it in, and carry the products to a Storage Crate or Colony Depot.

No Engineer yet? Then the colony moves the same items by itself, once each colony cycle. Your machines never
stand still because nobody is there to walk. Items are always moved and never copied, and a machine gets no more than its own
limit in one cycle. It is the same work as in [Machine tending](Machine-Tending.md).

Products are everything in the machine you did not list as an input. Inputs are never taken out again.

## Which machines are known

These start with settings that work:

| Mod | Machines |
| --- | --- |
| Minecraft | Furnace, Blast Furnace, Smoker, Brewing Stand (its blaze powder) |
| NeroTech | Ore Processor, Advanced Ore Processor, Fabricator, Nero Generator |
| NeroPower | Radioisotope Generator |
| NeroAgriculture | Galley Stove, Field Generator |
| Nerospace | Nerosium Grinder, Fuel Refinery, Fuel Tank, Combustion Generator |

None of these mods is needed. A machine of any other mod can be set up by hand, and a mod or a data pack can add
settings for it: see [the file](#the-preset-file).

## What cannot be tagged

- Anything outside your colony's claim, and anything another mod protects or keeps locked. A colony never reaches
  into a container that refuses you.
- Chests, barrels, hoppers, shops, lockers and other storage. Put a [Storage Crate](Construction.md) there
  instead, or use a [linked crate](Construction.md#linked-crates).
- Machines in the colony's own buildings. Engineers look after those already.

A colony can have 32 tagged machines. A server can change that, or switch tagged machines off: see
[Config](Config.md#your-own-machines). When a tagged machine is broken or replaced, its tag is gone as well.

## Commands

Everything on the screen can be done with a command too: see [Commands](Commands.md#machines-).

## The preset file

A mod or a data pack can tell the colony how a machine is usually set up:

```text
data/<namespace>/nerocolonies/machine_presets/<name>.json
```

```json
{
  "machines": [
    {
      "block": "examplemod:grinder",
      "inputs": [ { "tag": "nerocolonies:raw_ores", "keep": 16, "reserve": 0 } ],
      "fuel": [ { "tag": "minecraft:coals", "keep": 8, "reserve": 16 } ],
      "input_face": "up",
      "fuel_face": "side",
      "output_face": "down",
      "output": true,
      "power": true,
      "budget": 32
    }
  ]
}
```

| Field | Type | Default | Meaning |
| --- | --- | --- | --- |
| `block` | block id | | the machine |
| `inputs`, `fuel` | list | `[]` | an [item target](Content-Format.md#item-targets-and-item-amounts) with `keep` (1 to 256) and `reserve` (0 to 100,000); eight lines together at most |
| `input_face`, `fuel_face`, `output_face` | `any`, `up`, `side` or `down` | `any` | the side used |
| `output` | boolean | `true` | whether products are taken out |
| `power` | boolean | `true` | whether colony power feeds it |
| `budget` | integer | `32` | the most items moved in and out in one colony cycle |

An entry for a block that does not exist is skipped, so a pack can list machines of mods that may be missing. When
two files name the same block, the one in the machine's own namespace wins.

Two tags help: blocks in `nerocolonies:not_machines` can never be tagged, and the item tags
`nerocolonies:raw_ores` and `nerocolonies:raw_food` are what the furnaces start with.

## Privacy

A tag stores the machine's place, its block and its settings. It does not store who put it there. See
[Data storage](Data-Storage.md).

## See also

- [Machine tending](Machine-Tending.md): machines inside the buildings of other mods.
- [Colony power](Colony-Power.md)
- [Nerans and professions](Nerans-and-Professions.md)
