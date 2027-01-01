# Visitors and the Inn

Since 2.0.0 people come to see your colony. They stay at the **Inn**, look at what you built, leave something behind and tell others about it.
The happiest ask to move in.

![An Inn at its third level](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/inn/nerocolonies_inn_outside.png)

## The Inn

A Growing colony builds an **Inn** by itself, or you place one with the [Colony Planner](Buildings.md#the-colony-planner). It has beds, a
**Reception Desk** and a place for an **Innkeeper**.

| | Visitors at one time | What a night costs them |
| --- | --- | --- |
| Inn | 3 | 4 coins |
| Inn II | 5 | 6 coins |
| Inn III | 8 | 8 coins |

Visitors are not Nerans. They take no bed in your homes, eat nothing from your storage and never work. They can't be hurt, and nothing of
yours can get lost with them.

## A visit

![A visitor arrives with a cart](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/inn/nerocolonies_inn_arrives.png)

- **They arrive** on foot, with a cart, on the [tram](Streets-and-Trams.md) or with your [traders](Trade-Lanes.md), and go to the desk first.
- **They look round** for two or three days, up to four places a day. New places please them most, and so do better buildings.
- **They sleep** in the Inn at night.
- **They go home** the way they came.

Right-click one to hear how it likes your colony.

![A visitor in the Canteen](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/inn/nerocolonies_inn_eats.png)

## What they like

| In your colony | What they do |
| --- | --- |
| Canteen | Have a meal |
| Market Square, Grand Bazaar, Trade Dock | Shop |
| School, Research Cabin, Observatory, Grand Archive | Look round; scholars like it most |
| Workshop Hall, Toolsmith's Forge, Golem Forge | Look round; artisans like it most |
| Well Plaza, gardens, towers and other sights | Look round |
| Amphitheatre | Listen |

Buildings that other mods add to a colony count too, when you have them. None of these mods is needed.

| Mod | What visitors do |
| --- | --- |
| NeroAgriculture | Eat in the Mess Hall |
| NeroCoasters | Go on the rides of the Fairground |
| NeroArcade | Play in the Arcade Hall |
| NeroCreatures | See the animals of the Menagerie |
| NeroNotes | Listen at the Bandstand |
| NeroEconomy, NeroStorage | Shop at the Trading Post and the Quartermaster's Store |
| Nerospace, NeroShips, NeroDecor, NeroTrees, NeroTrophies, NeroRuins, NeroMaps | See their buildings |

The page **Sights** of the Reception Desk lists what your colony has to offer. A colony with nothing to see bores its guests.

## Fame

A visitor that liked its stay makes your colony more famous, and one that was bored makes it less so. Fame goes from 0 to 100. The most famous
colony gets visitors three times as often, and fame brings new kinds of them:

| Visitor | From fame | |
| --- | --- | --- |
| Traveller | 0 | Likes gardens, views and rides |
| Merchant | 15 | Comes with a cart, likes markets and leaves twice as much |
| Scholar | 30 | Likes schools and archives. A Neran learns a little whenever one comes by |
| Artisan | 50 | Likes workshops, and is the one most likely to stay |

An **Innkeeper** makes every visit a little nicer. Visitors come without one too. A cheerful colony has happy guests from the start, and the
[alarm bell](Walls-and-Bell.md) frightens them: they take shelter in the Inn, and when it rings for too long they go home.

## What they leave

- **With NeroEconomy** visitors pay coins. They go to the colony's owner, like the money from [exports](Exports-and-Outposts.md).
- **Without it** they leave goods in the colony's storage, such as bread, wool, paper, glass and now and then something better. When storage is full the
  gifts wait.

There is a limit for each day, see [Settings](#settings).

## Somebody wants to stay

![The Reception Desk, with a visitor who wants to move in](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/inn/nerocolonies_inn_desk.png)

A very happy visitor may ask to move in. It brings a trade your colony can use, and years of experience in it. It waits two days for an answer.

- Open the Reception Desk and press **Welcome** or **No**. The Owner and the Chiefs can do this.
- It needs a free bed in one of your homes.
- From then on it is a Neran like all the others.

The button at the bottom changes how it goes: **Ask me**, **All welcome** to let everybody move in as soon as there is a bed, or **Nobody**.

## When nobody is there

Visitors also come while you are away. The colony then counts their visits itself, each one once, at the same pace and under the same limit.

## The Reception Desk

Craft it from a book, a gold ingot and five planks. Every member can look. You can build your own inn too: a
[design](Your-Own-Buildings.md) with a desk gives the Innkeeper a workplace, but guests only come to the Inn from the plans.

## Commands

See [Commands](Commands.md#inn). They do the same as the desk.

## Settings

See [Config](Config.md#visitors-and-the-inn). `visitors=false` sends the guests home and keeps the fame.

## Attraction files

`data/<namespace>/nerocolonies/attractions/<name>.json` says what visitors do in one or more buildings:

```json
{
  "does": "ride",
  "buildings": ["nerocoasters:fairground_1", "nerocoasters:fairground_2"],
  "joy": 12,
  "coins": 8,
  "likes": ["traveller"]
}
```

| Field | Required | What it is |
| --- | --- | --- |
| `does` | yes | `eat`, `play`, `ride`, `see`, `listen`, `shop` or `rest` |
| `buildings` | yes | Blueprint ids. Another mod's file may name its own buildings and those of NeroColonies. A building of a mod that isn't there is skipped quietly |
| `joy` | no | How much a visit pleases, 1 to 20; 5 without it |
| `coins` | no | What a visitor leaves there, 0 to 32; 0 without it |
| `likes` | no | The kinds that like it most: `traveller`, `merchant`, `scholar`, `artisan` |

- A building is an Inn when its blueprint has the role `inn`. It needs a Reception Desk and beds inside.
- The Innkeeper is the trade `nerocolonies:innkeeper` with the behaviour of the same name.
- The goods come from the loot table `nerocolonies:visitors/parcel`.
- The record gate `nerocolonies:first_guest` opens for the colony's owner. See [NeroQuests](NeroQuests-Integration.md).

## What is stored

Visitors are made up by the mod. The colony keeps its guests, its fame and sums of what they left. Never anything about a player. See
[Data storage](Data-Storage.md).
