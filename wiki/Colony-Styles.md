# Colony styles

A **building style** changes how a colony's buildings look without changing what they do. A colony
in a frontier style might build its cottages from spruce and stone, while the colony next door keeps
the standard look. Each colony picks its own style, and a server can offer as many as its datapacks
provide.

NeroColonies ships two styles besides the standard look, and datapacks can add more. A style can be
as small as a list of block swaps ("use sandstone wherever the standard look uses stone bricks"), or
you can build a new look in game, save it with a structure block, and say which building it replaces.
No code and no client mod are needed.

## Built-in styles

| Style | Id | Look |
| --- | --- | --- |
| Standard | `nerocolonies:standard` | The buildings as designed |
| Dune Outpost | `nerocolonies:dune_outpost` | Sandstone, terracotta, acacia and jungle timber |
| Void Station | `nerocolonies:void_station` | Deepslate, blackstone, warped timber, soul lanterns and cyan glass |

Both built-in styles are block swaps, so they restyle every building, including buildings another
pack adds, wherever those use the swapped blocks. A server can remove one by shipping an empty file
with the same id, for example `data/nerocolonies/nerocolonies/styles/void_station.json` containing
`{}`: a style that restyles nothing is not offered.

## Choosing a style

The colony's owner or a Chief picks the style. Anyone else can see it but not change it.

- **In the beacon.** The Colony tab has a **Building style** row. The owner or a Chief sees it as a
  button: each click moves to the next style, and after the last it goes back to Standard.
- **By command.** `/nerocolonies colony style list` shows every style the server offers and how many
  buildings each one restyles. `/nerocolonies colony style set <colony> <style>` picks one, and
  `/nerocolonies colony style set <colony> nerocolonies:standard` goes back to the standard look.

**A new style applies to the next building the colony starts.** Buildings that already stand keep
the look they were built in, and so does a building that is under construction. Upgrades keep the
style of the building they upgrade, so a frontier cottage becomes a frontier cottage II.

If a style is removed from the server, its buildings stay as they are, and the colony builds in the
standard look until the style comes back or someone picks another one.

## What a style can change

A style can swap blocks across every building, give single buildings a whole new look, or both. For
each building it restyles, a style replaces:

- the **layout**: which blocks go where, from a structure file or a `palette` and `layers` grid;
- optionally, the **materials** the colony needs to build it.

Everything else comes from the standard building: when the colony may build it, its stage, research,
roles, trades, capacity, upgrades and limits. A restyled cottage houses the same number of Nerans as
a standard one.

