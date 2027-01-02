# The Deep Mine

Since 2.0.0 the Miners of a colony can dig a real mine under the [Mine Head](Buildings.md): a shaft with a lift you can
ride, and levels with tunnels, timber supports, lamps and track. You say how deep they go and which ore they look for.

![The headframe over the shaft, with its winding wheel](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/mine/nerocolonies_mine_headframe.png)

## Open a mine

1. The colony needs a finished **Mine Head**. Every level of the building will do.
2. Craft a **Mine Desk** from two paper, a coal, four planks and an iron pickaxe, and place it inside the claim.
3. Use it and press **Open a mine**. The colony's Owner and its Chiefs can do this.

The Miners pick a flat, free place beside the Mine Head, build the headframe and start on the shaft. Keep these things in
colony storage:

| Thing | What it is for |
| --- | --- |
| **Mine Supports**, or planks | Frames in the shaft and the tunnels, one for each piece. Five planks make eight supports, so they go further than plain planks |
| Lanterns, torches or coal | One for each lamp |
| Cobblestone or other stone | Closing walls that open into water, lava or a cave. The mine digs up plenty |
| Diamond pickaxes | Only for deep shafts, see below |

What is missing is on the [needs list](Construction.md#the-needs-list).

## The desk

![The Mine Desk of a colony with one finished level](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/mine/nerocolonies_mine_desk.png)

- **Next level.** How deep the next level lies. It moves in steps of 8 blocks and starts at 16. Levels that are there stay, and
  a mine has up to eight.
- **Looking for.** Which ore the Miners follow into the walls. They follow it up to three blocks deep with the first
  Mine Head, four with the second and five with the third. With **Any ore** they take every ore that shows in a wall.
- **Levels.** How far each one is dug.
- **Finds.** Caves and crystal pockets that were closed off. **Explore** has one opened.
- **Stop** and **Dig on.** A stopped mine keeps its lift, and the Miners work in their old quarry.
- **Give up.** Closes the shaft with a stone lid, which takes 9 stone from storage. The headframe goes back to storage and the
  tunnels stay as they are. It is refused while somebody is still below.

![The ores of this world to choose from](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/mine/nerocolonies_mine_ores.png)

Every member can look at the desk. Only the Owner and Chiefs change something.

## How deep and how far

| | Deepest level | Tunnels on each level |
| --- | --- | --- |
| Mine Head | 48 blocks | four, 16 blocks long |
| Mine Head II | 96 blocks | four, 24 blocks long |
| Mine Head III | 160 blocks | four, 36 blocks long |

When the building grows, the tunnels of the chosen level grow with it. Deeper takes more:

- A shaft that goes below 48 blocks wears out a diamond or netherite pickaxe from storage, and below 96 blocks a second one.
- Tunnels below 48 blocks need twice as many supports.
- The mine never leaves the claim, never goes below the world, and never digs up a building, a chest or anything else
  somebody made.

## Down below

![A tunnel with supports, lamps and track](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/mine/nerocolonies_mine_tunnel.png)

Miners ride down, dig a block at a time and bring everything to storage. An **ore cart** rolls to the lift when there is
something to fetch. The cart is only a picture: the goods are in storage from the moment a block is dug, and each block is counted once.

![An ore cart on its way to the lift](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/mine/nerocolonies_mine_cart.png)

![A Miner at a station, in front of a tunnel](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/mine/nerocolonies_mine_work.png)

### The lift

![The cage at the surface](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/mine/nerocolonies_mine_cage.png)

Stand at the shaft and the cage comes. Right-click it to get on. From the top it goes down, from the bottom it goes up, and in between it
goes the way you look: down or up. It stops at every level on the way. Sneak to get off: you
are set down at the nearest stop. The cage has four places.

Nobody gets hurt in the shaft. Whoever falls in is caught by the cage or fetched by it. If the mine is closed or the server stops, everybody is put down beside
the shaft.

### Water, lava and caves

Before a Miner opens a block, the colony looks at every side of it. Where water, lava, loose sand or an open cave is behind the
wall, it is closed with stone from storage first. So a mine stays dry, and nothing walks in from a cave.

A cave or a crystal pocket worth seeing is noted, and the members who are online are told how deep it lies. Press **Explore** at the
desk and the colony opens the wall for you. It stays closed when there is water or lava right behind it. Take a light and a sword
with you: the colony does not clear caves.

![An opened crystal pocket at the end of a tunnel](https://raw.githubusercontent.com/Neroland/nerocolonies/main/art/mine/nerocolonies_mine_find.png)

## When nobody is there

- When the Miners can't get to work, the colony digs on by itself during the day, once each colony cycle. Both do the same work
  from the same place, so nothing is ever paid twice.
- While the mine is not loaded, the colony notes what it would have dug, up to 512 blocks, and digs it when somebody comes back.
- When every level is finished, the mine is stopped, or something is missing, the Miners work in their old
  [quarry](Work-Sites.md) until they can go on. A colony that never opens a Deep Mine keeps its quarry and nothing changes.

A mine is dug by at most `deepMineBlocksPerCycle` blocks in one colony cycle. See [Config](Config.md#the-deep-mine).

## Other worlds and other mods

- On any world, the mine digs through that world's own stone and finds its own ores. The desk lists the ores that
  are there.
- **Drills speed it up.** Put a [Machine Tag](Your-Own-Machines.md) on a drill within 24 blocks of the shaft: NeroTech's Deep Core
  Drill or Drill Derrick, or a Tunnel Bore from Nerospace. Each drill digs two more blocks with every blow, and up to two of them count.

## Commands

See [Commands](Commands.md#mine). They do the same as the desk.

## For pack makers

The ores of the desk are files: `data/<namespace>/nerocolonies/mine_ores/<name>.json`. An ore without any block in the game is
left out.

```json
{
  "icon": "minecraft:raw_iron",
  "blocks": ["#minecraft:iron_ores"]
}
```

| Field | Needed | Meaning |
| --- | --- | --- |
| `icon` | yes | The item shown in the list |
| `blocks` | yes | Blocks and block tags that count as this ore |
| `name` | no | A translation key. Without it the icon's own name is used |

| Tag | What is in it |
| --- | --- |
| block `nerocolonies:mine_ground` | What Miners may dig below ground. It holds `nerocolonies:quarryable` and more |
| block `nerocolonies:mine_ores` | Ores that are taken out of the walls with **Any ore** |
| block `nerocolonies:mine_growth` | Small plants and the like that are simply cleared away |
| block `nerocolonies:crystal_pockets` | What makes a find a crystal pocket |
| block `nerocolonies:mine_drills` | Tagged machines that speed up the digging |
| item `nerocolonies:mine_lights` | What may be used for a lamp |
| item `nerocolonies:deep_mine_tools` | The pickaxes a deep shaft wears out |

Blocks in `nerocolonies:protected` are never dug.

## What is stored

The place of the shaft, the levels, what was found and the choices at the desk, for each colony. Never who opened the mine or changed
it. See [Data storage](Data-Storage.md). The companion app shows the depth and progress only, never a place.
