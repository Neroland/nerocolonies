# Your own buildings

Since 1.16.0 your colony can build houses **you** designed. Build a house once, mark it with a **Design Book**, and
the colony can build it again. Nerans live or work in it, repair it and upgrade it like any other building.

![A house the player built, and the same house going up again beside it](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/designs/nerocolonies_designs_building.png)

## Add a building

1. Craft a **Design Book** from a book, a compass and scaffolding. It is a tool and is never used up. The colony's Owner
   and its Chiefs can use it.
2. Build your house anywhere inside the claim.
3. Use the book on two opposite corners. Take in the whole house: the floor is the lowest layer, the roof the highest.
   Small sparks show what you marked.
4. Sneak-use the book on the **front door**. That side is the front.
5. Use the book in the air to open it, go to **New** and press **Read**.
6. Give the building a name, say what it is for, and press **Add**.

To start again, sneak-use the book in the air.

![The New page after a house was read](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/designs/nerocolonies_designs_new.png)

Now it is in the list of your [Colony Planner](Buildings.md#the-colony-planner). Choose it there and place it like any
other building. The colony never builds your designs unless you plan them.

Your own house stays as it is. Reading it takes nothing from it.

## What it is for

| Use | What happens there | What it needs |
| --- | --- | --- |
| Home | Nerans sleep there, one for every bed | A door that opens by hand, and 1 to 24 beds they can walk to |
| Work | One trade of your choice works there | The block that trade works at, if it has one |
| Meeting place | Nerans spend their free time there | Nothing more |

A workplace opens the same places for Nerans as the colony's own building for that trade, and a Farmer or a Miner gets a field or a
quarry beside it as well.

## What the colony checks

The book tells you what is wrong, and lets you add the building when nothing is.

- It stands inside the claim and is not larger than the server allows (24 blocks each way to begin with).
- At least half of the lowest layer is solid floor.
- A Neran can walk in from the front to a place under a roof, and to every bed and work block.
- There is enough light inside that no monsters appear.
- No sand or gravel hangs in the air.
- Every block is one a colony can build with.

Some things can't be copied and are left out: water and lava, item frames and paintings, the words on signs, crops and
saplings, farmland, TNT, spawners, colony beacons, and every block that can't be had as an item. The book says how many blocks it
left out.

**Chests are copied empty.** A design holds blocks only. Nothing that lies in a chest, a furnace or a barrel is ever read.

The lowest layer of a design stands **on** the ground, like the floor of every building of a colony. If you sank your
floor into the ground, the colony's copy stands one block higher.

## What it costs

Every block comes out of colony storage, one for one: a door costs one door, a double slab two slabs, three candles three
candles. Press **Needs** to see the list and what is there already.

![What a cottage needs](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/designs/nerocolonies_designs_needs.png)

Nerans begin once storage holds a start of everything: all of it, or 64 of each kind. Then they pay for each block as they lay
it. When something runs out they wait, do other work, and go on when it is there. What is missing is on the
[needs list](Construction.md#the-needs-list). A building of your own is never built from scrap.

![The finished copy](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/designs/nerocolonies_designs_built.png)

## Levels

A design can have up to **three levels**. Build the better version, mark it, and press **Next level** on the
design. Add it, and the colony upgrades the buildings that stand, one at a time, when it has the materials.

- The next level is the same kind of building with its front on the same side. It can be larger.
- Chests, beds, furnaces and other blocks that hold something must stay where they are, so nothing in them is lost.
- What stays costs nothing. What is taken out goes back to storage.

![The same house after its upgrade](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/designs/nerocolonies_designs_upgraded.png)

**Drop level** takes away the highest level, as long as no building has it.

## Delete a design

Press **Delete** twice. Buildings that stand are not touched: Nerans go on living and working in them, and repair
them. Plans that have not begun are cancelled. When the last of those buildings is gone, the colony forgets the design.

## Share a design

- **Code** copies a share code to your clipboard. A friend opens their own book, presses **Paste code**, looks at
  the building and adds it. Each level has its own code. Very large buildings don't fit into a code; save them as a file.
- **Save** writes the design to a file on the server. Every colony on that server can take it from the **Files**
  page. The files are in the folder `nerocolonies/designs` of the world, and you can copy them to another world.

A code and a file hold the blocks, the name of the building and what it is for. They never hold who made it, where it
stands or what was in its chests. Whatever comes in from a code or a file is checked like a house you marked, and blocks this
server does not have are named.

## Commands

`/nerocolonies designs` does the same without the book's screen. See [Commands](Commands.md#designs-).

## For server owners

| Setting | Default | What it does |
| --- | --- | --- |
| `ownDesigns` | `true` | Whether players can add and plan their own buildings. Buildings that stand keep working when it is off. |
| `designsPerColony` | `16` | The most designs a colony can have. |
| `designMaxSize` | `24` | The longest side of a design, up to 48. `maxBlueprintFootprint` and `maxBlueprintHeight` count as well. |

Pack makers can forbid more blocks with the block tag `nerocolonies:never_in_designs`.

## See also

- [Buildings](Buildings.md)
- [Construction](Construction.md)
- [Repairs](Repairs.md)
