# Design images

Screenshots of a colony that builds a house somebody designed, used by the wiki.

```
./gradlew :fabric:26.4.1:checkDesigns
```

A **local**, opt-in task: it opens a Minecraft window, founds a colony, marks a cottage with a Design Book, has the colony
build and upgrade it, and fails if a block or an item too many or too few changes hands. Its pictures go to
`fabric/versions/26.4.1/build/design-check/`. Copy the ones to keep here as `nerocolonies_designs_<name>.png`. They contain
no player names, chat or other player data.
