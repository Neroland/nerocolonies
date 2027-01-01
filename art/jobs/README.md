# Job images

Screenshots of building jobs in a real colony, used by the wiki.

```
./gradlew :fabric:26.4.1:checkJobs -PjobMods=<folder>
```

A **local**, opt-in task: it opens a Minecraft window, founds a colony with a building for each of the ten jobs, lets the colony
and then Nerans do them, sends a relic party out and home, and fails if something goes wrong. `<folder>` holds the released
Fabric 26.4.1 jars of NeroMaps, NeroNotes, NeroArcade, NeroLogistics, NeroEvents, NeroFactions, NeroCompanion and NeroTrophies.
Jobs without a building of their own yet use one of NeroColonies' buildings. The pictures go to
`fabric/versions/26.4.1/build/jobs-check/`. Copy the ones to keep here as `nerocolonies_jobs_<name>.png`. They contain no
player names, player chat or other player data.
