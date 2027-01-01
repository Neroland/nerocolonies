# Colony orders

Since 1.13.0 you can ask a colony to make things. Place an order at an **Order Board**: make 16 iron pickaxes, or keep 64
planks in stock. The colony works out every step, Nerans of the right trades fetch the parts and make them, and finished
goods wait for you at a **Pickup Counter**.

![An Order Board and a Pickup Counter](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/orders/nerocolonies_orders_board_and_counter.png)

## Getting started

1. Craft an **Order Board** and place it anywhere in the colony's claim.
2. Craft a **Pickup Counter** and place it in the claim too. It is optional: without one, finished goods go to storage.
3. Have at least one building that makes things (see [What each building makes](#what-each-building-makes)).
4. Use the board, press **New order**, pick an item and a number, and choose **Make once** or **Keep in stock**.

| Block | Recipe |
| --- | --- |
| Order Board | iron, paper, iron / planks, paper, planks / iron, nothing, iron |
| Pickup Counter | three wooden slabs / planks, a Barrel, planks / planks, iron, planks |

A colony may have several boards and counters. Every board shows the same orders, and every counter hands out the same
goods.

## The Order Board

![The Order Board's screen with its orders](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/orders/nerocolonies_orders_board_screen.png)

Each row is one order, and the colony works on them from top to bottom. The Owner and Chiefs can place, change, move and
cancel orders. Every other member can look.

| Kind of order | What happens |
| --- | --- |
| **Make once** | The colony makes that many **new** ones, even if storage already has some, and lays them on the Pickup Counter. The order then goes away |
| **Keep in stock** | The colony makes more whenever storage holds fewer than the number. The goods stay in storage, and the order stays |

**New order** lists everything your colony can make right now, with how many are in stock. Type to search.

![Picking what the colony should make](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/orders/nerocolonies_orders_picker_screen.png)

### How an order stands

| The board says | What it means |
| --- | --- |
| In the works | A Neran is making it, or a part of it |
| Waiting for a free Neran | Everything is there, and the next free Neran of the trade takes it |
| Parts are missing | The colony has too few of something that none of its buildings can make. The row names it |
| In stock | There are as many as you asked for |
| No building here can make this | The building that made it is gone, or its mod is |
| The Pickup Counter is full | Somebody has to take the finished goods first |
| Waiting for power | The recipe needs energy, and the colony has none to share |

What is missing also goes on the colony's [needs list](Construction.md#the-needs-list), with the reason `orders`.

## The Pickup Counter

![Finished goods on the Pickup Counter](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/orders/nerocolonies_orders_pickup_counter.png)

The counter shows what is waiting on it. Use it to take the goods; every member may. What does not fit in your inventory
stays there. A comparator reads how many kinds of goods are waiting.

Breaking a counter loses nothing. If it was the last one, the goods go to colony storage.

## What each building makes

| Building | Trade | Makes |
| --- | --- | --- |
| Founder's Lodge | Builder | the basics: torches, sticks, chests, ladders, furnaces |
| Lumber Yard | Forester | planks, stairs, slabs, fences, gates, doors and other goods of wood |
| Mill | Miller | bread, sugar, paper, bone meal, hay bales and dyes |
| Windmill | Farmer | bread, sugar, paper and bone meal |
| Canteen | Cook | meals: bread, cakes, pies, stews and cooked meat |
| Mason's Yard | Mason | bricks, cut and smooth stone, glass and smelted stone |
| Toolsmith's Forge | Toolsmith | tools, weapons, armour and metal goods |
| Workshop Hall | Builder | lights, furniture, rails, redstone parts and the blocks of a colony |
| Research Cabin, Observatory, Grand Archive | Researcher | paper, books, bookshelves and maps |

A building opens places for the trade that makes things in it. Steps may go from one building to the next: a Forester cuts
the planks, and the Toolsmith turns them into a sword. Other mods can add lists for their own buildings; see
[The making file](#the-making-file).

## How the work is done

A free Neran of the trade takes the parts of one batch from storage, walks to its workplace, works on it, and carries the
result to the counter or to storage. Its name tag says "Making an order". Ordinary work goes on between batches.

**Orders go on without you.** When no Neran of a trade does a step, because nobody is nearby or every place is empty, the
colony does it itself on its next [colony cycle](Colony-Basics.md). A step is never done twice.

**Nothing is free and nothing is lost.** Parts leave storage before the work begins, and they go back if the order is
cancelled, the building goes, or the Neran has to stop. What a recipe leaves behind, such as an empty bucket, goes to
storage.

### What orders leave alone

Orders use only what the colony can spare. They never touch:

- the materials of the building under construction and of waiting [repairs](Repairs.md);
- the food for the next colony cycles;
- a little stock the other trades work from: 16 each of wheat, seeds, carrots and potatoes, 8 sugar cane, 4 bone meal;
- damaged, enchanted or renamed items.

Goods in [linked crates](Construction.md#linked-crates) count as stock and are used as parts.

## Commands, the app and settings

- `/nerocolonies orders` does everything the board does: see [Commands](Commands.md#orders).
- The [companion app](Link-Module.md#section-orders) shows your orders, and its actions place and cancel them.
- `colonyOrders`, `ordersPerColony` and `orderMaxCount` are on [Config](Config.md). With `colonyOrders` off, work on orders
  stops, orders are kept, and waiting goods can still be taken.

## The making file

For mod and pack authors. A **making file** says what the Nerans of one trade can make in some buildings:

```text
data/<namespace>/nerocolonies/making/<path>.json
```

```json
{
  "buildings": ["examplemod:circuit_shop", "examplemod:circuit_shop_2"],
  "trade": "nerocolonies:engineer",
  "crafts": ["examplemod:machine_frame", "#examplemod:cables"],
  "smelts": ["examplemod:steel_ingot"],
  "makes": [
    {
      "inputs": [
        { "item": "examplemod:copper_plate", "count": 2 },
        { "tag": "c:dusts/redstone" }
      ],
      "output": { "item": "examplemod:circuit", "count": 1 },
      "energy": 400
    }
  ]
}
```

| Field | Type | Default | What it does |
| --- | --- | --- | --- |
| `buildings` | list of blueprint ids, 1 to 32 | required | Where the work is done. Each is a building of the file's own namespace, or one of NeroColonies' own |
| `trade` | profession id | required | Who does it. The buildings open places for this trade, so their blueprints do not have to |
| `crafts` | list of item ids or `#tags`, up to 512 | none | Results of **crafting** recipes |
| `smelts` | list of item ids or `#tags`, up to 512 | none | Results of **furnace** recipes. Fuel comes out of storage |
| `makes` | list of recipes, up to 256 | none | Recipes the file spells out, such as those of a machine |

`crafts` and `smelts` name results only. What they cost is read from the server's recipes, so a pack that changes a recipe
changes the colony's cost with it.

A recipe in `makes` has 1 to 8 `inputs`, each an [item target](Content-Format.md#item-targets-and-item-amounts) with a
`count` of at most 64, one `output` with a count of 1 to 64, and an optional `energy`. Energy is paid for each run from the
colony's [shared power](Colony-Power.md).

**Items that are not in the game are skipped without a word**, in all three lists, so one file can name things of other
mods. A building that is not loaded is left out with a note in the log.

A file is dropped, with the reason in the log, when it:

- names no building, more than 32, one twice, or one of another mod;
- lists nothing to make, or more than a list may hold;
- has a recipe without an input, one that uses what it makes, or a count or energy out of range;
- is in the `minecraft` namespace, or names no building that is loaded.

Several files may name the same building, and each adds to what it makes. NeroColonies' own files are in
`data/nerocolonies/nerocolonies/making/`; a datapack can replace any of them with a file of the same name.

`/nerocolonies orders makes` lists what the colony you stand in can make, which is the quickest way to check a file.

## See also

- [Buildings](Buildings.md): every building and the trades it opens
- [Nerans and professions](Nerans-and-Professions.md): the people who do the work
- [Trade lanes](Trade-Lanes.md): keeping another colony stocked
- [Mod buildings](Mod-Buildings.md): buildings from other mods
