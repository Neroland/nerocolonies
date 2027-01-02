# Configuration

Every NeroColonies setting, in `config/nerocolonies.properties`. The file is written on first launch
with each key at its default and a comment describing it, and it is hot-reloadable with
`/neroland config reload`.

**Every gameplay key is server-authoritative**: the server decides and clients are told. The one
exception is `telemetryEnabled`, which is client-local — anonymous crash reporting is a personal
opt-out that a server must never force on or off.

Several keys keep the word "colonist" from before the colony's people were called Nerans. The names
have not changed, so existing config files carry over.

## Crash telemetry

| Key | Type | Default | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- |
| `telemetryEnabled` | boolean | `true` | **no** — client-local | Send anonymous, NeroColonies-only crash reports (Sentry, EU servers): stack trace, mod/MC/loader/OS/Java versions, your other installed mods, this mod's config, an anonymous per-launch session marker. No IP, username, UUID, world data, colony ownership or chat; file paths scrubbed of your account name. **On by default**; set `false` in `config/nerocolonies.properties` to opt out of all of it. See [Telemetry](Telemetry.md) and [`PRIVACY.md`](https://github.com/Neroland/nerocolonies/blob/main/PRIVACY.md). Read once at bootstrap, so a change takes effect on restart. |

## Claims and caps

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `maxColoniesPerPlayer` | integer | `3` | 0–64 | yes | How many colonies one player may own at once. `0` disables founding new colonies. |
| `maxColoniesTotal` | integer | `200` | 1–10,000 | yes | Server-wide colony cap. The safety net behind the per-player cap; also bounds how much work the colony tick can ever create. |
| `claimRadius` | integer | `48` | 8–512 | yes | Beacon claim radius in blocks. `RANGE` upgrade modules add to this per colony, and so does the growth bonus (`growthMaxClaimBonus`). |
| `minColonySpacing` | integer | `192` | 0–8,192 | yes | Minimum distance between two colony beacons in the same dimension. A placement inside this radius is refused with a translated message rather than silently allowed. |

## Population and performance

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `colonistsPerColony` | integer | `48` | 0–256 | yes | Population cap per colony. Housing capacity can never raise the roster above this. The default leaves room for the Metropolis stage thresholds. |
| `founderColonistCount` | integer | `2` | 0–8 | yes | Nerans that arrive with a newly placed colony beacon. They exist without housing (they are what builds the first housing) but still count toward `colonistsPerColony` and `maxLoadedColonists`. `0` disables founders, which also means autonomous construction never starts until you build housing by hand. |
| `maxLoadedColonists` | integer | `300` | 0–5,000 | yes | Global cap on Nerans across all colonies. |
| `colonyTickIntervalTicks` | integer | `100` | 20–12,000 | yes | How often a colony runs its cycle: food, population, trades, production, construction and morale. Colonies are staggered across this interval so N colonies never tick on the same game tick. |
| `colonyTickBudgetMs` | integer | `5` | 1–200 | yes | Millisecond budget for colony processing per game tick. The remainder of a batch is deferred to the next tick rather than blowing the tick time. |
| `aiActiveRadius` | integer | `64` | 0–512 | yes | Distance from an owner or access-list member within which Nerans act at full rate. Beyond it Nerans start new walks far less often, but a walk already under way always finishes. Production carries on regardless. |
| `fixedTimeIsDay` | boolean | `true` | — | yes | In dimensions with no day/night cycle, whether Nerans keep a working day (`true`) or stay home as if it were always night (`false`). |
| `debugFastGrowth` | boolean | `false` | — | yes | **Testing only — leave off.** Runs colony cycles and housing sweeps five times as often and places four times as many blocks per construction cycle, so a test world reaches later stages quickly. |
| `housingScanIntervalTicks` | integer | `600` | 100–24,000 | yes | How often the claim is rescanned for housing blocks to recompute capacity and comfort. |

