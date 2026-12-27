# Trade lanes

Two colonies can help each other out. Link them as **sister colonies**, tell the first one what the second should
always have, and Nerans load the goods at a **Trade Dock** and send them over by caravan, train, ship or rocket.

![A caravan and an expedition party on the road in front of a full Trade Dock](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/demo/nerocolonies_demo_trade.png)

## Quick start

1. Give both colonies a Trade Dock. A colony builds one by itself from the Settled stage, or you can place it with the
   Colony Planner, or craft the block.
2. Right-click the dock of the first colony, open the **Colonies** tab and link the second colony by its name.
3. Open a lane to it.
4. Add an order, for example *keep 256 bread there*.

![The Lanes tab of a Trade Dock, with one order and a load on its way](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/trade/nerocolonies_trade_lanes_screen.png)

That is all. When the other colony has less than 256 bread and yours can spare some, a load goes out.

## Sister colonies

A link needs both sides to agree. If you own both colonies, or are a Chief of both, they are linked at once.
Otherwise the other colony gets a request, and its owner or a Chief accepts or turns it down at their own dock. Either
side can end a link at any time. A colony can have up to 16 links.

Only the owner and Chiefs (and operators) may change links, lanes, orders and prices. Allies can look.

A sister colony is a trading partner and nothing more. Being linked gives nobody a role in the other colony, no
access to its storage and no view of where it is.

## The Trade Dock

The Trade Dock is a building that upgrades in place twice. Its level decides how much it can do:

| Level | From stage | Lanes | Stacks in one load | Largest [expedition](Expeditions.md) |
| --- | --- | --- | --- | --- |
| I | Settled | 1 | 4 | 2 Nerans |
| II | Growing | 2 | 8 | 3 Nerans |
| III | Thriving | 4 | 16 | 5 Nerans |

You can also craft the **Trade Dock** block and place it inside your claim. A dock placed by hand works as level I. It
takes four iron ingots, a lantern, a Storage Crate and three smooth stone slabs:

| | | |
| --- | --- | --- |
| Iron ingot | Iron ingot | Lantern |
| Iron ingot | Storage Crate | Iron ingot |
| Smooth stone slab | Smooth stone slab | Smooth stone slab |

A colony uses its best finished dock building first. The pile on the dock shows how busy it is. Breaking the block
loses no goods.

## Lanes and orders

A **lane** runs one way, from the colony that opened it to one sister colony. For goods in both directions, open a
lane at each end. One lane can carry up to 8 orders.

An **order** says how many of one item the other colony should have, up to 9,999. Every colony cycle your colony looks
at what the other one has in storage and on its dock, and at what is already on its way, and loads what is missing. It
never sends more than that.

The lane's **reserve** (64 to begin with) is what your colony always keeps of each item. It only sends what is above
the reserve.

