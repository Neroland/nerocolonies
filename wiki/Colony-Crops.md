# Colony crops

Since 0.23.0 another mod can teach a colony's Farmers to grow its crops. A [mod building](Mod-Buildings.md)
(a seed nursery, say) is named in that mod's **crops file**; while the colony has one of those buildings
finished, its Farmers sow the listed seeds from colony storage in the outer ring of their fields, harvest
them when they are ripe and put the harvest in colony storage, exactly as they do with wheat.

This page is for players who build a crops building in their colony, server admins, and mod and pack
authors who want their crops grown by colonies.

## What a player sees

- Once a crops building is finished, the outer ring of the colony's big enough fields (see
  [Work sites](Work-Sites.md)) is sown with the resource seeds you put in colony storage, one seed per
  cell. The cells inside the ring, around the water, always grow food.
- A ring cell takes a resource crop only while a seed for one is in storage. With no resource seed it
  grows food, so a colony never goes hungry for its resource crops.
- Ripe resource crops are harvested and the cell is replanted with the same crop. What the crop drops goes
  to colony storage, seeds included, so a crop that gives its seed back keeps itself going.
- When storage holds none of the seeds and none is growing in a ring cell, the
  [needs list](Construction.md#the-needs-list) asks for the crop's `keep` (reason **Crops**).
- `/nerocolonies colony info` lists each colony crop: its seed, how many are in storage and the smallest
  field level it is sown in.
- In the [gallery](Gallery.md) a crops building's label has a `Colony crops` line.

Nothing else changes. A colony without a crops building farms exactly as before, and no colony crop is
ever needed for a stage, a building or anything else.

## Which cells

A field's **resource cells** are the cells on the edge of its planted area:

| Field level | Field | Planted cells | Resource cells |
| --- | --- | --- | --- |
| 1 | 9 × 9 | 80 | 32 |
| 2 | 11 × 11 | 120 | 40 |
| 3 | 13 × 13 | 168 | 48 |

A crop is sown only in fields of its `min_field_level` and up (3 unless the file says otherwise), so by
default only a building's fully upgraded field grows resource crops. A field's level follows its building's
level. With `workSitesEnabled` off a Farmer's own field counts as level 1, and the needs list does not ask
for resource seeds.

After a harvest:

- a resource crop on a ring cell of a field it may grow in is replanted with its own seed (from the
  Farmer's pocket first, then storage);
- a resource crop anywhere else is not replanted, and the cell is sown again later;
- a food crop on a ring cell gives way to a resource crop when a seed for one is in storage; otherwise it
  is replanted as before.

## Land rules

Colony crops follow the same rules as every other crop a Farmer handles: only inside the claim, only in
the colony's own fields, and never a block with a block entity. A crops file may only name plain crop
blocks (a crop block with no block entity), and the game drops a file that names anything else. A crop
counts as ripe when it reaches its last growth stage, the same check as for wheat.

## The crops file

A crops file lives at `data/<modid>/nerocolonies/crops/<name>.json`, in the mod's own namespace:

```json
{
  "buildings": [
    "examplemod:seed_house_1",
    "examplemod:seed_house_2",
    "examplemod:seed_house_3"
  ],
  "crops": [
    { "seed": "examplemod:star_seed", "crop": "examplemod:star_crop", "min_field_level": 3, "keep": 16 }
  ]
}
```

| Field | Meaning |
| --- | --- |
| `buildings` | One to 16 mod buildings of the file's own namespace that bring these crops. Each building may be named by one crops file only |
| `crops` | One to 16 crops |
| `seed` | The seed item a Farmer plants, in the file's own namespace |
| `crop` | The crop block the seed grows into, in the file's own namespace. It must be a plain crop block with no block entity |
| `min_field_level` | The smallest field level whose ring takes this crop, 1 to 3. Optional, default 3 |
| `keep` | How many seeds the needs list asks for when storage holds none and none is growing, 1 to 256 |

### What is checked

The file is loaded after the blueprints. A file in an absent mod's namespace loads nothing; one in
`minecraft` or `nerocolonies` is dropped. A file is dropped, with the reason in the log and in
`/nerocolonies reload-check`, when:

- it names no building, more than 16, one outside its namespace, one twice, one that is not a loaded mod
  building, or one an earlier crops file (by file id) already names;
- it lists no crop or more than 16, a seed or crop block outside its namespace, the same seed or crop block
  twice, a `min_field_level` outside 1 to 3 or a `keep` outside 1 to 256;
- a seed is not an item in the game, or a crop block is not a plain crop block in the game.

### Checking before you ship

`check_blueprints.py --mod <modid> <blueprints folder>` also checks the `crops` folder beside the
blueprints folder, with the Python standard library only. It cannot see the game's registries, so whether
the seed is an item and the crop block a plain crop is checked only when the game loads the file.

## Privacy

Colony crops store nothing. Which crops a colony grows is worked out from its buildings and kept in
memory only; it holds nothing about any player and is forgotten with the colony and when the server stops.

## See also

- [Work sites](Work-Sites.md) — the fields the crops grow in
- [Nerans and professions](Nerans-and-Professions.md) — the Farmer
- [Mod buildings](Mod-Buildings.md) — the buildings a crops file names
- [Construction](Construction.md#the-needs-list) — the needs list
- [Machine tending](Machine-Tending.md) — the other file a mod building can bring
