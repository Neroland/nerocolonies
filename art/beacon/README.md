# Beacon images

Screenshots of the Colony Beacon's five stages, its three lights, its Colony tab and the border of a claim, used by the wiki.

```
./gradlew :fabric:26.4.1:checkBeacon
```

A **local**, opt-in task: it opens a Minecraft window, founds a colony, takes its beacon through every stage and light and shows the
border, and fails if one of them doesn't appear. Its pictures go to `fabric/versions/26.4.1/build/beacon-check/`. Crop the ones to
keep and put them here as `nerocolonies_beacon_<name>.png`. They contain no player names, chat or other player data.