[Porters](Nerans-and-Professions.md#trades) carry the goods from storage to the dock. If no Porter has touched a load
for half a minute, the colony loads it a stack at a time by itself. A load leaves when it holds everything ordered,
when it is full, or after a minute of waiting for more. A lane has at most two loads on their way at once.

You can pause a lane whenever you like. Goods that wait on the dock go back into storage; goods on the road still
arrive.

## What the dock tells you

| The lane is | What it means |
| --- | --- |
| Idle | The other colony has everything it should have |
| Loading | Goods are being put on the dock |
| Under way | A load is on the road |
| Paused | Somebody paused it, or the server turned trade off |
| Short of a dock | One of the two colonies has no Trade Dock, or the dock's level allows fewer lanes |
| Without a route | No carrier can go between the two colonies |
| Out of spare goods | Your colony has nothing above the reserve to send |
| Waiting for the price | The other colony pays less than you ask |
| Unpaid | A load arrived and the other colony's owner cannot pay for it yet |

## Who carries the goods

The colony picks the best carrier that reaches both ends. Another mod's line comes first and the caravan is the
fallback, so lanes work with NeroColonies alone.

| Carrier | Needs | Reaches |
| --- | --- | --- |
| **Caravan** | Nothing | Colonies in the same world, up to `caravanMaxDistance` blocks apart (6,000 by default). A cart takes at most 8 stacks |
| **Train** | [NeroLogistics](https://github.com/Neroland/nerologistics/wiki) 0.20.0 or newer | Colonies that each have a station on the same line |
| **Ship** | [NeroShips](https://github.com/Neroland/neroships/wiki) 0.1.0-beta.25 or newer | Colonies with a berth on the route of a ship that is open to visitors |
| **Cargo rocket** | [Nerospace](https://github.com/Neroland/nerospace/wiki) 2.24.0 or newer | Colonies that each have a Cargo Pad set to Public, on other planets too |

Colonies in two different worlds need a carrier that can cross over: a cargo rocket, or a starship.

**The caravan** walks at `caravanSpeed` (4 blocks a second by default), and never takes less than 20 seconds. In rain
the trip takes a fifth longer, in a thunderstorm half as long again. That is all the weather does: a caravan is never
robbed and never loses anything. When you are nearby you can see the cart and its Nerans on the road. They are only a
picture of the trip, so the goods arrive even where nobody is looking.

![A caravan on its way: one Neran pulls the cart and one walks behind it](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/trade/nerocolonies_trade_caravan.png)

If a carrier brings a load back undelivered, the goods come home and the lane tries another carrier for the next ten
minutes.

## Prices

Colonies with the same owner always trade for free. Between two owners the sender can ask a price per item, and the
receiver sets the most it will pay. Both start at 0, so goods are free until somebody asks for money.

- If the receiver pays less than you ask, the lane waits.
- If it pays enough, it pays exactly the price you asked, from the receiving owner's balance to yours, when the goods
  arrive.
- If the money is not there, the goods wait on the dock for up to three Minecraft days (an hour of play). After that they are sent back.

Prices need a mod that adds a real currency, such as [NeroEconomy](https://github.com/Neroland/neroeconomy/wiki).
Without one every lane is free.

## When something goes wrong

Goods are always in exactly one place, and nothing is thrown away.

| What happens | Where the goods go |
| --- | --- |
| The other colony's storage is full | They wait on its dock and go in as room appears |
| You close a lane or end a link | What is on your dock goes back into storage. A load on the road still arrives |
| The dock is gone | Goods waiting for a lane go back into storage, and the lane waits for a new dock |
| No carrier can go any more | The same. The lane starts again when a route is back |
| The other colony is dissolved | Loads that have not left turn round. A load already on the road comes to you as soon as it arrives there |
| Your colony is dissolved | What is on its dock goes into its storage first and is handled with the rest of its goods |
| Nobody is near your colony | It stands still like the rest of the colony. Loads keep travelling and are taken in when you are back |

## How is this different from an outpost?

An [outpost](Exports-and-Outposts.md#outposts) belongs to one colony. It is a small work site nearby, has no people or
storage of its own to speak of, and its goods go straight to the parent. A trade lane joins two whole colonies, each
with its own people, storage, stage and perhaps its own owner, over any distance a carrier can cover.

## Settings

| Setting | Default | What it does |
| --- | --- | --- |
| `tradeLanes` | `true` | Turns trade lanes on or off. Goods already on their way still arrive |
| `tradeLanesPerColony` | `4` | The most lanes one colony may run, whatever its dock allows |
| `caravanMaxDistance` | `6000` | The longest walk for a caravan, in blocks. `0` turns caravans off |
| `caravanSpeed` | `4.0` | How fast a caravan walks, in blocks a second |

All of them are the server's. See [Config](Config.md#trade-lanes-and-expeditions).

## Privacy

Trade data is about colonies: which are linked, what they ordered and what is on the way. It never says which player
set something up, and a colony's position is never shown to the other side. See [Data storage](Data-Storage.md).

## See also

- [Expeditions](Expeditions.md) — the other thing a Trade Dock does
- [Buildings](Buildings.md) — the three Trade Docks
- [Maps](Maps.md#trade-lanes) — your lanes on a map
- [Link module](Link-Module.md#section-trade) — your lanes in a companion app
- [Commands](Commands.md) — the same things from chat