**The footprint must stay the same.** A restyled building must keep the standard building's width
(west to east) and depth (north to south), so sites, streets and upgrades still fit. The height may
be different. The [footprint table](#footprints) lists every shipped building's size.

A building that a style does not mention keeps its standard look, so a style can restyle a single
building or all of them.

## Making a style, step by step

This example restyles the Neran Cottage, which is 9 blocks wide and 7 deep, for a datapack with the
namespace `mypack`.

### 1. Build the new look

In a creative world, build the cottage inside a space exactly **9 wide (X) and 7 deep (Z)**. Make the
**south side** the front: that is where the entrance belongs, and it is the side the colony turns
towards the beacon. Leave room inside for the beds and workstations the building needs. Use air for
the inside and the doorway, and `minecraft:structure_void` for any cell the colony should leave alone.

### 2. Save it with a structure block

Place a structure block in Save mode, give it the name `mypack:frontier/cottage`, set the size to
9 by the height you used by 7, and press **Save**. Minecraft writes the file to the world's
`generated/mypack/structures/frontier/cottage.nbt`.

Copy that file into your datapack as:

```text
data/mypack/structure/frontier/cottage.nbt
```

Chest contents and entities in the file are ignored. A chest is built empty.

### 3. Write the style file

Create `data/mypack/nerocolonies/styles/frontier.json`:

```json
{
  "name": "Frontier",
  "description": "Spruce and cobblestone, built to last.",
  "icon": "minecraft:spruce_log",
  "buildings": {
    "nerocolonies:neran_cottage": { "structure": "mypack:frontier/cottage" }
  }
}
```

The style's id is the file path, so this style is `mypack:frontier`.

### 4. Load and check it

Run `/reload`, then `/nerocolonies reload-check`. The report has a **Building styles** line with the
number of styles that loaded, and lists anything it had to skip, with the reason. Then run
`/nerocolonies colony style list` to see the new style, and pick it in a colony's beacon.

## The style file

| Field | Required | Meaning |
| --- | --- | --- |
| `name` | no | The name players see. A translation key or plain text. Without it the key `style.<namespace>.<path>` is used |
| `description` | no | A short description. A translation key or plain text |
| `icon` | no | An item id to show for the style |
| `blocks` | no | Block swaps, from block id to block id, for every building not listed in `buildings` |
| `buildings` | no | A map from a building's id to its new look |

A style needs `blocks`, `buildings` or both. One that restyles nothing is not offered.

Plain text works for `name` and `description` because a server-only datapack cannot ship a language
file. If you ship a resource pack too, use translation keys.

### Block swaps

`blocks` is the quickest way to make a style. Each key is a block the standard buildings use and each
value is the block to use instead:

```json
{
  "name": "Brick Town",
  "blocks": {
    "minecraft:stone_bricks": "minecraft:bricks",
    "minecraft:stone_brick_stairs": "minecraft:brick_stairs",
    "minecraft:spruce_planks": "minecraft:cherry_planks"
  }
}
```

The swap keeps each block's state, so a stair still faces the same way. A state the new block does not
have is ignored. A building's bill of materials is swapped the same way, so a colony in Brick Town is
asked for bricks, not stone bricks. Swaps don't apply to a building that has its own entry in
`buildings`, and that entry decides its look on its own.

The blocks the shipped buildings use are listed in their blueprint files under
`data/nerocolonies/nerocolonies/blueprints/` in the mod jar. Swap only blocks that look right in the
same place: a door for a door, a stair for a stair.

### Whole buildings

Each entry in `buildings` takes the id of a loaded building (see the [footprint table](#footprints))
and one of two layouts:

- `"structure": "<namespace>:<path>"` reads `data/<namespace>/structure/<path>.nbt`, as in the
  example above;
- `"palette"` and `"layers"` describe the blocks as text, exactly like a blueprint. See
  [Content format](Content-Format.md#the-layout).

If you give both, `layers` is used. An entry may also give `"materials"`, a list of
[item targets](Content-Format.md#item-targets-and-item-amounts) that replaces the building's bill of
materials. Without it the standard bill is used, so give one when your look uses quite different
blocks:

```json
"nerocolonies:farm_plot": {
  "palette": { "S": "minecraft:spruce_planks", "D": "minecraft:farmland" },
  "layers": [ [ "SSSSS", "SDDDS", "SDDDS", "SDDDS", "SSSSS" ] ],
  "materials": [ { "tag": "minecraft:planks", "count": 16 } ]
}
```

To restyle a building's upgrades, add an entry for each level: `nerocolonies:neran_cottage`,
`nerocolonies:neran_cottage_2` and `nerocolonies:neran_cottage_3` are three separate buildings.

The id `nerocolonies:standard` is reserved for the standard look and a style file with that id is
skipped.

## When something is wrong

Bad style content never stops the server. `/nerocolonies reload-check` lists what was skipped:

- a building id that is not loaded is skipped, and the rest of the style still loads;
- a look with a different width or depth is skipped, and the message gives both sizes;
- a structure file that is missing, or a look that places no blocks at all, is skipped;
- a block the game does not know is left out of the look, and the report names it;
- a swap to a block the game does not know is reported, and those cells are left empty;
- a style that restyles nothing at all is not offered, and the report says so.

A skipped building simply keeps its standard look in that style.

## Footprints

Width runs west to east and depth north to south. A style must keep both.

| Building | Width × depth |
| --- | --- |
| `amphitheatre` | 27 × 21 |
| `arcology_tower` | 19 × 19 |
| `barracks` | 13 × 7 |
| `canteen` | 13 × 7 |
| `colony_citadel` | 31 × 31 |
| `colossus` | 15 × 13 |
| `crystal_biodome` | 25 × 25 |
| `depot_shed` | 5 × 5 |
| `farm_plot` | 5 × 5 |
| `floating_garden` | 21 × 21 |
| `founders_lodge` | 9 × 6 |
| `golem_forge` | 11 × 9 |
| `granary` | 9 × 7 |
| `grand_archive` | 25 × 19 |
| `grand_bazaar` | 27 × 19 |
| `grand_town_hall` | 23 × 21 |
| `gratitude_cache_pavilion` | 5 × 5 |
| `greenhouse` | 9 × 13 |
| `habitat_pod` | 5 × 5 |
| `harbour` | 25 × 17 |
| `haulers_depot` | 11 × 7 |
| `homestead_farm` | 9 × 9 |
| `hydroponic_spire` | 15 × 15 |
| `kennel` | 9 × 7 |
| `lighthouse` | 11 × 11 |
| `longhouse` | 17 × 7 |
| `lumber_yard` | 9 × 9 |
| `market_square` | 15 × 15 |
| `med_bay` | 11 × 7 |
| `mine_head` | 7 × 7 |
| `needs_board_pavilion` | 5 × 5 |
| `neran_cottage`, `neran_cottage_2`, `neran_cottage_3` | 9 × 7 |
| `nexus_spire` | 21 × 21 |
| `observatory` | 17 × 17 |
| `oxygen_hut` | 5 × 5 |
| `planning_hall` | 11 × 7 |
| `quarry_terrace` | 13 × 11 |
| `research_cabin` | 6 × 6 |
| `sky_bridge` | 31 × 9 |
| `skyport` | 27 × 27 |
| `stables_pasture` | 15 × 11 |
| `toolsmiths_forge` | 11 × 7 |
| `watch_post` | 5 × 5 |
| `watchtower`, `watchtower_2`, `watchtower_3` | 7 × 7 |
| `well_plaza` | 9 × 9 |
| `windmill` | 13 × 9 |
| `workshop_hall` | 15 × 9 |
| `planetary/ember_forge_hall` | 7 × 5 |
| every other `planetary/` building | 5 × 5 |

Every id above is in the `nerocolonies` namespace. A building added by another datapack can be
restyled the same way, by its own id. The planetary buildings' levels II and III come from Nerospace
and are [mod buildings](Mod-Buildings.md): a style in another namespace never restyles them.

## Privacy

A style choice belongs to the colony. NeroColonies does not record who chose it.

## See also

- [Buildings](Buildings.md) — how a colony chooses, places and upgrades buildings.
- [Content format](Content-Format.md) — blueprints, layouts and structure files.
- [Commands](Commands.md) — the full `/nerocolonies` command tree.
