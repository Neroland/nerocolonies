# Expeditions

A colony with a [Trade Dock](Trade-Lanes.md#the-trade-dock) can send a few of its Nerans out into the wild. They pack
food and a tool, stay away for a while and come home with what they found.

**They always come home.** Nobody gets lost, hurt or left behind on an expedition. Only the finds are up to luck.

## Sending one

Right-click the Trade Dock and open the **Expeditions** tab. Pick the kind of trip and how many should go. The colony's
owner, its Chiefs and operators can send one.

| Expedition | Takes | Food for each Neran | Tool | Brings back |
| --- | --- | --- | --- | --- |
| Forage | Half a day (10 minutes) | 2 | Any axe | Wood, food, leather, string |
| Prospect | Three quarters of a day (15 minutes) | 3 | Any pickaxe | Ores, coal, redstone, gems |
| Survey | A full day (20 minutes) | 4 | A compass | Emeralds, gold, pearls, books, rare metals |

The food and the tool come out of colony storage when the party leaves. The tool comes back a tenth more worn, and it
never breaks on a trip. A compass does not wear at all.

![The Expeditions tab with two Nerans out on a foraging trip](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/trade/nerocolonies_trade_expedition_away_screen.png)

## Who goes

- The party is at least 2 Nerans. A level I dock can send 2, level II 3 and level III 5.
- At least 2 grown-up Nerans always stay at home, so the smallest colony that can send a party has 4.
- Children and Guards never go.
- Nerans without a trade go first, then the least experienced. Your founders are the last to be asked.
- A colony has one expedition out at a time.

While they are away the Nerans still belong to the colony and keep their places in it, but they do no work. They
keep their name, trade and experience, and each of them comes back with 20 more experience in their trade.

If the colony is not loaded when a party is due, they wait and walk in as soon as somebody is near again.

## Relic trips

Since 1.15.0 a building of another mod can send parties out for **relics**, without a Trade Dock. It takes a day, a
lantern and 4 food for each Neran. Parties set off by themselves. See [Building jobs](Building-Jobs.md#relic-trips).

## What they find

Every Neran searches for themselves. The larger the weight, the more often an item comes up.

### Forage

Each Neran brings 2 or 3 finds from this list.

| Item | Amount | Weight |
| --- | --- | --- |
| Oak log | 4–10 | 20 |
| Spruce log | 4–10 | 14 |
| Sweet berries | 3–8 | 14 |
| Birch log | 4–8 | 12 |
| Apple | 2–4 | 12 |
| String | 2–5 | 10 |
| Leather | 1–4 | 10 |
| Pumpkin | 1–3 | 8 |
| Brown mushroom | 2–4 | 7 |
| Honeycomb | 1–3 | 6 |
| Cocoa beans | 2–5 | 5 |

### Prospect

Each Neran brings 2 or 3 finds from this list.

| Item | Amount | Weight |
| --- | --- | --- |
| Coal | 4–10 | 20 |
| Raw iron | 3–7 | 20 |
| Raw copper | 4–10 | 16 |
| Redstone dust | 3–8 | 10 |
| Raw gold | 1–4 | 8 |
| Lapis lazuli | 3–7 | 8 |
| Raw Nerosium | 1–3 | 8 |
| Raw Ferronickel | 1–3 | 7 |
| Amethyst shard | 2–5 | 6 |
| Diamond | 1 | 2 |

### Survey

Each Neran brings 1 or 2 finds from this list.

| Item | Amount | Weight |
| --- | --- | --- |
| Emerald | 1–4 | 14 |
| Gold ingot | 2–5 | 14 |
| Nether quartz | 4–10 | 12 |
| Ender pearl | 1–2 | 10 |
| Glowstone dust | 3–8 | 10 |
| Book | 1–3 | 10 |
| Nero Alloy Ingot | 1–3 | 10 |
| Blaze powder | 1–3 | 8 |
| Raw Iridium | 1–2 | 5 |
| Diamond | 1–2 | 5 |

### A rare find

Each party can also bring back one special item. The chance is 5% for every Neran on a forage or prospecting trip and
15% for every Neran on a survey, up to 75%.

| Item | Amount | Weight |
| --- | --- | --- |
| Void Crystal | 1–2 | 14 |
| Starsteel Ingot | 1–3 | 14 |
| Iridium Ingot | 1–3 | 14 |
| Golden apple | 1–2 | 10 |
| Speed Module | 1 | 8 |
| Efficiency Module | 1 | 8 |
| Name tag | 1 | 8 |
| Range Module | 1 | 6 |
| Capacity Module | 1 | 6 |
| Netherite scrap | 1 | 6 |
| Totem of undying | 1 | 3 |
| Heart of the sea | 1 | 3 |

The finds are put on the dock and go into colony storage. If storage is full they wait on the dock until there is
room.

### Changing the finds

The lists are ordinary loot tables, so a datapack can replace them: `nerocolonies:expedition/forage`,
`expedition/prospect`, `expedition/survey` and `expedition/rare`.

## Settings

| Setting | Default | What it does |
| --- | --- | --- |
| `expeditions` | `true` | Whether new expeditions can leave. Anybody already away still comes home |
| `expeditionLengthPercent` | `100` | How long trips take, from 5 to 1,000 percent |

Both are the server's. See [Config](Config.md#trade-lanes-and-expeditions).

## See also

- [Trade lanes](Trade-Lanes.md) — the Trade Dock and trade between colonies
- [Nerans and professions](Nerans-and-Professions.md) — trades and experience
- [Link module](Link-Module.md#section-expeditions) — expeditions in a companion app
