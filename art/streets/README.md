# Street images

Screenshots of a real colony with streets, bridges and a tram, used by the wiki.

```
./gradlew :fabric:26.4.1:checkStreets
```

A **local**, opt-in task: it opens a Minecraft window, founds a town beside a canal and a hill, lets its Nerans build streets, steps, a
bridge and a tram line, rides along, and fails if a Neran or an item goes missing. Its pictures go to
`fabric/versions/26.4.1/build/streets-check/`. Copy the ones to keep here as `nerocolonies_streets_<name>.png`. They contain no
player names, chat or other player data.
