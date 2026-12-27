# Trade images

Screenshots of a real trade between two colonies, used by the wiki.

```
./gradlew :fabric:26.4.1:checkTrade
```

A **local**, opt-in task: it opens a Minecraft window, founds two colonies, sends one load by caravan and one foraging party,
and fails if an item or a Neran goes missing. Its pictures go to `fabric/versions/26.4.1/build/trade-check/`. Copy the ones to
keep here as `nerocolonies_trade_<name>.png`. They contain no player names, chat or other player data.
