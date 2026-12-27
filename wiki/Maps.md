# Maps

NeroColonies offers its colonies to any map mod that reads Neroland Core's map registry. It needs no map mod of
its own: with none installed, nothing here runs.

## Who sees what

Every layer shows only the colonies you own or are a Chief or an Ally of, the same colonies the
[link module](Link-Module.md) shows you. An Enemy or a stranger sees nothing of a colony, and the gallery's
sandbox colony is never on a map.

| Layer | Shown by default on | What it draws |
| --- | --- | --- |
| Colony borders | World map and minimap | The claim as a square, named after the colony, and a marker on the beacon |
| Colony buildings | World map | Finished buildings; Storage Crates and Colony Depots for the owner and Chiefs only |
| Colony outposts | World map and minimap | Outpost beacons and their claims |
| Colony paths | World map | The paths the colony has laid, as lines |
| Trade lanes | World map | Lanes between two of your colonies, as lines (since 1.10.0) |

## Colony paths

The paths your Nerans have laid (see [Paths](Paths.md)) are drawn as lines. Touching blocks are joined into a few
lines, kept to their ends and turns, so a long straight road is a single stroke. A colony draws at most 32 lines
and 512 points. Ground that is planned but not laid yet is not drawn. Nothing moves along a path line.

## Trade lanes

A [trade lane](Trade-Lanes.md) is drawn from one beacon to the other, in the direction the goods go. The line moves
while a load is on its way and stands still when the lane is idle or paused. It is marked as blocked when a dock is
missing or no carrier has a route. A load on its way says how many items it holds.

A lane is drawn only when **both** colonies are yours, or have you as a Chief or an Ally, and both are in the same
world. If you belong to just one of the two, the map shows no line, so trading with somebody never tells you
where their colony is, or them where yours is.

## The beacon card

Select a colony's beacon marker and your map shows that colony's summary from the link module: its stage,
population, food, morale, needs and your own role. Membership is shown only as a count. The card offers no
buttons; use the colony beacon in game, or a companion app, to change anything.

## Enemy alerts

When enemies enter a claim, the players who get the "Enemies are inside" alert (the colony's owner and its
access list) also see a located alert on their map, pinned to the colony beacon. It goes away when the last enemy
leaves, or after ten minutes. It says that enemies are inside, never who or how many.

## Privacy

Nothing new is stored for the map. Path lines come from blocks the colony has laid, never from anybody's
movement. Markers, lines, cards and alerts carry no player's name or id. See
[Data storage](Data-Storage.md).
