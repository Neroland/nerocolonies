# Export sales

Since 0.24.0 another mod can give a colony a building that sells its export buffer on its own, so the owner
no longer has to walk to the beacon and press **Sell**. A [mod building](Mod-Buildings.md) (a trading
post, say) is named in that mod's **export sales file**; while the colony has one of those buildings
finished, the colony sells part of its export buffer every few colony cycles.

This page is for players who build a selling building in their colony, server admins, and mod and pack
authors who want their buildings to sell a colony's exports.

## What a player sees

- Once a selling building is finished, the colony sells up to that building's `items_per_sale` export
  items every `exportAutoSaleIntervalCycles` colony cycles (60 by default: about five minutes at the
  default `colonyTickIntervalTicks` of 100).
- With several selling buildings the largest `items_per_sale` counts. Two selling buildings sell no faster
  than the best one.
- `/nerocolonies colony info` shows one line while the colony has a finished selling building: how many
  items a sale takes and how often.
- In the [gallery](Gallery.md) a selling building's label has a `Sells exports` line.
- Nobody is messaged when a sale goes through. The beacon's export panel shows what is left in the buffer.

Selling by hand at the beacon works exactly as before, with or without a selling building.

## The same sale as the Sell button

An automatic sale is **the same sale** as the beacon's **Sell** button and `/nerocolonies colony sell`,
only limited to `items_per_sale` items. Everything on [Exports and outposts](Exports-and-Outposts.md#selling)
holds for it:

- it pays the colony's **owner**, and nobody else; a colony without an owner sells nothing;
- it uses the same prices (a NeroEconomy Merchant House bid where there is one, else the export table);
- with NeroEconomy it is paid from the Reserve under the reason `export_sale`, in the same chunks, with the
  same request keys, counted against the same daily budgets;
- without NeroEconomy it is one deposit through Core's currency API, and with no real currency provider
  nothing is sold;
- goods leave the buffer **only** for credits that actually moved. A refused payout (budget spent, Reserve
  low, economy paused) leaves them in the buffer, and the next automatic sale tries again a whole interval
  later;
- the owner does not need to be online.

A selling building adds convenience, not income: there is no price bonus, and it sells nothing the Sell
button would not.

## The export sales file

An export sales file lives at `data/<modid>/nerocolonies/export_sales/<name>.json`, in the mod's own
namespace:

```json
{
  "buildings": [
    { "building": "examplemod:market_1", "items_per_sale": 32 },
    { "building": "examplemod:market_2", "items_per_sale": 64 },
    { "building": "examplemod:market_3", "items_per_sale": 128 }
  ]
}
```

| Field | Meaning |
| --- | --- |
| `buildings` | One to 16 mod buildings of the file's own namespace that sell the colony's exports. Each building may be named by one export sales file only |
| `building` | The mod building |
| `items_per_sale` | The most export items one automatic sale takes while this is the colony's best selling building, 1 to 3456 (the largest export buffer: 54 slots of 64) |

### What is checked

The file is loaded after the blueprints. A file in an absent mod's namespace loads nothing; one in
`minecraft` or `nerocolonies` is dropped. A file is dropped, with the reason in the log and in
`/nerocolonies reload-check`, when it names no building, more than 16, one outside its namespace, one
twice, one with an `items_per_sale` outside 1 to 3456, one that is not a loaded mod building, or one an
earlier export sales file (by file id) already names.

### Checking before you ship

`check_blueprints.py --mod <modid> <blueprints folder>` also checks the `export_sales` folder beside the
blueprints folder, with the Python standard library only.

## Config

| Key | Default | Meaning |
| --- | --- | --- |
| `exportAutoSale` | `true` | `false` turns automatic selling off; selling by hand still works |
| `exportAutoSaleIntervalCycles` | `60` | Colony cycles between a colony's automatic sales, 1 to 10000 |

## Privacy

Export sales store nothing. When a colony last sold on its own is kept in memory only, holds nothing about
any player and is forgotten with the colony and when the server stops. The sale itself is the beacon's
sale: the owner's id goes only to the currency provider, never into a log line, a message or a packet.

## See also

- [Exports and outposts](Exports-and-Outposts.md) — the export buffer and selling by hand
- [Mod buildings](Mod-Buildings.md) — the buildings an export sales file names
- [Colony crops](Colony-Crops.md) and [Machine tending](Machine-Tending.md) — the other files a mod building
  can bring
- [Config](Config.md) — every configuration key
