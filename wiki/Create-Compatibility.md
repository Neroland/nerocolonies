# Create compatibility

NeroColonies ships a small amount of optional data for the
[Create](https://github.com/Creators-of-Create/Create) mod. It is plain data, not code: NeroColonies does not depend
on Create, and nothing changes when Create is not installed.

## What is added

A Create contraption picks blocks up and puts them down somewhere else, block entity data and all. Several
NeroColonies blocks are known to their colony by where they stand, so they are in Create's `create:non_movable`
block tag and contraptions leave them in place:

| Block | Why it stays put |
|-------|------------------|
| Colony Beacon | It is the centre of the colony's claim. |
| Outpost Beacon | It is the centre of the outpost's claim. |
| Colony Depot, Storage Crate | The colony's storage is the boxes it has recorded by position; a moved box would leave its record behind. |
| Colony Oxygen Generator | Generators are filed with the colony's life support by position. |
| Research Station | It researches for the colony whose claim it stands in, and Researchers walk to where it stands. |
| Farm, Hydroponics, Refinery and Fabricator Stations | Job stations are filed on the colony's job board by position, and each Neran remembers the position of the station it works at. |

Habitat blocks, the Needs Board, the Gratitude Cache and the Chief's Planning Table hold nothing tied to their
position and move normally. Moving blocks out of a finished colony building still counts as damage: the colony
notices it and repairs the building from storage, as it does when blocks are broken (see [Repairs](Repairs.md)).

To move a colony block yourself, break it and place it again, like without Create.

NeroColonies adds no Create recipes.

## Versions

Create is available for Minecraft 1.20.1 (Forge, and Fabric through Create Fabric) and 1.21.1 (NeoForge). The tag
file ships in every NeroColonies build; on a game without Create it is simply never read.
