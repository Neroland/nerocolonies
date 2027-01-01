# School and master crafters

Since 2.0.0 the Nerans of a colony learn. Children go to class and grow up with a **talent**, beginners become better beside
a skilled Neran, and the best become **masters** who put their name on what they make.

![A School at its second level](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/school/nerocolonies_school_outside.png)

## The School

A Growing colony builds a **School** by itself, or you place one with the
[Colony Planner](Buildings.md#the-colony-planner). It opens a place for a **Teacher**.

| | Chairs | Places for Teachers | What it adds |
| --- | --- | --- | --- |
| School | 4 | 1 | Lessons, talents and apprentices |
| School II | 8 | 1 | Nerans can become masters |
| School III | 12 | 2 | More chairs |

You can also build your own: [design a workplace](Your-Own-Buildings.md) for the Teacher with a **School Board** on a wall. Every stair
on the same floor that faces the board is a chair.

## A school day

![Children in class with their Teacher](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/school/nerocolonies_school_lesson.png)

- **In the morning** the Teacher goes to the board. Children take the front chairs, and grown-ups who learn another
  trade sit behind them. A lesson takes about half a minute.
- **In the afternoon** each child visits somebody at work and watches for a while.
- For the rest of the day they do what they always did. A lesson or a visit counts once a day.

![Children watch Nerans at work](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/school/nerocolonies_school_visit.png)

## Talents

What a child sees shapes it. A visit makes it like the trade it watched a little more, and so does a lesson in a trade you
chose. When it grows up, the trade it likes most becomes its talent.

- A Neran learns its talent's trade half as fast again.
- It takes up that trade first when a place is free.
- A talent stays for life. A child that saw nothing grows up without one and misses nothing else.

## Learning another trade

Use the School Board, press **Teach** beside a Neran and pick a trade. The colony's Owner and its Chiefs can do this.

![The list of trades to choose from](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/school/nerocolonies_school_trades.png)

- A **child** then hears about that trade in every lesson.
- A **grown-up** keeps working in its old trade and goes to class in the morning. After its first lesson it changes over as soon as
  there is a place. When every place is taken, it changes places with the one who has practised least. It never takes the place of a
  master or of somebody with a talent for the trade.
- It starts with what it learned in class. Every lesson adds to that, up to the third level: the rest is learned at work.
- What it knew of its old trade is kept. If it ever goes back, it goes on where it stopped.

Only trades with a workplace in the colony can be chosen.

## Apprentices

A beginner whose trade has somebody at least two levels further becomes that Neran's **apprentice**. Now and then it walks over and
watches, and it learns twice as fast. Beside a master it learns three times as fast. An experienced Neran has up to two
apprentices, a master up to three.

## Masters

A Neran at the top level of its trade that goes on working becomes a master, once the colony has a School II. With the usual
settings that is at 3,000 points of [experience](Nerans-and-Professions.md#levels). The School Board shows it in gold.

When a master makes a tool, a weapon, a piece of armour or anything else that wears out for an
[order](Colony-Orders.md), the item is **signed**:

- It says who made it. The name is the one the mod gave the Neran. A Neran you renamed with a name tag signs as
  "a master" of its trade.
- It lasts a quarter longer. Before Minecraft 1.20.5 it has Unbreaking I instead.

Things that stack, like planks, bread or iron bars, are never signed, so they still stack.

![The School Board of a colony with masters](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/school/nerocolonies_school_board.png)

## Nobody loses anything

Nerans don't grow old, and nobody forgets a trade. A talent, what somebody knows and the rank of a master stay when the School is
gone, when the Neran is away on an [expedition](Expeditions.md) and when it changes its trade.

## When nobody is there

- When somebody can't get to class, or the School is not loaded, the colony counts the day's lesson at noon and the day's visit in the
  evening. It counts a day once, so nothing is learned twice.
- Lessons need a Teacher in the colony. Without one, children still visit and get a talent, and apprentices still learn.
- Masters sign what the colony makes by itself as well.

## The School Board

Craft it from three planks, three polished deepslate, two paper and a bone meal. It shows every Neran with its trade, its talent,
what it learns and how far it is. Every member can look. It works without a School too, but then there is nothing to choose.

## Commands

See [Commands](Commands.md#school). They do the same as the board.

## Settings

See [Config](Config.md#school-and-masters). `school=false` stops lessons, apprentices and new masters. What the Nerans have learned is kept.

## For pack makers

- A building is a School when its blueprint has the role `school`. It needs a School Board inside.
- The Teacher is the trade `nerocolonies:teacher` with the behaviour of the same name.
- The record gate `nerocolonies:first_master` opens for the colony's owner. See [NeroQuests](NeroQuests-Integration.md).

## What is stored

For each Neran that learned something: its talent, what it likes, what it knows, what it is to learn, its teacher at work and
where it is a master. Never anything about a player. See [Data storage](Data-Storage.md).
