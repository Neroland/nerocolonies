# Height images

Screenshots of real colonies on a hill and at the foot of a cliff, used by the wiki.

```
./gradlew :fabric:26.4.1:checkHeights
```

A **local**, opt-in task: it opens a Minecraft window, founds one colony on a hill and one below a cliff, lets their Builders build in the
valley and on top of the cliff, and fails if nothing is built there or no Neran gets up. Its pictures go to
`fabric/versions/26.4.1/build/heights-check/`. Copy the ones to keep here as `nerocolonies_heights_<name>.png`. They contain no
player names, chat or other player data.
