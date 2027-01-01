# The colony tour

Since 2.0.0 a Neran can show you around. Your **guide** walks ahead along the streets and paths, waits when you fall behind and stops at
every building to tell you what it does, who works there and what is going wrong.

![A guide with its pennant at the School, and the panel beside it](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/tour/nerocolonies_tour_stop.png)

## Taking a tour

Open the **Colony Beacon**, go to **People** and press **Take a tour**. Then choose:

| | What you see |
| --- | --- |
| The whole colony | Every kind of place the colony has, 24 stops at most |
| One trade | The buildings where that trade works |
| One mod | Everything another mod adds to the colony |

![The list of tours to choose from](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/tour/nerocolonies_tour_choose.png)

You can also type `/nerocolonies tour` while you stand in the colony. See [Commands](Commands.md#tour-).

If you are not a member, use the beacon and the list opens at once. The owner of the server can switch this off with
[`tourVisitors`](Config.md#the-colony-tour). Somebody on a colony's Enemy list never gets a tour.

## On the way

- Your guide carries a **pennant**, and a **pin** turns above the place you are going to. Only you see the pin.
- The panel tells you where you are, what the place is for, and who works there and what they are doing.
- Press **H** for the next stop, or **Sneak + H** to end the tour. You can change the key in Minecraft's controls.
- Take your time. The guide stops and looks back when you are 12 blocks behind, and goes on when you are close again.
- Cottages and other buildings of one kind are one stop. The panel says how many the colony has.

![The guide waits for somebody who fell behind](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/tour/nerocolonies_tour_waits.png)

The tour starts at the beacon and goes to whatever is nearest next. Besides buildings it stops at the building site, the Pickup Counter,
a tram stop, a gate in the wall and the Alarm Bell. Wonders and buildings of other mods have their own stops.

## What needs attention

Members of the colony also see what is wrong at a stop, in orange:

- materials that a building site waits for;
- a workplace with nobody in it, and the trade it needs;
- a machine that waits for goods or power, cannot empty itself or is not set up;
- broken blocks that wait for repair;
- what the colony is short of, low morale and an alarm, at the beacon.

![A building site that waits for materials](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/tour/nerocolonies_tour_attention.png)

Players who are not members never see this part.

## Who the guide is

Any grown-up Neran with time for it, except a Guard. One Neran guides one player at a time, and goes back to work
afterwards. The colony does its work in the meantime, so nothing is made more slowly.

When everybody is busy, you get the tour without a guide: follow the pin. The same happens when your guide has to go.

![A tour without a guide: follow the pin](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/tour/nerocolonies_tour_alone.png)

## When a tour ends

- after the last stop, or when you end it;
- when you are more than 72 blocks from the next stop for half a minute;
- when nothing happens for five minutes;
- when the [Alarm Bell](Walls-and-Bell.md) rings. No tour starts while it rings;
- when you leave the world or the game.

## The gallery and the demo world

The tour works in the [gallery](Gallery.md), where it shows you one of each building, and in the [demo world](Demo-World.md).

## Settings

`tour` switches tours off. `tourVisitors` decides whether players who are not members can take one. See
[Config](Config.md#the-colony-tour).

## For mod and pack authors

Every building has something to say from its [role](Content-Format.md#roles-unlocks-and-capacity) or the trade it opens. To give a building its
own line, add a file under `data/<namespace>/nerocolonies/tour/`:

```json
{
  "buildings": {
    "examplemod:bakery": "tour.examplemod.bakery",
    "examplemod:bakery_3": "tour.examplemod.bakery_3"
  },
  "roles": { "eat": "tour.examplemod.eat" },
  "trades": { "examplemod:baker": "tour.examplemod.baker" }
}
```

- `buildings`: a blueprint id to its line. Without the number at the end it counts for every level.
- `roles` and `trades`: lines for buildings that have none of their own.
- A line is a translation key, or plain text of at most 200 characters. Write it the way a Neran would say it.
- All three parts are optional, but a file needs at least one of them.

The guide uses the first line it finds: this level, the building, its first trade, its first role. A file in the building's own
namespace comes before any other. A whole tour records the gate `nerocolonies:first_tour` for
[quests](NeroQuests-Integration.md).

## Privacy

Who is on a tour is kept in memory until the tour ends, and nothing about it is saved or logged. See
[Data storage](Data-Storage.md).
