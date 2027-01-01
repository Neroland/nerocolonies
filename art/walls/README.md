# Wall images

Screenshots of a real colony with a wall, gates, towers and an alarm bell, used by the wiki.

```
./gradlew :fabric:26.4.1:checkWalls
```

A **local**, opt-in task: it opens a Minecraft window, founds a town on a hill, lets its Builders put a wall around it in wood, stone and
alloy, shuts the gates at night and rings the bell, and fails if a Neran can't get through or a block goes missing. Its pictures go to
`fabric/versions/26.4.1/build/walls-check/`. Copy the ones to keep here as `nerocolonies_walls_<name>.png`. They contain no
player names, chat or other player data.