## Offline catch-up

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `catchUpMaxHours` | integer | `24` | 0–720 | yes | Cap on the offline window a colony catches up on when its chunk reloads. `0` disables catch-up entirely. |
| `catchUpEfficiency` | double | `0.5` | 0.0–1.0 | yes | Multiplier applied to what a colony ate and to the construction credit it earned while away. See [Colony basics](Colony-Basics.md#while-nobody-is-there-the-offline-catch-up) for what catch-up covers. |

## Life support and food

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `foodPerColonistPerCycle` | integer | `1` | 0–64 | yes | Rations eaten per Neran per colony cycle. `0` makes colonies never hungry. |
| `oxygenMbPerColonistPerCycle` | integer | `20` | 0–10,000 | yes | Millibuckets of oxygen gas burnt per Neran per colony cycle to hold life support. |
| `oxygenGeneratorEnergyPerTick` | long | `40` | 0–1,000,000 | yes | Energy per tick the colony oxygen generator draws while running. |
| `oxygenGeneratorAirRadius` | integer | `16` | 0–64 | yes | Radius in blocks of the breathable air a Colony Oxygen Generator supplies to players in a world that needs life support. `0` turns the air off. |
| `oxygenGeneratorAirMbPerRefresh` | integer | `40` | 0–16,000 | yes | Millibuckets of oxygen a Colony Oxygen Generator burns every 40 ticks to keep its air up. A generator in a colony's claim keeps 1,000 mB back for life support. |
| `lifeSupportGraceTicks` | integer | `1200` | 0–72,000 | yes | How long life support stays DEGRADED before it is considered FAILED. Failure drives morale decay; it never kills a Neran. |

## Morale

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `moraleBase` | double | `50.0` | 0–100 | yes | Morale baseline before any weighted term is applied. |
| `moraleWeightHousing` | double | `20.0` | 0–100 | yes | Weight of the housing-comfort term in the morale sum. |
| `moraleWeightFood` | double | `20.0` | 0–100 | yes | Weight of the food-stock term in the morale sum. |
| `moraleWeightLifeSupport` | double | `30.0` | 0–100 | yes | Weight of the life-support term in the morale sum. |
| `moraleWeightCrowding` | double | `15.0` | 0–100 | yes | Weight of the overcrowding penalty in the morale sum. |
| `moraleWeightHazard` | double | `10.0` | 0–100 | yes | Weight of the planet-hazard penalty in the morale sum. Only ever non-zero when a planet mod is installed and reports a hazardous planet. |
| `moraleChangeRate` | double | `2.0` | 0.01–100 | yes | Points morale moves toward its target per colony cycle. Morale is never snapped. |
| `moraleWorkStopThreshold` | double | `20.0` | 0–100 | yes | Below this morale jobs halt and Nerans idle. Nerans are never removed. |
| `moraleMinMultiplier` | double | `0.25` | 0.0–1.0 | yes | Output multiplier floor at zero morale. Production is a curve down to this, not a cliff. |
| `moraleBuildingBonus` | boolean | `true` | — | yes | Whether a colony's finished [morale buildings](Building-Morale.md) raise its morale target. `false` turns building morale off. |
| `moraleBuildingBonusCap` | integer | `10` | 0–10 | yes | The most morale points a colony's buildings may add to its morale target. Only the best morale building counts, never a sum. `0` adds nothing. |

## Jobs and exports

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `jobSlotsPerColony` | integer | `4` | 0–64 | yes | Base number of simultaneously worked job slots per colony. Research raises it. |
| `jobBaseRateMultiplier` | double | `1.0` | 0–100 | yes | Global scalar on every job's production rate. |
| `exportBufferSlots` | integer | `18` | 1–54 | yes | Slots in the beacon's export buffer. Overflow blocks further export production rather than voiding items. |
| `exportValueMultiplier` | double | `1.0` | 0–1,000 | yes | Scalar on the credits paid when an export entry is sold from the export table. Not applied to a NeroEconomy market bid. |
| `exportPayoutChunk` | integer | `1000` | 1–1,000,000 | yes | With NeroEconomy, the largest single payout an export sale is split into. Keep it at or below NeroEconomy's `siblingMaxSinglePayout`; a larger value is halved automatically when refused. |
| `exportAutoSale` | boolean | `true` | — | yes | Whether a colony with a finished [selling building](Export-Sales.md) sells its export buffer on its own. `false` turns it off; selling by hand still works. |
| `exportAutoSaleIntervalCycles` | integer | `60` | 1–10000 | yes | Colony cycles between a colony's automatic export sales. |
| `stageRewardCredits` | integer | `0` | 0–1,000 | yes | One-off credit reward to the owner when a colony reaches a new stage. Needs NeroEconomy; `0` turns it off. |

## Autonomous construction

See [Construction](Construction.md) for what these actually govern.

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `constructionEnabled` | boolean | `true` | — | yes | Whether colonies build their own structures from the datapack blueprints. `false` leaves every structure to the player; nothing else changes. |
| `constructionBlocksPerCycle` | integer | `2` | 0–64 | yes | Blocks a colony places per colony cycle while building, before the growth and Builder multipliers. Deliberately small: a colony growing visibly over minutes reads as a colony, one that snaps into existence reads as a command block. |
| `constructionUnsuppliedFactor` | double | `0.25` | 0.0–1.0 | yes | Build-rate multiplier while a structure's materials are **not** in colony storage — the Nerans fabricate from scrap instead, for free but slowly. Put the materials in storage and the same build runs at full speed. `0` means an unsupplied colony never builds at all. Does not apply to the Starter Works of a Founding colony, which always wait for materials. |
| `constructionRequiresColonist` | boolean | `true` | — | yes | Whether a colony needs at least one living Neran to build. This is a roster check, not a proximity one: block placement is colony-cycle logic and never depends on a Neran actually reaching the site. |
| `maxConcurrentBuilds` | integer | `3` | 1–8 | yes | Buildings a colony may build at once. It keeps one site going per Neran with the Builder trade, never fewer than one and never more than this. The next building in the queue starts only once every building already under way has been started. See [Construction](Construction.md#several-sites-at-once). |
| `maxAutoStructures` | integer | `12` | 0–128 | yes | Structures a Founding or Settled colony will build for itself. The cap is doubled at Growing, tripled at Thriving and quadrupled at Metropolis. Each blueprint also carries its own smaller `max`. Hand-placed plans and upgrades are not stopped by it. |
| `buildHeightAbove` | integer | `32` | 4–128 | yes | Blocks above the beacon a colony may build. Never more than 4 in a world with a ceiling, such as the Nether. |
| `buildHeightBelow` | integer | `32` | 4–128 | yes | Blocks below the beacon a colony may build. Never more than 4 in a world with a ceiling. |

## Stages, growth and breeding

See [Progression](Progression.md) for the stages and the growth formula.

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `stageGrowingPopulation` | integer | `6` | 1–1,000 | yes | Nerans a Settled colony needs (with `stageGrowingStructures`) to become Growing. |
| `stageGrowingStructures` | integer | `6` | 1–1,000 | yes | Finished structures a Settled colony needs (with `stageGrowingPopulation`) to become Growing. |
| `stageThrivingPopulation` | integer | `16` | 1–1,000 | yes | Nerans needed to become Thriving. |
| `stageThrivingStructures` | integer | `14` | 1–1,000 | yes | Finished structures needed to become Thriving. |
| `stageMetropolisPopulation` | integer | `32` | 1–1,000 | yes | Nerans needed to become a Metropolis. Keep it at or below `colonistsPerColony`, or the stage cannot be reached. |
| `stageMetropolisStructures` | integer | `24` | 1–1,000 | yes | Finished structures needed to become a Metropolis. |
| `growthMaxBuildMultiplier` | double | `3.0` | 1.0–20.0 | yes | Ceiling of the construction-speed curve. A new colony builds at about 1×; a large one approaches this. |
| `growthMaxClaimBonus` | integer | `32` | 0–512 | yes | Ceiling of the claim-radius bonus a colony earns as it grows, in blocks. Applies from the Growing stage, and never extends a claim into a neighbouring colony's. |
| `breedingEnabled` | boolean | `true` | — | yes | Whether Growing colonies with spare food and beds have children. Arrivals continue either way. |
| `breedingBaseChance` | double | `0.08` | 0.0–1.0 | yes | Chance per colony cycle of a birth for a large colony when conditions allow. A small colony gets a quarter of it, rising with size. |
| `breedingSurplusCycles` | integer | `10` | 1–1,000 | yes | Cycles of food for the whole colony that must be in the food stock before a birth is possible. |
| `immigrationIntervalCycles` | integer | `6` | 1–1,000 | yes | Once a colony is Growing and breeding is on, a newcomer arrives only every this many colony cycles, so free beds go mostly to children. `1` means an arrival every cycle, as before Growing. |
| `breedingMoraleFloor` | double | `50.0` | 0–100 | yes | Morale a colony needs before children are born. |
| `childGrowthDays` | integer | `2` | 0–100 | yes | In-game days a child Neran takes to grow up and take a trade. `0` means grown at once. |

## Buildings and land

See [Buildings](Buildings.md).

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `maxBlueprintFootprint` | integer | `32` | 4–48 | yes | Largest footprint, on either axis, the colony will choose to build or let a member plan. Bigger blueprints are skipped. |
| `maxBlueprintHeight` | integer | `40` | 4–64 | yes | Tallest blueprint the colony will choose to build or let a member plan. Taller ones are skipped. |
| `landClearingEnabled` | boolean | `true` | — | yes | Whether a colony clears natural blocks (tag `nerocolonies:clearable`) from a building site. Drops go to colony storage. It never touches `nerocolonies:protected`, a block with a block entity, or another finished structure. |
| `fluidClearingEnabled` | boolean | `true` | — | yes | Whether a colony takes water and lava away from its buildings: the footprint and one block round it, up to the building's height, inside the claim only. Sites are cleared as they are built; finished buildings through the repair queue (needs `selfRepairEnabled`) and `/nerocolonies colony clearfluids`. A building whose blueprint places fluid keeps it, and fluid fed from past the margin or the claim is left. See [Buildings](Buildings.md#water-and-lava). |
| `maxConcurrentPlans` | integer | `4` | 0–16 | yes | How many hand-placed building plans a colony may have queued at once. `0` stops new plans being queued. |

## Wonders

See [Wonders](Wonders.md#the-terraform-effect). Both keys only matter with Nerospace installed and a
terraform wonder standing.

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `wonderTerraformPastClaim` | boolean | `true` | — | yes | Whether a terraform wonder's overlay may reach past the colony's own claim. It never enters another colony's claim or outpost either way. |
| `wonderRingStepPerCycle` | integer | `2` | 0–16 | yes | Blocks a terraform wonder's overlay spreads per colony cycle. `0` holds every overlay where it is. |

## Colony power

See [Colony power](Colony-Power.md).

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `colonyPowerSharing` | boolean | `true` | — | yes | Whether colonies share energy from their power sources with their other buildings and oxygen generators. |
| `colonyPowerPerCycle` | integer | `200000` | 0–100000000 | yes | The most energy one colony shares in one colony cycle, over all its power sources. `0` stops sharing. |

## Linked crates

See [Linked crates](Construction.md#linked-crates).

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `linkedCrates` | boolean | `true` | — | yes | Whether a colony counts and takes from other mods' crates that touch one of its Storage Crates or Colony Depots. `false` makes it use its own storage only. |

### The Deep Mine

See [The Deep Mine](Deep-Mine.md).

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `deepMine` | boolean | `true` | — | yes | Whether colonies can dig Deep Mines. `false` sends the Miners back to their quarries. Mines that are there stay, and their lifts keep running. |
| `deepMineBlocksPerCycle` | integer | `48` | 1–256 | yes | The most blocks a colony digs in its mine in one colony cycle. |
| `deepMineMaxDepth` | integer | `160` | 16–320 | yes | The deepest level, in blocks below the ground. The level of the Mine Head counts as well. |

### Visitors and the Inn

See [Visitors and the Inn](Visitors-and-the-Inn.md).

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `visitors` | boolean | `true` | — | yes | Whether visitors come to a colony with an Inn. `false` sends the guests home and keeps the fame. |
| `visitorInterval` | integer | `12000` | 600–240000 | yes | Ticks between two visitors for a colony nobody has heard of. The most famous one gets them three times as often. |
| `visitorDailyCoins` | integer | `200` | 0–100000 | yes | The most coins all visitors of one colony leave in one day, as money or as goods. `0` means they pay nothing. |
| `visitorsMoveIn` | boolean | `true` | — | yes | Whether a happy visitor may ask to stay for good. Each Inn also has its own switch. |

### School and masters

See [School and master crafters](School-and-Masters.md).

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `school` | boolean | `true` | — | yes | Whether Nerans have lessons, learn beside each other and become masters. `false` stops all of it; what they have learned is kept. |
| `masteryPracticePercent` | integer | `300` | 100–2000 | yes | How much experience makes a master, in percent of what the highest level of its trade takes. |
| `signedBonusPercent` | integer | `25` | 0–200 | yes | How much longer an item signed by a master lasts, in percent. Before Minecraft 1.20.5 anything above 0 is Unbreaking I. `0` leaves only the signature. |

### The colony tour

Since 2.0.0. See [The colony tour](Colony-Tour.md).

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `tour` | boolean | `true` | — | yes | Whether players can be shown around a colony by a guide. |
| `tourVisitors` | boolean | `true` | — | yes | Whether players who do not belong to a colony can take its tour too. They never see what needs attention. Enemies of the colony can never take it. |

### Your own machines

See [Your own machines](Your-Own-Machines.md).

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `playerMachines` | boolean | `true` | — | yes | Whether a colony looks after machines that players built inside the claim and put a Machine Tag on. `false` leaves every tag in place but moves nothing in or out of those machines. |
| `maxTaggedMachines` | integer | `32` | 1–256 | yes | The most machines players may tag in one colony. Lowering it takes no tag off. |

### Your own buildings

See [Your own buildings](Your-Own-Buildings.md).

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `ownDesigns` | boolean | `true` | — | yes | Whether owners and Chiefs can add their own buildings with a Design Book and plan them. Buildings that stand keep working when it is off, and designs can still be saved and deleted. |
| `designsPerColony` | integer | `16` | 1–64 | yes | The most designs a colony can have. Lowering it deletes none. |
| `designMaxSize` | integer | `24` | 5–48 | yes | The longest side of a design, in blocks. `maxBlueprintFootprint` and `maxBlueprintHeight` count as well. |

### Building jobs

See [Building jobs](Building-Jobs.md).

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `neranJobs` | boolean | `true` | — | yes | The jobs that buildings of other mods give Nerans. `false` switches all of them off. |
| `jobMoraleCap` | integer | `8` | 0–50 | yes | The most morale points all these jobs give a colony together. |
| `jobRelics` | boolean | `true` | — | yes | Relic trips. |
| `relicAutoTrips` | boolean | `true` | — | yes | Whether a relic party sets off by itself. `false` leaves it to the owner and Chiefs. |
| `jobWatch` | boolean | `true` | — | yes | The watch for events. |
| `jobNotices` | boolean | `true` | — | yes | The notices Nerans put up each day. |
| `jobPatterns` | boolean | `true` | — | yes | Whether Pattern Cards in storage teach a building recipes. |
| `jobCharts` | boolean | `true` | — | yes | Drawing charts. |
| `jobMusic` | boolean | `true` | — | yes | Concerts. |
| `jobDeliveries` | boolean | `true` | — | yes | Deliveries to a faction. |
| `jobTrophies` | boolean | `true` | — | yes | Honouring the owner's trophies. |
| `jobGames` | boolean | `true` | — | yes | Tournaments between Nerans. |
| `jobRobots` | boolean | `true` | — | yes | Mending golems and companions. |

## Paths

See [Paths](Paths.md).

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `pathsEnabled` | boolean | `true` | — | yes | Whether colonies plan and lay paths from their buildings to the beacon, from the Settled stage and while nothing is under construction. `false` stops new path work; paths already laid stay. |
| `pathCellsPerCycle` | integer | `4` | 0–32 | yes | Path cells the colony lays per colony cycle when no Builder laid one during that cycle. `0` leaves all path laying to the Builders. |
| `pathSpeedBonusPercent` | integer | `20` | 0–50 | yes | How much faster, in percent, a Neran walks on a colony path inside its own claim. Never applies to players. `0` turns the bonus off. |
| `lamplighterEnabled` | boolean | `true` | — | yes | Whether Lamplighters set lights (a fence post with a lantern, or a torch, from colony storage) beside roughly every eighth path cell the colony laid. `false` stops new lights; lights already set stay. Needs `pathsEnabled`. |

## Streets and trams

Since 2.0.0. See [Streets and trams](Streets-and-Trams.md).

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `streetsEnabled` | boolean | `true` | — | yes | Whether busy paths become wide streets with kerbs, lamps and signs, and whether streets can be drawn. `false` stops new ones; streets that stand or are planned stay. |
| `busyPathSteps` | integer | `24` | 4–1000 | yes | How many steps Nerans must take on a path cell, counted about a day back, before it is widened. Three times as many make it a full street. |
| `streetBlocksPerCycle` | integer | `12` | 0–64 | yes | Blocks of streets, bridges and tram lines the colony lays per colony cycle when no Builder laid one. `0` leaves them all to the Builders. |
| `bridgesEnabled` | boolean | `true` | — | yes | Whether colonies build bridges over water and gaps, and steps up slopes, where a path needs them. |
| `maxBridgeLength` | integer | `24` | 2–48 | yes | The longest bridge or stairway, in blocks. |
| `handcartsEnabled` | boolean | `true` | — | yes | Whether Porters push a handcart and carry more per trip once the colony has streets. |
| `tramsEnabled` | boolean | `true` | — | yes | Whether colonies build tram lines and run a tram. `false` stops the tram and lets everybody off; track and stops stay. |

## Walls, gates and the alarm bell

Since 2.0.0. See [Walls, gates and the alarm bell](Walls-and-Bell.md).

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `wallsEnabled` | boolean | `true` | — | yes | Whether colonies build and repair walls and answer the alarm bell. `false` leaves standing walls alone and their gates open. |
| `wallBlocksPerCycle` | integer | `12` | 0–64 | yes | Wall blocks the colony lays or takes down per colony cycle when no Builder got to them. `0` leaves them all to the Builders. |
| `gatesClose` | boolean | `true` | — | yes | Whether colony gates shut at night and while the alarm bell rings. |
| `bellRingsByItself` | boolean | `true` | — | yes | Whether the alarm bell rings by itself when danger comes near. Members can always ring it by hand. |
| `bellMobs` | integer | `3` | 1–64 | yes | How many hostile mobs near the colony's buildings make the bell ring. |
| `bellLongestTicks` | integer | `6000` | 600–72000 | yes | The longest an alarm may last, in ticks. After that the all clear comes by itself. |

## Work sites

See [Work sites](Work-Sites.md).

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `workSitesEnabled` | boolean | `true` | — | yes | Whether Miners and Farmers who work at a building share one quarry or field that belongs to it, sized by the building's level and kept clear of other construction and paths. `false` sends them back to the old one-worker sites; recorded sites stay recorded. |
| `workSiteDressing` | boolean | `true` | — | yes | Whether a site's own workers fence it and light its corners with fences, lanterns and torches from colony storage, when they have nothing else to do there. |
| `miningPattern` | string | `shaft` | `shaft` or `pit` | yes | How a Miner digs the quarry footprint. `shaft` sinks a one-block shaft at the centre and cuts a short branch toward each side every 4 layers, never outside the square. `pit` digs the open pit with a spiral stair, 16 layers deep. Any other word is read as `shaft`. |
| `miningDepth` | integer | `24` | 4–48 | yes | How many layers a shaft goes down. The open pit stays 16 layers and ignores this. |
| `mineLighting` | boolean | `true` | — | yes | Whether a Miner places a torch from colony storage on a dark branch floor. Torches already placed stay. The open pit is lit by its corner posts instead. |
| `jobWorkRadius` | integer | `0` | 0–32 | yes | How far a Farmer looks for loose crops and a Forester looks for trees. `0` keeps each trade's own reach (a Farmer uses its profession radius, a Forester looks 20 blocks). One search never scans a cube wider than 12 blocks. |
| `disabledJobs` | string | empty | profession paths | yes | Trades that stand at their post instead of working, comma-separated: `miner`, `forester`, `farmer`, `builder`, `hauler`, `fisher`, `rancher`, `guard`, `porter`, `lamplighter`, `engineer`, `mason`, `miller`, `cook`, `toolsmith`, `researcher`, `quartermaster`, `medic`, `beastkeeper`. Empty means every trade works. |
| `toolWear` | boolean | `true` | — | yes | Whether working wears a Neran's tool. A broken tool is replaced from colony storage when another is stored. |
| `untooledWorkPace` | integer | `3` | 1–8 | yes | How many times slower a Neran works when its trade needs a tool and it has none. `1` is full speed. |
| `foresterFellsLeaves` | boolean | `false` | — | yes | Whether a Forester breaks up to 48 natural leaves after a tree's logs. Player-placed leaves are never broken. |
| `animalPensEnabled` | boolean | `true` | — | yes | Whether Beastkeepers keep an animal pen at their building: they fence it with a closed gate, herd the claim's cows, sheep, pigs and chickens into it, breed them up to the pen's cap and gather what lies in it. `false` sends them back to breeding where they stand; recorded pens stay recorded. Needs `workSitesEnabled`. |
| `penCulling` | boolean | `true` | — | yes | Whether a Beastkeeper culls one grown animal of a kind that is over its pen's cap (never a young or named one, never below two grown animals). |

## Goods on foot

See [Nerans and professions](Nerans-and-Professions.md#goods-on-foot).

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `carryGoodsOnFoot` | boolean | `true` | — | yes | Whether Miners, Farmers and Foresters carry what they gather to the nearest Storage Crate or Colony Depot on foot. `false` puts every drop straight into colony storage, as before 1.0.0. Fishers, Ranchers and Porters carry the same way. |
| `porterEnabled` | boolean | `true` | — | yes | Whether Porters pick up loose items in the claim and take over the loads of Miners, Farmers and Foresters carrying 16 items or more. `false` leaves Porters standing at their post. |

## Self-repair

See [Repairs](Repairs.md).

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `selfRepairEnabled` | boolean | `true` | — | yes | Whether colonies check their finished buildings for damage and their Builders and Masons repair it from colony storage, and whether dug-up path cells, fallen path lights and missing quarry and field fences are put right. `false` stops the checks and the repairs; nothing already queued is repaired. |
| `repairSurveyBlocksPerCycle` | integer | `2048` | 0–65536 | yes | Blueprint blocks a colony checks against the world per colony cycle, building by building, in loaded chunks only. Lower it on a busy server; `0` stops finding new damage. |

## Defence, the cache and names

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `guardsAttackEnemyPlayers` | boolean | `true` | — | yes | Whether Guards and guardian animals attack players on the colony's Enemy list. Hostile mobs are always fair game. See [Roles and defence](Roles-and-Defence.md). |
| `guardPursuitMargin` | integer | `16` | 0–128 | yes | How far beyond the claim edge Guards and guardians will chase a target. |
| `cacheStockIntervalCycles` | integer | `36` | 1–10,000 | yes | Colony cycles between Gratitude Cache stockings. See [Gratitude cache](Gratitude-Cache.md). |
| `neranNamesEnabled` | boolean | `true` | — | yes | Whether new Nerans are given a name from the language file's name pool. |

## Outposts

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `outpostsPerColony` | integer | `4` | 0–64 | yes | How many outposts one colony may parent. |
| `outpostClaimRadius` | integer | `16` | 4–256 | yes | Claim radius of an outpost beacon. |
| `outpostColonistCap` | integer | `2` | 0–64 | yes | Nerans an outpost may hold. |
| `outpostJobSlots` | integer | `1` | 0–16 | yes | Job slots an outpost may work. |
| `outpostMaxDistance` | integer | `512` | 16–16,384 | yes | Maximum distance between an outpost and its parent colony, same dimension only. |

## Colony orders

See [Colony orders](Colony-Orders.md).

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `colonyOrders` | boolean | `true` | — | yes | Whether colonies make things to order. `false` stops all work on orders; the orders are kept, and goods waiting at a Pickup Counter can still be taken. |
| `ordersPerColony` | integer | `16` | 1–64 | yes | The most orders one colony may have at a time. |
| `orderMaxCount` | integer | `1024` | 1–100,000 | yes | The most items one order may ask for or keep in stock. |

## Trade lanes and expeditions

See [Trade lanes](Trade-Lanes.md) and [Expeditions](Expeditions.md).

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `tradeLanes` | boolean | `true` | — | yes | Whether sister colonies trade. `false` stops new loads; goods already on their way still arrive. |
| `tradeLanesPerColony` | integer | `4` | 1–16 | yes | The most trade lanes one colony may run. A Trade Dock allows 1, 2 or 4 by its level, never more than this. |
| `caravanMaxDistance` | integer | `6000` | 0–100,000 | yes | The longest walk of a caravan between two colonies of one world, in blocks. `0` turns caravans off, so only other mods' carriers are left. |
| `caravanSpeed` | decimal | `4.0` | 0.5–20.0 | yes | How fast a caravan walks, in blocks a second. A trip takes a fifth longer in rain and half as long again in a thunderstorm. |
| `expeditions` | boolean | `true` | — | yes | Whether a Trade Dock can send Nerans on expeditions. Those already away still come home. |
| `expeditionLengthPercent` | integer | `100` | 5–1,000 | yes | How long expeditions take. At 100 foraging is half a Minecraft day, prospecting three quarters and a survey a whole day. |

## Privacy

| Key | Type | Default | Range | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- | --- |
| `accessLogEnabled` | boolean | `false` | — | yes | **Off by default.** When on, a colony records `{player UUID, action, timestamp}` rows for administrative review — never chat, never IP, never coordinates. Rows expire after `accessLogRetentionDays`. See [`PRIVACY.md`](https://github.com/Neroland/nerocolonies/blob/main/PRIVACY.md). |
| `accessLogRetentionDays` | integer | `7` | 1–365 | yes | How long an access-log row is kept before the retention sweep deletes it. |
| `erasureOwnedColonyPolicy` | string | `transfer_to_server` | `transfer_to_server` / `dissolve` | yes | What happens to colonies owned by a player who requests erasure: `transfer_to_server` (the colony keeps running, ownerless — a co-op server is not griefed) or `dissolve` (the colony record is deleted). |

## Ecosystem integration

| Key | Type | Default | Server-authoritative | Purpose |
| --- | --- | --- | --- | --- |
| `gateWritesEnabled` | boolean | `true` | yes | Whether NeroColonies writes progression gates: Core's `first_colony` and its own `nerocolonies:established` when a colony is founded, and `nerocolonies:self_sufficient` when a colony is housed, fed, breathing and working with its owner online. NeroColonies never *requires* a gate to be open; this only controls the writes. |
| `thresholdEventsEnabled` | boolean | `true` | yes | Whether colony food, oxygen, morale, structure-completion and stage threshold crossings are published on Core's event bus for other mods. Scope is a colony id, never a person. |
| `linkModuleEnabled` | boolean | `true` | yes | Whether the companion-app link module is registered. Snapshots are per-player scoped and never enumerate other players. |

## See also

- [Admin guide](Admin-Guide.md) — which of these to reach for, and when
- [Progression](Progression.md) — the stage and growth keys in play
- [Construction](Construction.md) — founders and the autonomous build loop
- [Colony basics](Colony-Basics.md) — what the claim, morale and catch-up keys actually govern
- [Data storage](Data-Storage.md) — the privacy keys in practice
- [Telemetry](Telemetry.md) — `telemetryEnabled`
