# Changelog

All notable changes to **NeroColonies** are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [2.0.0] - Unreleased

### Added

- **Colony orders.** Ask your colony to make things at the new **Order Board**: a number once, or a number to keep in stock.
  The colony works out every step, Nerans of the right trades fetch the parts and make them, and finished goods wait at the
  new **Pickup Counter**, which shows what is on it. What is missing goes on the needs list, and orders go on when nobody
  is nearby.
- Nine kinds of workshop make things for orders, from the Mill and the Lumber Yard to the Toolsmith's Forge. They read the
  server's own recipes, so changed recipes work too.
- Commands under `/nerocolonies orders`.
- Settings `colonyOrders`, `ordersPerColony` and `orderMaxCount`.
- For mod and pack authors: a **making file** (`data/<namespace>/nerocolonies/making/`) says what a building can make,
  including machine recipes that use the colony's power. The record gate `nerocolonies:first_order` is there for quests.
- The gallery and the demo world show the new blocks.
- **Your own machines.** Put a **Machine Tag** on a machine you built inside the claim, and the colony keeps it supplied,
  fuelled and emptied. Choose what to keep in it, how much stays in storage, which side is used, whether its
  products are carried away and whether colony power feeds it.
- Suggested settings for Minecraft's furnaces and brewing stand, and for machines of NeroTech, NeroPower, NeroAgriculture
  and Nerospace. Any other machine that holds items can be set up by hand.
- A small tag turns above every tagged machine near you while you hold a Machine Tag. Its light shows whether the
  machine has what it needs.
- The Planning Hall opens places for Engineers, one for every eight tagged machines. Without an Engineer the colony
  does the work by itself.
- `/nerocolonies machines` for everything the tag does.
- Settings `playerMachines` and `maxTaggedMachines`.
- For mod and pack makers: machine presets in `data/<namespace>/nerocolonies/machine_presets/`, the block tag
  `nerocolonies:not_machines`, and the item tags `nerocolonies:raw_ores` and `nerocolonies:raw_food`.
- The gallery and the demo world show tagged machines at work.
- **Real jobs in the buildings of other Nero mods.** Nerans do them where you can watch, and the colony does them by itself
  when nobody has the trade yet:
  - the NeroNotes Bandstand plays the disks in colony storage;
  - the NeroArcade Arcade Hall holds tournaments between Nerans;
  - the NeroMaps Survey Office draws charts of the colony's ground for you to take away;
  - the NeroLogistics Sorting Depot learns crafting recipes from the Pattern Cards in storage and makes them for orders.
- Six more jobs, ready for buildings that other mods add: relic trips, a watch that warns before an event, daily notices
  with rewards, deliveries to a faction, honouring the owner's trophies, and mending golems and companions.
- Nine trades: Scout, Lookout, Clerk, Cartographer, Musician, Envoy, Curator, Host and Mechanic.
- `/nerocolonies jobs` shows how every job is going and what it lacks, and switches jobs off and on. What a job lacks is on
  the needs list too.
- Settings `neranJobs`, `jobMoraleCap`, `relicAutoTrips` and one for each kind of job.
- For mod and pack makers: duty files in `data/<namespace>/nerocolonies/duties/` and the entity type tag
  `nerocolonies:repairable`.
- The gallery shows the nine new trades at work.
- **Your own buildings.** Build a house once, mark two corners and the front door with the new **Design Book**, and say what it
  is for: a home, a workplace for a trade, or a meeting place. The colony checks it, lists its materials and adds it to the Colony
  Planner. Nerans live or work in it, repair it and upgrade it like any other building.
- Up to three levels for a design. The colony upgrades from one to the next; what stays costs nothing, and what is taken
  out goes back to storage.
- Share a design as a code, or save it as a file on the server. Both hold blocks, a name and a use: never what was in a
  chest, who made it or where it stood.
- `/nerocolonies designs` for everything the book does.
- Settings `ownDesigns`, `designsPerColony` and `designMaxSize`.
- For pack makers: the block tag `nerocolonies:never_in_designs`.
- The gallery shows a design and its second level.
- **Streets.** Paths that many Nerans walk get wider, and then get kerbs, lamps and signs that name the building they lead to.
  The owner and Chiefs can draw a street with the Colony Planner.
- **Bridges and steps.** Nerans build bridges over water and gaps, and steps up steep hills, when a path needs them. Boats still
  pass under the longer ones.
- **Handcarts.** In a colony with streets, Porters push a handcart and carry up to 128 items on one trip.
- **A tram.** A Thriving colony lays a tram line along its streets, or you choose the stops yourself with the new **Tram Stop**.
  Nerans take the tram when it is quicker, and you can ride it too. Stops like to stand beside a train station of NeroLogistics, a
  berth of NeroShips or a cargo pad of Nerospace.
- `/nerocolonies streets` and `/nerocolonies tram`.
- Settings `streetsEnabled`, `busyPathSteps`, `streetBlocksPerCycle`, `bridgesEnabled`, `maxBridgeLength`, `handcartsEnabled` and
  `tramsEnabled`.
- For mod and pack makers: the block tags `nerocolonies:tram_connections/train_stations`, `harbours` and `spaceports`.
- The gallery shows a street, a bridge and a tram.
- **The Deep Mine.** Miners dig a shaft under the Mine Head and open levels with tunnels, supports, lamps and track. A working
  lift takes you and the Nerans down, and ore carts roll below. Choose the depth and the ore at the new **Mine Desk**.
- The mine closes off water, lava, caves and crystal pockets before anything gets in. It tells you about the ones
  worth seeing, and opens one when you ask for it.
- On other worlds the mine finds that world's own ores. Tagged drills from NeroTech and Nerospace near the shaft make it faster.
- The **Mine Support**, a timber post, beam and railing for mines and for your own builds.
- `/nerocolonies mine` for everything the desk does.
- Settings `deepMine`, `deepMineBlocksPerCycle` and `deepMineMaxDepth`.
- For pack makers: ore files in `data/<namespace>/nerocolonies/mine_ores/` and block and item tags for the mine.
- The gallery and the demo world show the headframe.
- **School and master crafters.** Children go to class in the new **School**, visit Nerans at work and grow up with a talent for a
  trade. Grown-ups can learn another trade in the morning class. The School has three levels, and the Teacher is a new trade.
- **Apprentices.** Beginners learn faster beside a skilled Neran of their trade, and fastest beside a master.
- **Masters.** The best of a trade sign the tools, weapons and armour they make for your orders, and a signed item lasts longer.
- The **School Board** shows everybody's trade, talent and progress, and lets the Owner and Chiefs choose what a Neran learns.
- `/nerocolonies school` for everything the board does.
- Settings `school`, `masteryPracticePercent` and `signedBonusPercent`, and the record gate `nerocolonies:first_master`.
- The gallery and the demo world show a class.
- **Walls and gates.** Draw a wall with the Colony Planner, or let it go all the way around the colony. Nerans build it block by
  block over hills and dips, with towers, steps and a walk along the top. Wood, stone or alloy, in your colony's style, and old blocks
  go back to storage when you upgrade.
- Gates stand wherever a street, a path or a tram line crosses the wall, and wherever Nerans need one. They shut at night and open for
  Nerans, members and carts. Nobody is ever locked in.
- **The Alarm Bell.** It rings by itself when hostile mobs, raiders, a titan or an enemy of the colony comes close, or when you
  ring it. Nerans go indoors, Guards go up on the wall, the gates shut, and then comes the all clear.
- New blocks: **Alarm Bell**, **Colony Gate** and **Alloy Wall**. The gallery shows all three walls.
- `/nerocolonies walls` and `/nerocolonies bell`, and the settings `wallsEnabled`, `wallBlocksPerCycle`, `gatesClose`, `bellRingsByItself`,
  `bellMobs` and `bellLongestTicks`.
- For mod and pack makers: the entity type tag `nerocolonies:alarm` says which creatures ring the bell.
- **Visitors and the Inn.** A colony with the new **Inn** gets guests. They come on foot, with a cart, by tram or with your traders, look
  round, eat, shop, sleep in the Inn and go home after a few days. They leave coins with NeroEconomy, or goods without it.
- **Fame.** Happy visitors tell others. A famous colony gets more of them, and merchants, scholars and artisans too.
- **Moving in.** A happy visitor may ask to stay. It brings its trade and years of experience, and you decide at the **Reception Desk**.
- The Inn has three levels, and the **Innkeeper** is a new trade that makes every stay better.
- Visitors like what other mods build in a colony: a meal from NeroAgriculture, the rides of NeroCoasters, the arcade of NeroArcade, the
  animals of NeroCreatures and more. None of them is needed.
- `/nerocolonies inn` for everything the desk does, the settings `visitors`, `visitorInterval`, `visitorDailyCoins` and `visitorsMoveIn`, and
  the record gate `nerocolonies:first_guest`.
- For mod and pack makers: attraction files in `data/<namespace>/nerocolonies/attractions/` say what visitors do in a building.
- The gallery and the demo world show the front desk of an Inn.
- The companion app gets `orders`, `machines`, `building_jobs`, `streets`, `walls`, `mine`, `school` and `visitors` sections, two actions for orders and two for the
  mine (link schema 5).
- **The colony tour.** Ask at the Colony Beacon, and a Neran shows you around: the whole colony, one trade or one mod. Your
  guide walks ahead, waits for you and tells you at every building what it does, who works there and what needs attention.
- Players who are not members can take the tour too. They never see what needs attention.
- `/nerocolonies tour`, a key for the next stop (H), and the settings `tour` and `tourVisitors`.
- The tour also runs in the gallery and in the demo world.
- For mod and pack authors: **tour files** (`data/<namespace>/nerocolonies/tour/`) give a building its own line, and the record
  gate `nerocolonies:first_tour` is there for quests.
- **Colonies build up hills and down into valleys.** A building's ground may now lie up to 32 blocks above or below the Colony
  Beacon; before it was 4. The colony looks near the beacon's height first, and goes further up or down only where its Nerans
  can walk, along a path or up a stairway they build. The Colony Planner follows the same limits.
- A Neran who sees no way to where they want to go, such as their bed on top of a cliff, now looks for the long way round over the
  colony's ground, up its stairways and across its bridges. Before, they stood below and waited.
- Settings `buildHeightAbove` and `buildHeightBelow`.
- **The Colony Beacon grows with its colony.** It has a new model for each of the five stages, from a small lamp on a foot to a
  gold-trimmed lantern, and shines brighter at each one. Existing beacons take their new look by themselves.
- The beacon's light says how the colony is doing: blue when all is well, amber when it is out of food, short of air or has
  stopped working, and red while the alarm rings.
- **Show border**, a button on the beacon's Colony tab, marks the edge of the claim with lights for a minute. Only you see them.

### Changed

- The Colony Planner says exactly why a building doesn't fit: the heights and places of uneven ground, the block in the way, the
  building that is too close, or where the claim ends.
- The Chief's Planning Table and `/nerocolonies colony plan list` also name the buildings that aren't available yet, and the
  stage or research each one needs.
- A planned building that waits for its materials, like a Spaceport, now says so. The planner, the Planning Table and
  `/nerocolonies colony plan list` name what is still missing, and it is on the needs list too.
- Built against NeroEconomy 0.17.0 and Nerospace 2.26.0, and tested with NeroShips 0.5.0.
- Updated NeoForge and Forge for the newest Minecraft versions.
- Requires Neroland Core 1.44.0.

### Fixed

- School II and School III could never be built: they asked for potted plants, which are no items. They ask for flower pots now.
- Nerans tried to walk straight through a Mine Desk or a Pickup Counter that stood in their way. They walk round it now.
- A Neran who took a tool from storage got a new one instead: wear, enchantments and a name on it were lost. It now takes
  the very tool that lay there.
- On Minecraft 1.20.4 and older, an order that keeps tools in stock never counted the tools it had made and went on making more.
- On Minecraft 26.1 and newer, Foresters felled no trees that stand on grass and replanted none, because Minecraft no longer counts
  grass as dirt. The new block tag `nerocolonies:tree_soil` says what trees grow on.
- On Minecraft 26.1 and newer, Miners dug no grass block on top of a quarry.
- Nerans who break blocks far from their workplace, like Miners with a quarry more than 13 blocks away, were called back
  before the block broke and began again, without end.
- Builders who laid a path or a street far from their workplace were called back every few seconds too. They now stay until it is done.
- A Neran bringing goods from far storage to its own workplace (tools and food for others, goods for the Trade Dock)
  could turn back halfway, put them down and begin again, without end.
- For contributors: `tools/launch.py`, which the Run, Debug and Server tasks use, also starts on Python 3.8.
- Engineers no longer stand idle beside a machine that the colony also supplies by itself. In some colonies they were
  almost never allowed to take it over.
- Repairing a double slab, several candles or another block that holds more than one of its item costs as many as it gives
  back. It used to cost one.
- A broken door or bed is repaired whole and paid for once.
- A long list of repairs that wait for materials no longer hides a repair that could be done now.
- A Neran no longer stands in the very gap it has to close, such as a missing door, and waits for itself. The repair was then
  never done.
- Nerans without a tool keep walking to far work when `untooledWorkPace` is set above 3.
- Blocks that change with time, like copper, are no longer replaced again and again.
- Items that hold something, like a filled Shulker Box, are never used up as material for repairs, orders or jobs.
- Porters no longer bring more goods to the Trade Dock than an order asks for when several of them carry for it at once.
- A Neran that fell into water now climbs out, even when no player is near.
- An animal or an idle Neran that stands where the colony wants to lay a block is made to step aside. Before, it could hold
  up a building, a repair or a street for as long as it stayed there.

## [1.12.0] - 2026-12-29

### Added

- **Living trees are left standing.** Foresters, builders, path layers, repair crews and field and quarry workers never cut or
  replace the logs and leaves of living trees from other mods, and new buildings are not sited where one grows. Pack
  makers can add trees to the block tag `nerocolonies:living_trees`.

### Changed

- Requires Neroland Core 1.40.0.
- Built against NeroEconomy 0.16.0, Nerospace 2.25.0 and NeroLogistics 0.21.0.
- Updated NeoForge for 1.21.1.
- Crash reports leave out follow-up errors that another mod's failed start causes.

## [1.11.0] - 2026-12-28

### Changed

- Block textures have new, slightly brighter shading. Every block keeps its own colours.
- For contributors: block textures are finished by `tools/neroland_style.py` (`--check`), and `tools/gen_textures.py`
  saves them through it.

## [1.10.1] - 2026-12-28

### Fixed

- A colony on another planet at the same coordinates as an older colony no longer switches off the older colony's claim.
  Before, the older colony lost its protection and its commands answered "You are not standing in a colony claim". The
  same went for outposts. Existing worlds are put right when they load.
- Two claims that meet inside one chunk now both count there.

### Changed

- Requires Neroland Core 1.39.2.
- For contributors: `checkCarriers` trades between real colonies by caravan, ship, cargo rocket and train, with NeroLogistics,
  NeroShips and Nerospace in one game, and counts every item on the way.
- For contributors: the Run, Debug and Server tasks in the workspace now build the Neroland mods they need before the game
  starts, through `tools/launch.py`, and the Fabric jars Gradle asks for whichever loader you start. They also cover
  Minecraft 26.4.1.

## [1.10.0] - 2026-12-27

### Added

- Trade lanes. Link two colonies as sister colonies, tell one what the other should always have, and it sends the goods
  by itself. A lane has up to eight orders and a reserve your colony always keeps.
- The Trade Dock, a new building with three levels, and a block you can craft and place yourself. Porters load it, and
  its level sets how many lanes you can run and how much fits in one load.
- Caravans. Nerans pull a cart to the other colony, in any weather, and never lose anything. You can see them on the
  road when you are near.
- Other mods can carry the goods too: NeroLogistics trains, NeroShips ships and Nerospace cargo rockets, which also
  reach colonies on other planets.
- Prices between colonies of different owners, when a currency mod such as NeroEconomy is installed. Your own colonies
  always trade for free.
- Expeditions. Send two to five Nerans out from the Trade Dock to forage, prospect or survey. They need food and a
  tool, they always come home, and now and then they bring something rare.
- `/nerocolonies trade` commands for everything the Trade Dock's screen does.
- Trade lanes on your map, for lanes between two colonies you belong to.
- Trade and expeditions in the companion app, with a note when a load arrives or a party comes home.
- Three quests in the Colony Chronicle chapter: Loading Bay, Sister Colonies and Home Again.
- A Trade Dock with a caravan and an expedition party in the gallery and in the demo world.
- Server settings: `tradeLanes`, `tradeLanesPerColony`, `caravanMaxDistance`, `caravanSpeed`, `expeditions` and
  `expeditionLengthPercent`.

### Changed

- Requires Neroland Core 1.39.0.
- Builds against Nerospace 2.23.1.
- Porters also carry goods from storage to the Trade Dock.
- Dependencies: NeoForge 26.4.1.7-beta and the Neroland build plugins 0.6.3.

### Fixed

- A crash caused by another mod's broken mixin is no longer reported as a NeroColonies error.

## [1.9.0] - 2026-12-25

### Added

- Linked crates. Stand a NeroStorage Freight Crate (any tier) against one of the colony's Storage Crates or Colony
  Depots and the colony counts what is in it: for buildings, research, food, crops, repairs and every trade. It uses
  its own storage first and never puts anything in the linked crate. Crates that do not touch a box stay private.
- The block tag `nerocolonies:linked_crates`, so packs can add other container blocks, and the server setting
  `linkedCrates` to turn it off.
- `/nerocolonies colony info` shows how many crates are linked.

### Changed

- Requires Neroland Core 1.37.4.
- Builds against NeroEconomy 0.15.0 and Nerospace 2.21.1.

## [1.8.0] - 2026-12-24

### Added

- A NeroColonies exhibit in Neroland Core's demo world (Singleplayer, Nero Mods Demo) on Minecraft 26.3 and newer: a
  small finished colony with a farm and windmill, a beacon court, a canteen, a cottage at each of its three levels, a
  forge and a fishing pond, with eight Nerans living in it.

### Changed

- Requires Neroland Core 1.37.3.
- Builds against NeroEconomy 0.14.1.
- Rewritten store page description: shorter, current, with a first-hour guide.

### Fixed

- The creative inventory no longer crashes when a Forge client joins a server without NeroColonies.

## [1.7.1] - 2026-12-24

### Fixed

- Minecraft 1.20 to 1.21.3: 15 blocks (the Storage Crate, Colony Depot, stations, habitat blocks and others) are no
  longer shown as the purple and black missing texture in the inventory, in hand and in recipe screens.

### Changed

- Crash reports name two tags differently (`mc_side` and `build`), because Sentry reserves the old names. They carry
  the same values as before.
- Requires Neroland Core 1.37.1.
- Dependencies: NeoForge 26.4.1.5-beta, Forge 1.20.6-50.2.17, 1.21.1-52.1.22, 1.21.11-61.2.6, 26.1.2-64.1.8,
  26.2-65.1.10, 26.3-66.1.13 and 26.4.1-68.0.2, Fabric API 0.170.0 for 26.3 and 0.170.1 for 26.4.1, NeroEconomy
  0.14.0, Nerospace 2.21.0 and the Neroland build plugins 0.6.1.

## [1.7.0] - 2026-12-20

### Added

- Minecraft 26.4.1 on NeoForge, Fabric and Forge.

### Changed

- The Minecraft 26.4 builds now declare 26.4 only; 26.4.1 has its own builds.
- Requires Neroland Core 1.37.0.
- Updated NeoForge for 26.4 to 26.4.0.34-beta and Forge for 26.4 to 26.4-67.0.8.
- Updated the Neroland build plugins to 0.6.0.

## [1.6.0] - 2026-12-17

### Added

- Colony Oxygen Generators supply breathable air to players around them in a world that needs life support,
  through Neroland Core's breathable-air contract (Nerospace answers it): within `oxygenGeneratorAirRadius` blocks
  (default 16, up to 64, 0 turns it off), burning `oxygenGeneratorAirMbPerRefresh` mB of oxygen every 40 ticks
  (default 40). A generator in a colony's claim keeps 1,000 mB back for the colony's life support, which keeps
  priority. The air lapses within ten seconds when a generator stops, and is withdrawn when one is broken. The
  supply is named by the machine's position only.
- Life support counts air the colony did not make: when the air just above the colony beacon is breathable from
  another source (a Nerospace oxygen distributor or a sealed, pressurised room), the colony's demand is met for
  that cycle and no generator is drained. The colony's own generators never count for this.
- Without Nerospace, a dimension another mod reports as airless through Core's breathable-air contract needs life
  support too.

### Changed

- The oxygen id is Core's shared `NeroGases.OXYGEN` (still `nerospace:oxygen`).
- Requires Neroland Core 1.36.0.

## [1.5.3] - 2026-12-17

### Added

- Gallery images in `art/gallery/`, taken by the new `captureGallery` Gradle task (a Fabric 26.4 client game test that
  builds the gallery scene and saves 1920x1080 screenshots; see `art/gallery/README.md`).

### Changed

- Builds against Nerospace 2.19.3.

### Fixed

- On Minecraft 1.20.5 and later, using a Needs Board empty-handed prints the needs list in chat again (it answered
  "does not need Air" instead). Using one with an item outside any colony claim now says so instead of doing
  nothing.

## [1.5.2] - 2026-12-15

### Fixed

- On Minecraft 26.3 and 26.4, pressing Enter while renaming a colony at the Colony Beacon saves the name again.

### Changed

- Dependencies: NeoForge 26.4.0.34-beta, Forge 26.1.2-64.1.7, 26.2-65.1.9, 26.3-66.1.12 and 26.4-67.0.5,
  Neroland Core 1.35.2, NeroEconomy 0.13.2, Nerospace 2.19.2.

## [1.5.1] - 2026-12-14

### Changed

- Build: Gradle 9.9.4 and the Neroland convention plugins 0.5.0 (Stonecutter 0.10.1, Fabric Loom 1.20.2,
  ForgeGradle 7.0.42).
- Dependencies: NeoForge 26.4.0.31-beta, Forge 26.2-65.1.8, Neroland Core 1.35.1, Nerospace 2.19.0, Fabric API
  0.155.5+26.1.2, Fabric API 0.161.2+26.2, Fabric API 0.169.4+26.3, Fabric API 0.169.4+26.4, Sentry 8.68.0.
- CI: every GitHub Action now follows its latest major tag, so fixes and minor updates arrive without a change here.
- Tooling: markdownlint 0.42.2 for the local Gradle helper server.

## [1.5.0] - 2026-12-12

### Added

- Hovering an empty upgrade-module slot now shows which Neroland Core modules the block accepts: the colony beacon
  (Speed, Efficiency, Range and Capacity Modules), job stations and the Colony Oxygen Generator (Speed and Efficiency
  Modules) and outpost beacons (Range Module).

### Changed

- Requires Neroland Core 1.35.0 (now the minimum).
- Dependencies: NeoForge 26.4.0.24-beta and Forge 26.4-67.0.4 on Minecraft 26.4, NeroEconomy 0.13.1, NeroSpace
  2.17.1.

## [1.4.0] - 2026-12-11

### Changed

- Upgrade modules now come from Neroland Core. NeroColonies no longer registers its own Speed, Efficiency, Range and
  Capacity Modules; the beacon, outpost beacons, job stations, the research station, the oxygen generator and the
  Colony Depot take Core's modules (`nerolandcore:speed_module` and the rest) and anything in Core's
  `neroland:upgrades/*` item tags, with the same effects as before (Range widens the claim, Capacity adds storage,
  Speed and Efficiency as before). The old `nerocolonies:*_module` items convert to Core's automatically when a world
  loads, wherever they are, so modules already in a beacon keep working. Their recipes, textures and the colony-only
  tooltips are gone; the beacon's module slot hint now says what each module does in a colony.
- The Skyline quest in the Colony Chronicle pack rewards Core's Capacity Module.
- The oxygen generator is now called the **Colony Oxygen Generator** (its id, `nerocolonies:oxygen_generator`, is
  unchanged).
- Dependencies: Neroland Core 1.33.0 (now the minimum), NeroSpace 2.15.2.
- Build: the main development target is now Minecraft 26.4 (settings plugin 0.4.0); older lines are backports.

## [1.3.4] - 2026-12-11

### Fixed

- NeoForge 26.4: the game no longer crashes at startup on current NeoForge 26.4 builds. NeoForge renamed its HUD
  layer classes (gui layers became hud layers) during the 26.4 beta, and the "Show colony needs" overlay was registered
  through the old name.

### Changed

- Dependencies: NeoForge 26.4.0.16-beta, Forge 26.4-67.0.2, NeroEconomy 0.12.1, NeroSpace 2.15.1.

## [1.3.3] - 2026-12-10

### Fixed

- Minecraft 26.4: creating or loading a world no longer stops on "Preparing for world creation". Minecraft 26.4
  accepts only its own command argument types, and this mod's commands used Brigadier's text and number arguments,
  which crashed the command setup. They now use Neroland Core's `CommandArguments`, which picks the right type for
  each Minecraft version; the commands work as before.
  Tab completion goes through `CommandArguments.suggest` too, since 26.4 also rejects Brigadier's own suggestion
  providers.

### Changed

- Dependencies: Neroland Core 1.32.0, NeroSpace 2.14.0.
- Store page: drop the out-of-date alpha and beta labels.
- Store page: the NeroLink app is out of beta, so the description now links to the app instead of the beta sign-up.

## [1.3.2] - 2026-12-10

### Fixed

- Crash reporting could crash the game: when another mod logged an error whose exception chain loops back on
  itself, the log listener followed the loop until the stack overflowed and the log call threw. It now walks each
  chain once, stops after 64 exceptions, and never lets its own failure reach the code that was logging.
- The check that skips other mods' mixin failures stops after 32 causes, so a looping cause chain cannot hang it.

### Changed

- Dependencies: Neroland Core 1.31.1.

## [1.3.1] - 2026-12-10

### Fixed

- The Refinery Station recipe now takes a Blast Furnace in the middle instead of a Furnace, so it no longer clashes with the NeroAgriculture Field Generator.

### Changed

- Optional NeroEconomy pin raised to 0.12.0.

## [1.3.0] - 2026-12-08

### Added

- Minecraft 26.4 on NeoForge, Fabric and Forge.
- The code is updated for the Minecraft 26.4 API (block sound sets, menu slot sections, the new screen, command permission and client registry calls).

### Changed

- Dependencies: Forge 26.4-67.0.0, NeoForge 26.4.0.4-beta, Fabric API 0.169.3+26.4, Neroland Core 1.31.0, Forge 26.2-65.1.7, Forge 26.3-66.1.11, JEI 19.76.1.484 (1.21.1), JEI 27.55.0.122
  (1.21.11), JEI 29.54.0.123 (26.1.2), JEI 31.25.0.136 (26.3), Nerospace 2.13.0, the Neroland convention plugins
  0.3.0.

## [1.2.0] - 2026-12-05

### Changed

- **No more 270-slot storage limit.** Colony storage no longer tops out at ten boxes' worth. Every Storage Crate and
  Colony Depot you place adds its 27 slots, and Capacity modules still add 9 each, so storage keeps growing as the
  colony builds more crates. Each crate keeps its own size and still opens like a chest; the arrows page through
  every box. The only ceiling left is 32,400 slots (1,200 crates), the most the storage screen can count.
- The colony's storage now grows as boxes are placed instead of being reserved at full size, and empty slots at the
  end are not saved, so small colonies save less.
- Pipes and hoppers on the beacon and on every crate and depot see the whole storage, however large it grows. On the
  beacon the storage slots now come after the export buffer (they came before it).
- The storage tooltip says how many slots are unlocked, without a maximum.
- Dependencies: neroland-gradle 0.2.1, NeroEconomy 0.11.0 and Nerospace 2.12.0.
- 
### Fixed

- A Neran's colony record was never read. The cache started at the lowest long, and subtracting the game time from that overflows, so the lookup looked fresh forever and the record stayed null. With no colony, no member counted as nearby, every Neran stayed in the quiet budget, and the work goal's start check failed. `/nerocolonies debug workers` reported that as `ai quiet` and wrote the target word twice (`target target none`). The line now names the gate (`no colony`, `no ai`, `no member in 64, nearest 90`, and the work checks) and writes `target` once.
- Nerans with a trade now do that trade where you can see it. A Neran that had reached its building kept the walk-to-work goal, which held the movement lock, so the work goal never started. Loaded Miners, Farmers and Foresters also had their goods rolled straight into storage, so a colony looked productive while everyone stood still. Breaking a block, when it happened, deleted it in one tick with no cracks. An existing colony often had no saved quarry or field, and the search for an empty plot fails once the claim is built up, so those Nerans never had a block to walk to.
- The work goal is registered at priority 1 and the walk-to-station goal at priority 2. On Minecraft 26.3 a running goal keeps its movement flag unless the other goal's priority number is strictly lower, so two goals both at 2 meant the walk never handed over and the Neran stood at the station. Paths to a log, an ore block or a crate now go to a standable cell beside that block. Pathing at the block itself finds no path.
- The work goal is seated again when a Neran is loaded and when a trade is handed out, including a save from before this change. A building that is already there gets a mine just past its east side and a field just past its south side, from its saved corner, footprint and level. No rebuild and no re-hire.
- `/nerocolonies debug workers` (permission level 2) toggles a trace: one log line when a Neran's reason changes, the same text after its name, and a chat listing of every loaded Neran. `workerDebug` turns the trace on in the config.
- Miners, Farmers and Foresters no longer also receive those goods from the colony cycle. The items in storage are the blocks they break, the crops they harvest and the logs they fell. They carry them to a Storage Crate or Colony Depot.

### Added

- A break takes several swings: cracks, a hit sound and block particles, then the block drops. A Miner digs a shaft and branches (`miningPattern`, default `shaft`) down to `miningDepth`. A Forester replants a matching sapling, and fells natural leaves when `foresterFellsLeaves` is on. A Farmer tills, sows and harvests, including crops taught by another mod's crop file.
- Nerans work on a shared stroke, one each second, staggered so a large colony does not scan the world on the same tick. A trade named in `disabledJobs` stands at its post.
- Miners dig a shaft and branches inside the quarry footprint (`miningPattern`, default `shaft`), down to `miningDepth` (default 24). The shaft is the centre cell. Every 4 layers a short branch runs toward each side and stops at the edge of the square. Protected blocks, block entities, fluids and the colony's own buildings are left alone. `miningPattern=pit` keeps the open pit with its spiral stair. A dark branch floor gets a torch from colony storage when `mineLighting` is on.
- Foresters still fell a whole tree and replant a matching sapling. `foresterFellsLeaves` (default off) also breaks up to 48 natural leaves. Player-placed leaves are never broken. `jobWorkRadius` sets how far a Forester looks for trees and a Farmer looks for loose crops; 0 keeps the old reach.
- A Neran takes its trade's tool from colony storage when one is stored, and wears it (`toolWear`). With no tool it keeps working, `untooledWorkPace` times more slowly (default 3).
- Right-click a Neran to see its current task, its last result and how much it has gathered this session. The same line is on its name when you are close, and on `/nerocolonies colony workers`. The job station's Neran count names itself on hover.
- A missing tool, and storage with no room, are said once every five minutes to members near the beacon. The colony needs panel, in Neroland Core's notification stack, lists the missing tool and a full store until the next deposit fits.

## [1.1.0] - 2026-12-05

### Added

- **Colony paths on the map.** A new map layer, *Colony paths* (`nerocolonies:colony_paths`, world map by default),
  draws the paths a colony has laid as lines, for the same players who see its border: the owner, Chiefs and Allies.
  `map/PathLines` merges the laid cells into a few polylines (dead ends first, branches joined to the path they
  leave, only the ends and turns kept), at most 32 lines and 512 points per colony. Cells still waiting to be laid
  are never drawn. Paths are idle lines: nothing flows along them.
- **A card on the colony beacon.** Each colony on the *Colony borders* layer now has a beacon marker. Selecting it
  shows the link module's `summary` section for that colony alone (stage, population, food, morale, needs and the
  viewer's own role; membership only as a count). The card offers no actions.
- **Enemy alerts on the map.** When enemies enter a claim, the same players who get the `enemy` link alert (the
  colony's owner and access list) also get a located alert at the colony beacon (`map/ColonyMapAlerts`). It clears
  when the last enemy leaves, or after ten minutes. It names no player and carries no count.

### Changed

- Dependencies: Neroland Core 1.28.0 (the map layer API's lines, cards and located alerts), NeroEconomy 0.10.0
  and Nerospace 2.11.0 (both optional APIs), and the newest NeoForge, Forge and Fabric API patch builds on each
  Minecraft line.
- `ColonyLinkEvents.alertRecipients` exposes who a colony alert goes to, so the map alert reaches the same players.

### Privacy

- Nothing new is stored. Path lines come from cells the colony has already laid (no player's movement), the card
  shows only what the link module already shows that player, and a map alert is handed to Core's listeners and
  forgotten. The gallery's sandbox colony draws no line, card or alert.

## [1.0.3] - 2026-12-05

### Added

- **Several buildings at once.** A colony with more than one Builder now builds up to one site per Builder at
  the same time (at most `maxConcurrentBuilds`, default 3, range 1 to 8). Buildings still start in queue order:
  the next one starts only once every building ahead of it has laid its first block. Builders are shared out
  over the sites, each site keeps its own progress and reserved ground, and `/nerocolonies colony info` shows
  how many buildings are under way. Existing saves load unchanged.
- **Water and lava are cleared around buildings.** Builders clear water and lava (and seagrass and bubble
  columns) from a building's footprint and the block around it, up to its height, while they build, and keep
  finished buildings clear through the repair survey. Water fed from outside that band, such as a lake beside
  a building, is left alone, and buildings that are meant to hold water (farms, the harbour, the biodome) are
  skipped. `/nerocolonies colony clearfluids` (owner, Chief or operator) queues the clearing for every finished
  building at once. Config key `fluidClearingEnabled` (default on).

### Fixed

- The colony needs panel comes back after you leave and rejoin a world or server. Your game remembers which
  colonies you had it on for (their ids only, on your own computer) and switches it back on when you join.
  Hiding the panel or losing membership forgets that colony.
- Nerans at farms, quarries and pens now work their building's own field, quarry or pen. A trade's workplace
  is the spot just outside its building, which was not recognised as the building's, so those trades fell
  back to a field or pit of their own that a built-up colony rarely has room for, and stood at their posts.
- Farmers sow from the seeds they carry as well as from colony storage, so seeds from harvests and cut grass
  are planted straight away. Grass is cut for seed only when there are none.
- Upgrading a building takes the old level down. Old blocks in cells the new level leaves empty or above its
  height (such as the old roof) were left in place, so the new level appeared built on top of the old one. They
  now go into colony storage, a few a cycle, before the upgrade is finished. Only blocks the old level placed
  are removed.
- The colony day cycle keeps turning in dimensions whose clock cannot be read on Minecraft 26.x.

## [1.0.2] - 2026-12-05

### Changed

- The colony needs panel keeps its place in Neroland Core's shared notification stack, so other Nero mods'
  on-screen notifications stack below it instead of covering it.
- Requires Neroland Core 1.28.0.
- Build pins updated.

## [1.0.1] - 2026-12-05

### Fixed

- A Colony Depot's screen now takes items in all three rows. 1.0.0 gave a depot 18 slots, so only the first
  two rows of its chest-shaped screen were usable. A depot now holds 27 slots (three rows of nine), the same as
  a Storage Crate, and adds 27 slots to the colony's storage. Existing depots gain the extra row on load;
  nothing is moved or dropped.
- Breaking a Storage Crate or Colony Depot no longer drops the colony's whole stock. On Minecraft 1.21.5 and
  later the game's default removal step dropped everything the box could see, which is every item the colony
  holds. Now the goods move into the colony's other crates and depots, and only what does not fit drops where
  the box stood (everything, if it was the colony's last box).

### Added

- Create compatibility (optional data, loaded only when Create is installed): the Colony Beacon, Outpost Beacon,
  Colony Depot, Storage Crate, Oxygen Generator, Research Station and the four job stations are tagged
  `create:non_movable`. Each is recorded by its position (claim centre, storage box, life support, job board), so
  a contraption may no longer carry one away from its record. See the wiki page *Create compatibility*.

### Changed

- Dependencies: Neroland Core 1.26.4, NeroEconomy 0.10.0 (optional API), Nerospace 2.11.0 (optional bridge),
  and the newest NeoForge, Forge and Fabric API patch builds on each Minecraft line.

## [1.0.0] - 2026-12-04

The first full release. It ships, as one version, everything built since 0.11.0: sixteen steps that were
developed one after another and never released on their own. Each has its own section below, newest first.

### Pens keep other mods' livestock

#### Changed

- An animal pen now keeps an untamed, ownerless animal of a tamable kind when its kind is in
  `nerocolonies:penned`, so other mods' livestock built on the tameable animal type can be herded, bred,
  culled and tended. Somebody's pet (a tame animal, or one with an owner) is still always left alone, and the
  pen never tames an animal or gives it an owner: pairs are bred with no player cause, so young are born wild.
  The decision is `PenRules.claimedPet`; the pen-less breeding round uses `PenRules.mayBreedLoose` (a tamable
  animal only of a penned kind). NeroCreatures adds its four livestock species to the tag.
- An animal the colony may handle that stands inside a whole pen is marked persistent (vanilla's
  `setPersistenceRequired`, the flag a name tag sets), so it does not despawn out of the pen.

#### Privacy

- Nothing new is stored or sent. The persistence flag is a vanilla flag on the animal.

### Doors that open for Nerans

#### Added

- **Doors from other mods.** A new block tag, `nerocolonies:neran_doors` (shipped empty), lists doors that open for
  Nerans by themselves. Nerans plan their paths through a closed door in the tag and walk up to it; the door's own
  mod opens it. NeroSecurity (0.11.0 and later) adds its Security and Blast Doors. Wooden doors work as before.
- NeroColonies adds its Nerans (`nerocolonies:colonist`) to NeroSecurity's `nerosecurity:door_residents` entity
  type tag, so NeroSecurity's doors open for them inside the colony's claim (inert without NeroSecurity). The
  Gatehouse NeroSecurity ships for colonies uses one as its entrance.
- `entity/ai/nav/NeranNodeEvaluator` (the Nerans' walk evaluator, used by `NeranNavigation`); `ShippedDoorTagsTest`.

#### Privacy

- Nothing new is stored or sent. The tags are data; a door that opens for a Neran learns only that a Neran stands
  near it.

### Building morale

#### Added

- **Building morale.** A building morale file at `data/<ns>/nerocolonies/morale/<id>.json` names one to 16 mod
  buildings of its own namespace, each with a `bonus` of 1 to 10 morale points (the 0 to 100 morale scale; a
  research `morale_bonus` is 1 to 3). Loaded after blueprints; a file in an absent mod's namespace loads nothing,
  one in `minecraft` or `nerocolonies` is dropped, a broken one is dropped with a reason in `reload-check`.
  NeroDecor's Promenade is the first.
- **Buildings that lift spirits.** While a colony has a finished building a building morale file names, its morale
  target gains the best such building's `bonus`, next to the research morale bonus. Only the best building counts,
  never a sum. Morale is still clamped to 0 to 100 and still moves toward its target at `moraleChangeRate`. Never in
  the gallery's sandbox colony.
- Config: `moraleBuildingBonus` (default `true`) and `moraleBuildingBonusCap` (default 10, 0 to 10; 0 adds
  nothing).
- `/nerocolonies colony info` adds one line while a morale building stands; the gallery adds a `Raises morale`
  label line on a morale building.
- `tools/check_blueprints.py` checks the `morale` folder beside a blueprints folder, in both modes.
- `content/MoraleBonusDefinition`, `content/MoraleBonusRules` (pure, unit-tested, with an `examplemod` fixture)
  and `colony/ColonyMoraleBonus`; wiki page `Building-Morale.md`.

#### Privacy

- Nothing new is stored. A colony's building morale is worked out from its finished buildings, kept in session
  memory, holds nothing player-shaped and is forgotten with the colony and when the server stops.

### Export sales

#### Added

- **Export sales.** An export sales file at `data/<ns>/nerocolonies/export_sales/<id>.json` names one to 16 mod
  buildings of its own namespace, each with an `items_per_sale` of 1 to 3456. Loaded after blueprints; a file in
  an absent mod's namespace loads nothing, one in `minecraft` or `nerocolonies` is dropped, a broken one is
  dropped with a reason in `reload-check`. NeroEconomy's Trading Post is the first.
- **Selling without a trip to the beacon.** While a colony has a finished building an export sales file names,
  the colony cycle sells up to the best such building's `items_per_sale` export items every
  `exportAutoSaleIntervalCycles` colony cycles. It is the beacon's own sale (`ExportBuffer.sell`, now with an
  item limit): same prices, same payee (the colony's owner, online or not), same currency path, request keys,
  daily budgets, sale tally, record gate and threshold channel. A refusal leaves the goods in the buffer for the
  next try. No price bonus. Never in the gallery's sandbox colony. Nobody is messaged.
- Config: `exportAutoSale` (default `true`) and `exportAutoSaleIntervalCycles` (default 60, 1 to 10000).
- `/nerocolonies colony info` adds one line while a selling building stands; the gallery adds a `Sells exports`
  label line on a selling building.
- `tools/check_blueprints.py` checks the `export_sales` folder beside a blueprints folder, in both modes.
- `content/ExportSaleDefinition`, `content/ExportSaleRules` (pure, unit-tested, with an `examplemod` fixture)
  and `colony/ExportAutoSale`; wiki page `Export-Sales.md`.

#### Privacy

- Nothing new is stored. When a colony last sold on its own is kept in session memory, holds nothing
  player-shaped and is forgotten with the colony and when the server stops.

### Colony crops

#### Added

- **Colony crops.** A crops file at `data/<ns>/nerocolonies/crops/<id>.json` names one to 16 mod buildings of
  its own namespace and one to 16 crops (`seed` item, `crop` block, both of its own namespace; optional
  `min_field_level` 1 to 3, default 3; `keep` 1 to 256). Loaded after blueprints; a file in an absent mod's
  namespace loads nothing, one in `minecraft` or `nerocolonies` is dropped, a broken one is dropped with a
  reason in `reload-check`. Only a plain crop block without a block entity is accepted.
- **The Farmer grows them.** While a colony has a finished building a crops file names, its Farmers sow the
  listed seeds from colony storage, one per cell, in the outer ring of every field of at least
  `min_field_level` (32 of 80 cells at level 1, 40 of 120 at level 2, 48 of 168 at level 3); the inner cells
  always grow food, and a ring cell grows food while no resource seed is stored. Ripe means the crop's last
  growth stage (`CropBlock#isMaxAge`, as for wheat); the harvest goes to colony storage on the usual land
  rules, and the crop is replanted with its own seed. The existing field behaviour is extended, not
  duplicated.
- **Needs list.** When storage holds none of the seeds of a crop the colony's fields may grow and none is
  growing in a ring cell, the needs list asks for each such crop's `keep`, reason `crops` (after `machines`).
  A new reason value, so the link schema stays at 3.
- `/nerocolonies colony info` adds one line per colony crop (seed, seeds in storage, smallest field level).
- The gallery: a `Colony crops` label line on a crops building.
- `tools/check_blueprints.py` checks the `crops` folder beside a blueprints folder, in both modes.
- `content/CropDefinition`, `content/CropRules` (pure, unit-tested, with an `examplemod` fixture) and
  `colony/ColonyCrops`; wiki page `Colony-Crops.md`.

#### Privacy

- Nothing new is stored. Which crops a colony grows is worked out from its buildings, kept in session memory,
  holds nothing player-shaped and is forgotten with the colony and when the server stops.

### Colony power

#### Added

- **Colony power sharing.** A tending file's machine rule may carry `"power": { "share": <1..10000000> }`,
  marking its block as a power source. Once each colony cycle the colony draws from every power source of
  its own finished buildings, up to the rule's share, and gives the energy to the energy-taking blocks of
  its other finished buildings (at most 256) and to its oxygen generators. Power buildings never feed each
  other. Simulate, then commit, through Neroland Core's `EnergyLookup` (Forge Energy too on NeoForge and
  Forge), in up to 20 rounds; whatever a consumer does not take goes back to its source. The split is fair
  and deterministic (sources in order, consumers by water-filling, odd units to the first).
- **The guard.** Every access re-checks: a cell the colony's own finished building placed (or an oxygen
  generator in the claim, the one player-placed exception), the colony's dimension, a loaded chunk, inside
  the claim, still the expected block, energy on a face. Never in the gallery sandbox; never gates life
  support.
- Config `colonyPowerSharing` (default on) and `colonyPowerPerCycle` (default 200,000; `0` stops sharing),
  both server-authoritative.
- `/nerocolonies colony info` adds one line per power source reached last cycle (block, energy shared,
  consumers reached, or empty). No positions.
- The gallery: a `Shares power` label line on a power building, and a test that a power building takes its
  place in the mod district.
- `tools/check_blueprints.py` checks the `power` field.
- `content/PowerRules` (pure, unit-tested) and `colony/ColonyPower`; wiki page `Colony-Power.md`.

#### Changed

- A tending rule with only a `power` field is not tended for items, and a file of only such rules adds no
  Engineer. A rule must now list an input, fuel, output or power (the message says so).
- Oxygen generators file themselves with life support's new power registry whether or not they run, so a
  generator stopped for want of energy can be topped up.

#### Privacy

- Nothing new is stored. Power sources, consumers and last cycle's report are session memory, hold nothing
  player-shaped and are forgotten with the colony and when the server stops.

### Machine tending

#### Added

- **Machine tending.** A tending file at `data/<ns>/nerocolonies/tending/<id>.json` names one to 16 buildings
  of its own namespace and, for each machine block they place, its inputs, fuel and outputs: per stocked line
  how many to `keep` in the machine and a `reserve` colony storage keeps back, the faces items go in and come
  out through, and a `budget` (items per machine per colony cycle, default 16). Loaded after blueprints; a
  file in an absent mod's namespace loads nothing, one in `minecraft` is dropped, a broken one is dropped
  with a reason in `reload-check`.
- **The Engineer** (`nerocolonies:engineer`, the nineteenth trade, behaviour `nerocolonies:engineer`): one
  place per tended building, four per colony. It takes exactly what a machine is short of from storage
  (never below a reserve), walks it over, puts it in through the machine's faces, takes the outputs out and
  walks them to a Storage Crate or Colony Depot. Tending files add it to the tended buildings' `unlocks`;
  the blueprint files are unchanged.
- **The fallback.** A machine no Engineer tended within two colony cycles is fed and emptied by the colony
  cycle directly, against the same budget. Machines in unloaded chunks are skipped, never loaded.
- **The guard.** Every access re-checks that the cell is one the colony's own finished building placed with
  that block, in the colony's dimension, loaded, inside the claim, still that block and a container. Items
  move only through the faces the machine allows. Tending never opens, breaks, replaces or turns a machine.
- Needs reason `machines` for inputs and fuel storage cannot spare (appended; no link schema change).
- The gallery: an Engineer stall (furnace, hopper and barrel), and a `Tended machines` label line on a tended
  mod building.
- `tools/check_blueprints.py` checks the `tending` folder beside a blueprint folder, in both modes.
- Wiki page `Machine-Tending.md`.

#### Changed

- `ColonyRepairs.classify` moved its pure decision into `RepairRules.classify` (same order and result), so a
  running machine's state change is tested as sound.

#### Privacy

- Nothing new is stored. What tending remembers per machine is session memory with nothing player-shaped.

### Wonders

#### Added

- **Wonders.** A great building raised in phases. A wonder file at
  `data/<ns>/nerocolonies/wonders/<id>.json` names its phases (an upgrade chain of blueprints, phase 1
  at level 1), a `min_stage` (Thriving by default), the `colony_types` that may raise it and an
  `effect`. Phases are supply-only: each waits on the needs list (new reason `wonder`) until its whole
  bill is in storage and never blocks the rest of the queue. At most one of each wonder per colony.
  NeroColonies ships the framework and no wonder; Nerospace 2.9.0 ships the Terraforming Spire.
- **The terraform effect.** With Nerospace 2.9.0 or later, each completed phase of a `terraform` wonder
  sets a Nerospace overlay radius and an oxygen relief. The overlay spreads a few blocks per colony
  cycle, only while the wonder's chunk is loaded (nothing is loaded for it), reaches past the colony's
  claim up to the phase radius (kept inside the claim when `wonderTerraformPastClaim` is turned off),
  and never enters another colony's claim or outpost.
  Life support demand falls by the relief; a relief of 1 (the final phase) needs no oxygen at all.
- **The `nerocolonies:wonders` store** (colony id, wonder id, dimension, centre, two counts; no player
  data). Forgotten with the colony on every dissolve path and by the retention sweep; a record whose
  building or wonder is gone is forgotten on a healthy content load and its overlay rolled back.
- **Threshold channel `nerocolonies:wonder_phase`**: value = completed phases, scope = the colony.
- **Config:** `wonderTerraformPastClaim` (default `true`) and `wonderRingStepPerCycle` (default 2, 0 to 16).
- `/nerocolonies colony info` lists each standing wonder; the gallery gives every loaded wonder a row of
  its own, phase by phase, labelled `Wonder: <name>, phase <n> of <total>`.
- `tools/check_blueprints.py` checks the `wonders` folder beside a blueprint folder, in both modes.
- Wiki page `Wonders.md`.

#### Changed

- Needs and the link module's needs section may report the reason `wonder` (appended; no schema change).
- Requires Nerospace 2.9.0 to compile the optional Nerospace bridge (`nerospace_version`), for the new
  trusted terraform overlay calls. An older Nerospace at runtime simply has no wonder overlays.

### Planetary colonies grow up

#### Added

- **Planetary upgrade chains.** Each of the twelve planetary buildings (Regolith Dome, Sinter Kiln,
  Storm Shelter, Water Works, Cryo Habitat, Methane Plant, Forge Hall, Sulfur Vats, Amber Biolab, Sap
  Platform, Observatory, Lens Workshop) is now level I of a chain and names a level II as its upgrade.
  Levels II and III are shipped by Nerospace 2.8.0 as mod buildings, built from that planet's own
  blocks, together with a planetary farm (levels I to III) and a landmark for each colony type. The ids
  and footprints of the twelve level-I buildings are unchanged.
- **An upgrade into another mod.** A NeroColonies blueprint may name a mod building as its
  `upgrade_to`. Without that mod, or with a version of it that ships no buildings, the target is simply
  missing: the building has no upgrade, its plot reserves only its own footprint, and the load notes it
  quietly instead of warning on every reload. A missing level inside the blueprint's own namespace, or
  in a mod that does ship buildings, is still a warning.

#### Changed

- **The purity rule allows NeroColonies blocks.** A mod building may now also place `nerocolonies:`
  blocks and list `nerocolonies:` items as materials, because a building houses Nerans only through
  habitat blocks and gives work only through the work stations. Tags stay limited to the mod's own,
  `nerolandcore` and `neroland`. `tools/check_blueprints.py --mod` applies the same rule, and its
  default mode no longer checks an `upgrade_to` outside `nerocolonies`.

#### Not in this release

- The Farmer still tends only farmland, so a planetary farm's hydroponic trays are scenery: the farm
  works through its Farm Station (and, on level III, its Hydroponics Station) and teaches the farmer
  trade, but its field site works only on tillable or terraformed ground.
- A colony type whose planet Nerospace does not map (Europa, Titan) stays a generic colony.

### Other mods can build here too

#### Added

- **Mod buildings.** Another mod can ship colony buildings as blueprint JSON under
  `data/<modid>/nerocolonies/blueprints/`. A blueprint counts as a mod building when its namespace is
  not `nerocolonies` or `minecraft` and belongs to a loaded mod; there is no new blueprint field.
- **The purity rule.** A mod building may place only its own mod's blocks, Neroland Core's blocks and
  air, and its materials may name only its own or Neroland Core's items, or tags in its own namespace,
  `nerolandcore` or `neroland` (`c:` and vanilla tags are refused). It must list at least one material,
  may not be a Starter Works, and may upgrade only to a blueprint in its own namespace. A blueprint that
  breaks the rule is dropped with a reason in the load log. Styles from another namespace never restyle
  a mod building, and block swaps skip it.
- **Supply-only.** A mod building is never built from scrap or substitutes, and the colony starts one
  only when its whole bill of materials is in storage. It is never a stage requirement and never holds
  up the build queue: a hand-placed mod building waiting for its bill lets later plans go first.
- **Removing a mod.** On the first colony cycle after the server starts and after every reload, a
  colony forgets the buildings whose blueprint is gone: the building records, an active build or
  upgrade, hand-placed plans, work sites, path routes and the repair queue. Nerans who worked there lose
  their trade and are never removed; housing is recounted. Blocks in the world are never touched, so
  what is left stands as a ruin. Members online are told once per blueprint id. NeroColonies' own
  blueprints are never forgotten this way, and a failed content load forgets nothing.
- `tools/check_blueprints.py --mod <modid> <dir>` and the `ModBuildingValidator` class check a mod's
  blueprints offline against the same rules.
- The gallery puts every mod building in a district of its own, after the ordinary avenues, each
  labelled with the mod it comes from.

#### Not in this release

- A colony is checked only when it runs a cycle, so one whose beacon stays unloaded keeps its records
  until it next loads.
- A disabled datapack that shipped buildings under its own namespace is treated like a removed mod.
- Structure-backed mod buildings have their blocks checked in game only; the offline check covers their
  materials, stage and upgrade.

### The colony maintains itself

#### Added

- **Building repairs.** Each colony cycle the colony checks part of its finished buildings against
  their blueprints (`repairSurveyBlocksPerCycle` blocks, default 2048), building by building, in
  loaded chunks only, picking up where it stopped. A block is damaged only when the blueprint expects
  one and the cell holds air, fire, a plant or other block that gives way, or a fluid. Any other block
  is somebody's change and is left alone for good. Buildings being upgraded, buildings whose plot is
  the active site, and every cell of the active site are skipped. Damaged cells wait on a repair
  queue (at most 512 per colony).
- **Builders and Masons repair.** A Builder with nothing under construction repairs before it lays
  paths; a Mason with no workshop batch to make repairs instead of standing at its post. One block per
  stroke, walked to first, laid the way the build loop lays it. Each repaired block takes one item from
  colony storage: the building's own blueprint material that the block is, otherwise the block's own
  item. A repair is productive work.
- **Repair materials on the Needs list.** A queued block whose material is not in store waits, and the
  material shows on the Needs list (reason `repair` on the link). No morale effect.
- **Path and light upkeep.** A laid path cell that was dug up or turned back into ground is laid again
  through the normal path work; anything else built over it is forgotten. A recorded path light that no
  longer stands is set again by the Lamplighter.
- **Work-site rings.** A working quarry or field that loses a fence post or corner light is fenced and
  lit again by its own worker (checked at most once a colony cycle). A dug-out quarry is never dressed
  again.
- A new Neran status, Repairing.
- `/nerocolonies colony repairs`: how many blocks are queued here and how many wait for materials
  (counts only, for the colony's members).
- Config keys `selfRepairEnabled` (default on) and `repairSurveyBlocksPerCycle`.
- The gallery's works row has a repairs exhibit: a whole wall beside the same wall with blocks
  missing. `gallery clear` removes it.

#### Changed

- With self-repair on, the Lamplighter no longer forgets a laid path cell the moment it is dug up;
  the repair check decides whether it is laid again.

#### Not in this release

- Nothing about repairs is saved: after a restart the survey finds the damage again.
- No Neran works the gallery's repairs exhibit; the gallery's sandbox colony never surveys or repairs.
- The colony cycle never repairs on its own: with no Builder or Mason, damage waits.
- Pen rings were already kept whole; nothing changes for pens.

### Six new trades

#### Added

- Six new trades, each with real work and a small fallback output for quiet days:
  - **Fisher**, from the new Fishing Hut. It finds a shore cell beside open water (at least three
    connected source cells, inside the claim and near its hut), stands there and lands one fish every
    20 to 40 seconds: cod, salmon, pufferfish or, rarely, tropical fish. The catch is carried on foot.
    It never changes a block.
  - **Rancher**, a second worker at the Beastkeeper's Kennel. From outside the pen fence it shears
    sheep that have wool, milks one cow per round when an empty bucket is in storage (the bucket is
    taken and a milk bucket stored), and picks up items lying in the pen. While a Rancher works at a
    pen, the Beastkeeper leaves the picking up to it.
  - **Miller**, from the new Mill. Wheat into bread, bones into bone meal and sugar cane into sugar,
    always keeping a reserve of each input (16 wheat, 4 bones, 8 sugar cane) and stopping at 64 of a
    product.
  - **Mason**, from the new Mason's Yard. First the colony style's paving block when it can be made
    from something the colony gathers, then cobblestone into stone bricks, stone into smooth stone and
    clay balls into bricks. It always keeps 64 cobblestone for building and paving and makes no more
    than 128 of a product.
  - **Lamplighter**, from the Planning Hall. It walks the paths the colony has laid and sets a light
    beside roughly every eighth cell: a fence post with a lantern when storage holds both, otherwise a
    torch. Never on a path, a building's ground, a plot, a work-site reserve or the active site; every
    block comes from storage.
  - **Porter**, a second trade at the Hauler's Depot. It picks up loose items in the claim (lying at
    least five seconds, not in a pen, not in the gallery sandbox and not within four blocks of a
    player) and takes over the load of a Miner, Farmer or Forester carrying 16 or more items, never
    their tool.
- Three new buildings: Fishing Hut and Mill (Settled, farm) and Mason's Yard (Growing, industry).
  The Kennel now also unlocks the Rancher, the Hauler's Depot the Porter and the Planning Hall the
  Lamplighter.
- A new Neran status, Fishing.
- Config keys `lamplighterEnabled` and `porterEnabled`.
- The path store now remembers which path cells the colony laid (up to 4096) and where the
  Lamplighter set its lights (up to 1024), so spacing holds across restarts and a light knocked down
  is set again. Positions inside the colony's own claim only, no player data.
- The gallery has a stall for each new trade (a pond for the Fisher, a sheep for the Rancher), shows
  the three new buildings among the blueprints, and adds a lit path sample beside the path strips.
  `gallery clear` removes all of it.

#### Changed

- The Toolsmith can now make fishing rods and shears for the new trades.

#### Not in this release

- Fishing from boats, treasure and junk catches, and loot-table catches: the Fisher rolls a fixed
  fish table.
- Lamplighters do not light work sites or the space between buildings that has no laid path.
- The Porter does not move goods between boxes; it only picks up and takes over loads.

### Pens and goods on foot

#### Added

- Animal pens, a third kind of work site, owned by a Beastkeeper's building. A pen is 7, 9 or 11
  blocks square as the building goes from level 1 to 3, sited on flat, dry ground inside the claim,
  and holds up to 6, 10 or 14 animals of each kind. Its workers fence it in full with one closed gate
  facing the building and a light on each corner post; when it grows, the new fence is laid in full
  before the old one goes back to storage.
- The Beastkeeper works its pen from outside the fence. It herds stray cows, sheep, pigs and chickens
  (the `nerocolonies:penned` entity tag) in one at a time by walking behind them, never teleporting;
  the colony's own gate is opened only while the herded animal is within 4 blocks of it and closed
  straight after. It breeds the animals inside up to the cap, picks up items lying in the pen and,
  with `penCulling` on, culls surplus adults (never a baby, a named, tamed, leashed or ridden animal,
  and never below two adults). All of it counts as productive work. A Farmer breeds in a nearby pen
  when there is one, and as before otherwise.
- A new Neran status, Herding.
- Goods on foot. A Miner, Farmer or Forester now puts what it gathers into its nine-slot inventory and
  walks it to the colony's nearest Storage Crate or Colony Depot when the inventory is full, when it
  carries 32 items, or when its round is over. A load that cannot be walked in (no box in this
  dimension, a walk that takes too long or gets nowhere, the working day ending) is stored directly,
  and a drop that does not fit the inventory goes straight to storage. The Neran's own tool is never
  handed in.
- Config keys `animalPensEnabled`, `penCulling` and `carryGoodsOnFoot`. With `carryGoodsOnFoot=false`
  every drop goes straight to storage as before.
- The gallery now shows paths, work sites and pens: a level-3 quarry, field and animal pen with
  animals inside, and strips of trodden and paved path, each labelled. The sandbox records no work
  sites or paths, and `gallery clear` removes all of it, the animals included.

#### Changed

- A Neran that loses its housing now hands in what it carries before it leaves. A Neran whose colony
  has dissolved drops what it carries (its tool apart) where it stands, so goods are never voided.
- A Neran that dies or stops working while herding closes the pen gate first.

#### Not in this release

- Shearing in pens: the shearing call differs across the supported Minecraft lines, so the
  Beastkeeper does not shear yet.

### Work sites

#### Added

- Work sites. A Mine Head's quarry and a farm's field now belong to the building rather than to one
  Neran: the site is saved, so it is still there after a restart, and every Miner or Farmer who works
  at that building works the same pit or field. Two Miners at one Mine Head dig one quarry together.
- A site is found the first time a worker needs one, nearest its building first, with the same ground
  checks as before. Its reserve, the ground set aside for it, is sized for the building's top level
  plus a one-block rim (11 x 11 for a quarry, 15 x 15 for a field), lies inside the claim and stays
  clear of every building, every plot a building will need, the active construction site and every
  other site. Where no full reserve fits, a smaller one (the level-1 area and its rim) is used; such a
  site works but never grows.
- Sites grow with their building: a quarry is 5, 7 or 9 blocks square (always 16 deep) and a field 9,
  11 or 13 square as the building goes from level 1 to 3. A site never shrinks.
- Fences and lights. When they have nothing to dig, harvest, sow or till, a site's workers fence it
  with the colony style's look of spruce fence, leave a one-block way in, and put a lantern (or a torch)
  on each corner post, one block at a time from colony storage. With none in store the cell waits.
  When a site widens, the old fence goes back to storage and a new one is laid around the bigger area.
  Fencing is not counted as productive work.
- A quarry dug out at its biggest size is marked exhausted; its Miners stand their post and the
  colony's fallback production carries on.
- Config keys `workSitesEnabled` and `workSiteDressing`.
- The `nerocolonies:work_sites` saved data: per colony, up to 64 sites with their kind, building,
  reserve, level, dig and fence progress. Positions inside the colony's own claim only, no player
  data; forgotten when the colony dissolves and pruned with it. A site whose building is gone is
  dropped (the pit or field stays in the world).
- Wiki page: Work sites.

#### Changed

- New buildings, plots and hand-placed plans keep the usual two-block street gap from a work site, and
  paths no longer run through one (they may run beside it).
- Miners and Farmers no longer pick a fresh pit or field each session. With `workSitesEnabled=false`,
  or at a workplace that is not inside a building, they still do, as before.

### Neran-laid paths

#### Added

- Neran-laid paths. From Settled, while nothing is under construction, the colony plans a walking
  route from each finished building's front to the beacon, one building per cycle, nearest first.
  Routes step at most one block up or down, stay inside the claim, never cross a building's ground or
  the active site, and prefer ground that already carries a path, so they join into a street network.
  Nothing is loaded for a route; a building with no route is retried after another one finishes.
- Two grades. From Settled, grass and dirt become dirt paths. From Thriving, the colony paves with its
  style's look of cobblestone (cobblestone, sandstone in Dune Outpost, cobbled deepslate in Void
  Station), one block from colony storage per cell, and later paves the dirt paths it laid. The block
  a road replaces, and any plant cleared above it, goes to colony storage; with no paving block in
  stock a cell waits.
- Builders lay the queued cells between buildings, one block per stroke, as productive work. In a cycle
  where no Builder laid one, the colony lays up to `pathCellsPerCycle` cells itself.
- Nerans walk faster on a path inside their own colony's claim (`pathSpeedBonusPercent`, 20% by
  default). The bonus is a transient modifier and is never saved.
- Block tags `nerocolonies:path_ground` (where a path may go; includes Nerospace planet ground as
  optional entries), `nerocolonies:trodden_ground` (what becomes a dirt path) and `nerocolonies:paths`
  (what counts as a path).
- Config keys `pathsEnabled`, `pathCellsPerCycle` and `pathSpeedBonusPercent`.
- The `nerocolonies:paths` saved data: per colony, the buildings already routed or found unreachable
  and the cells still to lay or pave. Positions inside the colony's own claim only, no player data;
  forgotten when the colony dissolves and pruned with it.
- Wiki page: Paths.

#### Changed

- A Builder with no build cell to work on now lays path cells instead of idling.

### Tiered buildings

#### Added

- Tiered buildings with a reserved plot. A building whose upgrade chain grows is sited on a plot as
  wide and as deep as its biggest level when the ground allows it; otherwise it is built on its own
  footprint and grows later only if the ground around it is free. Each bigger level fills more of the
  plot, the old level's unused blocks are taken down into colony storage, and working blocks stay
  where they were.
- Three growing chains: Farm Plot (5 × 5) → Farm Plot II (9 × 9, Growing) → Farm Plot III
  (13 × 13, Thriving); Lumber Yard (9 × 9) → II (13 × 13, Growing) → III (17 × 17, Thriving); and
  Mine Head (7 × 7) → II (11 × 11, Growing) → III (15 × 15, Thriving). The first level of each is
  unchanged.
- A building without a plot (built where none fitted, or finished before plots existed) claims one
  around itself when its upgrade grows, if the ground allows; otherwise it stays at its level.
- The Colony Planner reserves the plot for a hand-placed building when it fits, and otherwise accepts
  the building on its own footprint.
- Storage Crates and Colony Depots open like a chest, on their own slots (three rows for a crate,
  two for a depot), titled `Storage Crate 2 (this one)`. Arrows in the title bar look into the
  colony's other boxes, the room capacity modules add and any goods left in locked slots; clicking
  the `2 / 6` label goes back to the box you opened. It replaces the 54-slot pages that always
  opened on page 1.
- A storage fill bar under the slots (`48 / 108 slots used`), amber at 90% and red when full, with a
  tooltip giving the unlocked slots and how many more crates and depots could add.
- The owner can rename the colony from the beacon screen: a Rename button beside the name opens a
  text field (Save or Enter keeps it, Esc cancels).
- "Show colony needs" on the beacon's Needs tab keeps the colony's top six needs in a small panel on
  screen while you play, refreshed every two seconds. Members only; it lasts for the session. New
  payloads `nerocolonies:needs_watch` (serverbound) and `nerocolonies:needs_hud` (clientbound).

#### Changed

- The beacon's Needs tab is laid out afresh: the list sits closer, the hint follows it on up to two
  lines, "Show colony needs" has a full-width row above the build estimate, and the estimate column
  drops to the tooltip when keeping it would cut a need's name. The Rename button sits beside the
  stage chip, clear of the colony name.
- The storage screen is chest-sized, its arrows sit in the title bar, and its "Unlocked: N / 270"
  line was replaced by the fill bar under the slots.
- PRIVACY: the needs overlay watch list is memory-only per-player state.
- Wiki: Colony basics (renaming), Construction (needs overlay, storage screen) and Data storage
  (kept in memory only).

- An `upgrade_to` successor may now be bigger than the level before it. One that is narrower or
  shallower is reported as IGNORED and is never upgraded to.
- A blueprint's `max` counts every building of its chain, whichever level it has reached, so an
  upgraded building no longer frees a place for another first level. This also applies to the
  Neran Cottage and Watchtower chains.
- The save gains two optional fields in `nerocolonies:construction`: a finished building's `plot`
  and the building under way's `active_plot`. Worlds saved by 0.11 load with no plots.
- `tools/check_blueprints.py` accepts growing chains and checks that each chain's plot fits the
  default footprint limit.
- Wiki: Buildings (Plots, the new levels), Content format, Progression and Data storage.

#### Fixed

- The needs overlay is switched off cleanly when the colony it follows no longer exists, instead of
  reading a missing colony.

## [0.11.0] - 2026-12-03

### Added

- Building styles. A datapack can give a colony's buildings a different look in
  `data/<namespace>/nerocolonies/styles/<path>.json`: per building, a new layout (a structure-block
  `.nbt` file or a `palette` and `layers` grid) and, if wanted, a new bill of materials. A restyled
  building keeps every gameplay field of the standard one and must keep its width and depth.
- The owner or a Chief picks a colony's style with a button in the beacon's Colony tab or with
  `/nerocolonies colony style set <colony> <style>`; `/nerocolonies colony style list` shows what the
  server offers. A new style applies to the next building the colony starts. Standing buildings,
  the one under construction and upgrades keep the style they were built in.
- Two built-in styles: Dune Outpost (sandstone, terracotta, acacia) and Void Station (deepslate, warped
  timber, soul lanterns, cyan glass).
- A style can swap blocks across every building with a `blocks` map (keeping block states, and
  swapping the bill of materials to match), so a small file restyles every building, including
  buildings other packs add. A style that restyles nothing is not offered.
- The beacon's Colony tab always shows the Building style row.
- `/nerocolonies colony info` shows the colony's style, and `/nerocolonies reload-check` counts the
  loaded styles and lists anything a style file had to skip.
- Wiki: a new Colony styles page with a step-by-step tutorial for making a style pack.

### Changed

- The saved construction and life records gain an optional style id. Worlds from earlier versions
  load unchanged, in the standard look.

## [0.10.4] - 2026-12-03

### Changed

- Build: the Gradle scripts use neroland-gradle 0.2.0. Maven Central dependencies are fetched through Google's
  mirror first, so release builds stall less often when Maven Central is slow (`-Pneroland.centralMirror=false`
  turns the mirror off).
- Build: the shared plugins now know which JEI Fabric artifacts exist for each Minecraft line, so the
  `jei_fabric_<mc>=false` overrides in `gradle.properties` are gone.
- The GitHub wiki copy of each page now opens with a link to the same page on nerolandmc.net (wiki publish workflow only; the mod is unchanged).

## [0.10.3] - 2026-12-02

### Changed

- Build: the Gradle scripts now use the shared Neroland convention plugins (`za.co.neroland.*` from
  [neroland-gradle](https://github.com/Neroland/neroland-gradle)), so they hold only what NeroColonies does
  differently.

### Fixed

- The 26.x jars now declare an upper Minecraft bound (for example `[26.3,26.4)` on NeoForge, `>=26.3 <26.4` on
  Fabric), so they no longer claim to load on newer Minecraft versions they were never built for.
- Forge: `mods.toml` now declares the minimum Forge build NeroColonies was compiled against, and the bundled
  Sentry is the same version (8.64.0) the mod compiles against instead of 8.45.0.
- Forge 1.20-1.20.4: the jar manifest now names the mixin config (with its refmap), as Forge before 1.20.5
  expects.
- Build: a comment-only root `build.gradle.kts` is back so Dependabot's Gradle updates work again; Gradle never
  evaluates it.

## [0.10.2] - 2026-12-01

### Changed

- Build: every Gradle script is now Kotlin DSL (`settings.gradle.kts`, `stonecutter.gradle.kts` and each loader's
  `build.gradle.kts`). The conversion is one to one: the jars, their contents and the build tasks are unchanged. The
  unused root `build.gradle` is gone.

## [0.10.1] - 2026-11-27

### Fixed

- The NeoForge 1.20.2 and 1.20.3 builds failed to publish because NeroEconomy 0.8.1 has no jar for those lines. They
  now compile the optional NeroEconomy bridge against its 1.20.4 build, which has the same API. Nothing is bundled
  and NeroEconomy stays optional.

## [0.10.0] - 2026-11-27

### Added

- Builds for Minecraft 1.21.3, 26.1 and 26.1.1 on Fabric, Forge and NeoForge, and for NeoForge 1.20.2 and 1.20.3,
  matching Neroland Core's cells. Nerospace has no build for these lines yet, so its colony types and breathability
  checks are off there (every colony is generic), and NeroEconomy has none either, so its paid features stay off.
  JEI has no build pinned for them, so the JEI recipe pages are left out of those jars. On NeoForge 1.20.2 machines
  expose energy, gas and items through the older capability system.

### Changed

- The planetary amber, hematite and voidglass tags name the Neroland Core items (`nerolandcore:`), since
  every Nero ore moved to Core 1.25.0.
- Requires Neroland Core 1.25.0 or newer.

## [0.9.1]

- Minecraft 1.20 through 1.20.6 on Fabric, 1.20 through 1.20.4 and 1.20.6 on Forge, and 1.20.4 through 1.20.6 on NeoForge.
- Minecraft 1.20.5 on NeoForge 20.5.21-beta, with Neroland Core 1.24.0 or newer.

## [0.9.0] - 2026-11-22

### Added

- NeroColonies' records are part of Neroland Core's `/neroland data exportme` (the same document as `/nerocolonies data export`), built in memory and never written to disk. Requires Neroland Core 1.20.1.
- Neroland Core's land-protection check: other Neroland mods now treat colony claims as protected land. World effects with no player (radiation, explosions, automated breaking) leave a claim alone, and a player may act inside one only if they could build there (Owner, Chief, Ally or operator; never an Enemy).

### Fixed

- Error reporting no longer shares Sentry's global client with other mods. Every Neroland mod bundles the same Sentry library, so only the last mod to start kept reporting and its filter dropped everyone else's reports; NeroColonies now reports through its own client. Handled-error labels now reach the report too (they were set in a scope Sentry 8 never attached).

## [0.8.2] - 2026-11-26

### Added

- New milestones `nerocolonies:population_25` and `nerocolonies:population_50`, opened for the colony's owner the first time it reaches that population. NeroTrophies uses them.

## [0.8.1] - 2026-11-21

### Changed

- Hovering a gauge now shows what it is, how much, and the rate.

- Transitioning to stable versions: the alpha/beta label is dropped from the version number, so this release is **0.8.1** (previously 0.8.1-beta.1). Nothing else changes with the version label.

## [0.8.1-beta.1] - 2026-11-16

### Added

- Map layers through Neroland Core's map API: colony borders, colony buildings and outposts for the colony's owner, Chiefs and Allies, with Storage Crates and Colony Depots shown to the owner and Chiefs only. Shown by a map mod that reads Core's map registry; nothing changes without one.

### Dependencies

- Updated Neroland Core from 1.17.0 to 1.19.0 (1.19.0 adds the map API).
- Updated NeroEconomy from 0.5.0-beta.1 to 0.5.1-beta.1.
- Updated Fabric Loader from 0.19.5 to 0.20.1.
- Updated Fabric API (Minecraft 1.21.1) from 0.116.17+1.21.1 to 0.116.18+1.21.1.
- Updated Fabric API (Minecraft 26.3) from 0.162.0+26.3 to 0.166.2+26.3.
- Updated NeoForge (Minecraft 1.21.1) from 21.1.265 to 21.1.266.
- Updated NeoForge (Minecraft 26.1.2) from 26.1.2.116 to 26.1.2.126.
- Updated NeoForge (Minecraft 26.2) from 26.2.0.90 to 26.2.0.93.
- Updated NeoForge (Minecraft 26.3) from 26.3.0.76 to 26.3.0.103.
- Updated Forge (Minecraft 1.21.1) from 1.21.1-52.1.20 to 1.21.1-52.1.21.
- Updated Forge (Minecraft 1.21.11) from 1.21.11-61.2.4 to 1.21.11-61.2.5.
- Updated Forge (Minecraft 26.1.2) from 26.1.2-64.1.4 to 26.1.2-64.1.6.
- Updated Forge (Minecraft 26.2) from 26.2-65.1.4 to 26.2-65.1.6.
- Updated Forge (Minecraft 26.3) from 26.3-66.0.11 to 26.3-66.1.8.
- Updated JEI (Minecraft 1.21.1) from 19.70.0.468 to 19.70.0.469.
- Updated JEI (Minecraft 1.21.11) from 27.54.0.115 to 27.54.0.116.
- Updated JEI (Minecraft 26.1.2) from 29.47.0.109 to 29.53.0.115.
- Updated JEI (Minecraft 26.2) from 30.42.0.236 to 30.48.0.244.
- Updated JEI (Minecraft 26.3) from 31.12.0.65 to 31.17.0.113.
- Updated the EMI port for Minecraft 26.3 to build+62 on Fabric and NeoForge.
- Updated Stonecutter from 0.9.8 to 0.10.
- Updated the Gradle distribution from 9.8.1 to 9.9.1.
- Updated the Sentry Java SDK from 8.60.0 to 8.64.0.

## [0.8.0-beta.1] - 2026-11-15

Storage and work: a colony keeps its goods in Storage Crates, building materials stay in storage until
they are used, the colony eats from what it stores, and every Neran trade now does its job in the
world. Existing worlds load: depots already standing register as storage the first time their area
loads. **Client and server must both run 0.8.0** (new block, a new storage menu layout and a fourth
beacon module slot).

### Added

- **Storage Crate.** A new block where a colony keeps its goods. Each crate in the claim adds 27 slots
  of colony storage and opens onto the same shared stock as every Colony Depot (which now adds 18).
  Crafted from a chest, two barrels and two iron ingots.
- **Storage pages.** Colony storage can now grow to 270 slots; the crate and depot screen shows one
  page of 54 at a time with page buttons.
- **All four module types fit in the beacon.** The beacon has four module slots (was three), so Speed,
  Efficiency, Range and Capacity can all be installed at once. Speed modules in the beacon now make
  construction faster.
- **Nerans build by hand, and nobody stands idle.** While Nerans are at a building site they lay the
  building themselves, one block per stroke, at the same overall rate the colony builds at (the
  colony only places blocks on its own when nobody is on site, such as when the area is unloaded).
  Every adult without a trade of its own, the founders included, goes to the site as a labourer, and
  when nothing is being built a labourer gathers wood around the claim. Nerans work once a second,
  and the work swing now shows on 26.3 too.
- **Livestock breeding.** Beastkeepers, and Farmers between rounds of their field, breed the colony's
  animals: two grown animals of a kind inside the claim are fed their breeding food from colony
  storage, up to 12 head of a kind. Tamed animals and the colony's guardians are left alone.
- **Job stations make real workers.** A Neran without a trade who works a job station works as the
  trade that station belongs to: at a farm or hydroponics station it farms around the station, and
  at a refinery station it digs a quarry right beside the station. A Farmer with no seed in storage
  cuts wild grass for it.
- **`/nerocolonies colony workers`** lists what each loaded Neran of the colony you stand in is
  working as, its job, workplace distance, part of the day and status.
- **Nerans really work.** Every trade now does its job in the world. Farmers lay out and keep a 9 x 9
  field near their workplace (water in the middle, grass and dirt tilled to farmland), sow it from the
  colony's wheat, carrot, potato and beetroot seeds, and harvest and replant it. Foresters walk to the
  nearest tree in the claim, fell all of it, replant a sapling and gather the saplings, sticks and
  apples it drops. Miners dig a 5 x 5 quarry with a spiral stair down its rim, up to 16 deep, breaking
  only blocks in the new `nerocolonies:quarryable` tag. Builders work the cell being laid at the
  building site. Haulers carry food from storage to the beacon's supply slots when rations run short
  and take stored tools to Nerans that lack them. Cooks cook raw food in storage (and bake bread from
  wheat). Toolsmiths make missing trade tools from their real cost and hand them over. Researchers
  refine what the next research is missing (sand to glass, raw ores to ingots, cane to paper, paper and
  leather to books). Quartermasters walk the stores and merge part stacks to free slots. Every drop goes
  to colony storage, and every block change follows the colony's land rules.

### Fixed

- **Cottages and other homes now raise housing wherever they stand.** The housing count only looked
  6 blocks below to 12 above the beacon, so a home the colony built on lower or higher ground in the
  claim never counted. Homes in the colony's own finished buildings now count at any height.
- **Housing stopped updating in a busy colony.** The housing count read the claim a couple of chunks
  a second and started over whenever a building finished, so a colony finishing buildings faster
  than that (Speed modules, a claim widened by Range modules) never finished counting and its
  housing stayed where it was. A count under way now finishes and the next starts straight after,
  and a whole count takes about ten seconds however big the claim is.

### Changed

- **A colony needs somewhere to keep its goods.** A colony with no Storage Crate or Colony Depot has
  no storage: placing one is its first need, "Give needed items" asks for one, and the Starter Works
  wait for it. Existing colonies without a crate or depot need one placed before they can store
  anything; their goods stay safe in the colony's store meanwhile.
- **Materials stay in storage until they are used.** A building no longer takes all its materials at
  once: it takes each cycle's share as its blocks go up, and the rest stays in the crates where you
  can take it back out. Taking materials out makes the need show again and pauses the Starter Works
  (later buildings drop to the slow scrap rate) until they are returned. Builds already under way
  that had paid up front keep running.
- **Breaking a crate or depot no longer strands or loses goods.** The goods are packed into the
  colony's other crates and depots, and only what no longer fits drops where the block stood (all of
  it, if it was the last one).
- **The beacon screen opens on the Needs tab**, now the first tab in the rail.
- **Food in storage feeds the colony.** Food in the colony's Storage Crates and depots now counts
  towards its food: each cycle the colony tops its rations up from storage to eight cycles' worth,
  staples first, keeping 16 of each crop its Farmers plant back as seed (the rest stays in the
  crates). The needs list counts stored food, and "Give needed items" now takes food for the food
  need and puts it in storage. The export buffer is never eaten from.
- **Real work replaces the dice roll while a Neran is working.** A trade's `outputs` are still rolled
  on the colony cycle for any Neran that has not gathered for real in the last two cycles, so a colony
  nobody is near keeps producing; a Neran that is harvesting, felling, digging or refining is not paid
  twice. While a Hauler or Toolsmith is at work, tools are carried over by hand instead of being issued
  on the colony cycle, and a Toolsmith-made tool now costs the tool's real recipe (an iron hoe is two
  iron ingots and two sticks) rather than one iron ingot.

## [0.7.1-beta.1] - 2026-11-14

### Fixed

- **EMI: crash while EMI reloads ("Rendersystem called from wrong thread").** Seen on Forge 26.1.2 with EMI. The
  colony info pages laid out their text while EMI was building its lists on a background thread, which touched
  the renderer and crashed the game. The text is now laid out the first time a page is shown, on the render
  thread. The pages look the same. JEI was not affected.

## [0.7.0-beta.1] - 2026-11-08

Planetary colonies: a colony founded on a Nerospace planet takes that planet's colony type and gets its
own buildings, trades and research. Existing worlds load unchanged. **Client and server must both run
0.7.0** (the colony screen now carries the colony type, so a 0.6 client cannot join a 0.7 server).

### Added

- **Colony types.** A colony founded on Luna, Mars, Cindara, Glacira, Greenxertz or Nyxara (Nerospace
  2.0 or later) becomes a Lunar Outpost, Martian Settlement, Ember Forge, Cryo Station, Canopy Commune
  or Twilight Enclave. Everywhere else (Earth, the orbital station, other mods' dimensions, or any
  world without Nerospace) a colony stays a plain colony, exactly as before. The type is chosen once,
  when the beacon founds the colony. Outposts follow their parent colony's type.
- **Six planetary profiles**, each with two buildings, two jobs and one research node in a new
  *Planetary* research branch: regolith sintering and Helium-3 extraction on Luna, water extraction
  and hematite smelting on Mars, sulfur refining and ember smelting on Cindara, methane cracking and
  methane power on Glacira, sap tapping and amber biotech on Greenxertz, voidglass grinding and lens
  crafting on Nyxara, plus Helium-3 and voidglass-lens exports. Inputs are item tags with plain
  Minecraft fallbacks; the two jobs and exports that make a Nerospace item are skipped quietly when
  Nerospace is not installed. See the new wiki page *Planetary Colonies*.
- **`colony_types` datapack filter.** Blueprints, jobs, research nodes and export entries accept an
  optional `colony_types` list. Without it, content is available to every colony (all existing
  content). An unknown type name is reported by `/nerocolonies reload-check`, never a load failure.
- **Terraform claims.** With Nerospace 2.0 installed, Nerospace's reversible terraforming overlays are
  allowed only wholly inside one colony's claim, by a player who may build there.
- NeroLink: the `colonies` section reports each colony's `colony_type` (link schema version 3).

### Changed

- Nerospace is now compiled against its public API (2.1.1-beta.1) instead of being probed by reflection. It
  stays optional; without it nothing changes. Nerospace 1.x still works: colonies there stay plain.

### Notes

- **Colonies founded before this update stay plain colonies**, even on a planet: a type is only ever
  chosen at founding, never re-derived for an existing colony.

## [0.6.1-beta.1] - 2026-10-31

### Changed

- Release uploads now target CurseForge and GitHub Releases only.
- Removed automatic project description and gallery uploads.
- Renamed the website overview source to `art/description.md` and refreshed public documentation links.

## [0.6.0-beta.1] - 2026-10-30

First NeroColonies builds for Minecraft 1.21.x, and recipe-book unlocks for every recipe. Existing
worlds load unchanged. **Now requires Neroland Core 1.17.0 or later** on every Minecraft version.

### Added

- **Minecraft 1.21.x builds.** NeroColonies now also builds for Minecraft 1.21.1, 1.21.4, 1.21.5,
  1.21.8 (also runs on 1.21.7), 1.21.10 (also runs on 1.21.9) and 1.21.11, on NeoForge, Fabric and
  Forge, next to the 26.x jars. The 1.21.x jars need Java 21. Colonies, Nerans, jobs, research,
  construction, the colony screens, optional NeroEconomy export sales, saved data and player-data
  erasure work the same as on 26.x; JEI info pages are included. On 1.21.1 the recipes are converted to
  that version's format at build time. **Not on 1.21.x yet:** EMI info pages (EMI has no release for
  most 1.21.x lines). On 1.21.2 to 1.21.10 a Neran's tool swing is not animated, because
  those versions do not pass the swing to the model.

### Changed

- **Now requires Neroland Core 1.17.0 or later.**

### Fixed

- Crafting recipes now unlock in the recipe book the first time a player picks up one of their ingredients (20 recipe-unlock advancements, generated by `tools/gen_recipe_unlocks.py`; run it again after adding a recipe, `--check` verifies).

## [0.5.1-beta.1] - 2026-10-20

### Changed

- **Saved data now uses Neroland Core's shared crash guard.** Every NeroColonies store (colonies,
  roles, life, stores, construction) loads through Core's `SavedDataRecovery` instead of a private
  copy, so a corrupt or unreadable file now rolls back to Core's last-known-good backup before
  falling back to a fresh store. The player-data erasure hook rewrites that backup for every store
  it purges (the colony index and Chief/Enemy lists always; the per-colony stores when a colony is
  dissolved), so an erasure request reaches the backup file in the same request (POPIA/GDPR).

### Removed

- The private `data/SavedDataRecovery` copy, superseded by Core's.

### Fixed

- **Block and loot drops work as intended on Minecraft 26.3** (NeoForge, Fabric and Forge). Minecraft
  26.3 changed the loot-table file format and silently ignores the old one, so conditions and drop
  modifiers (explosion survival, door/slab block-state checks, drop counts, random chances) were skipped.
  The 26.3 builds now ship every loot table in the new format. 26.1.2 and 26.2 were not affected.

## [0.5.0-beta.1] - 2026-10-11

The quest release: a quest chapter, the milestone gates and world channels that drive it, and two
quest rewards a colony can receive. Requires Neroland Core 1.15.0.

### Added

- **A quest chapter.** Ships a NeroQuests quest pack — chapter `nerocolonies:colony_chronicle`
  *Colony Chronicle*, 22 quests — that appears in the quest book when NeroQuests is installed and
  is inert otherwise: no dependency in either direction, the pack is data and lang inside this jar.
  Fourteen personal quests follow one player's colony (the beacon, the Colony Planner, each stage
  from Settled to Metropolis, life support online, food secure, the first research node, the first
  export sale, the first outpost, self-sufficiency); eight *world log* quests record, once for the
  whole server, the first colony to reach each stage, to recover its air, its larder or its morale,
  and to pass twenty-five Nerans. Quests after the beacon are hidden until the player's
  `nerocolonies:established` gate is open.
- **Nine record gates.** Player-scope Core gates written as personal milestones and never read:
  `stage_settled`, `stage_growing`, `stage_thriving`, `stage_metropolis` (for the owner and every
  online member when a colony advances), `life_support_online` and `food_secure` (the owner, on the
  first colony cycle with life support holding, or food in store and nobody starving),
  `first_research`, `first_export` (the owner) and `first_outpost` (the placing player). They have
  no `requires`, gate nothing and ship as datapack files under `data/nerocolonies/neroland_gates/`.
- **Three threshold channels.** `nerocolonies:population` fires when a colony's roster crosses 10,
  25 or 50 in either direction; `nerocolonies:research` fires on each research unlock with the
  colony's node count; `nerocolonies:exports_shipped` fires on each export sale with the colony's
  sale count. Scoped to the colony id like every other channel, behind `thresholdEventsEnabled`.
- **Two quest rewards.** A pack may name the hook gates `nerocolonies:hook/supply_drop` (a fixed
  crate — 32 cobblestone, 32 oak planks, 16 oak logs, 16 bread, 4 lanterns — lands in the completing
  player's own colony store; what does not fit is skipped) and `nerocolonies:hook/morale_boost` (the
  colony's morale rises by 15 points, capped at 100, and drifts back to its target at the usual
  rate). Both go to the colony, so an offline player's colony receives them at once; a player who
  owns no colony keeps the reward until they found one. The gallery sandbox receives nothing.
- A JUnit check of the shipped pack against the pack rules (translation keys, scope, reward types,
  and that every gate a quest names is a file this mod ships).

### Changed

- **Requires Neroland Core 1.15.0** (was 1.13.0) for the offline-capable gate writes and sourced
  threshold crossings. The loader ranges derive from the pin as before.
- **Gate writes no longer wait for the owner to be online.** `nerocolonies:self_sufficient` and
  the record gates are written through Core's UUID overloads; the self-sufficiency gate still
  honours its `requires` before opening.
- **Every threshold crossing now names its publisher** (`nerocolonies`) through Core 1.15.0's
  sourced `fire`, so a listener can tell this mod's channels from another's.
- An export sale paid through Core's currency API (without NeroEconomy) now counts on the colony's
  sale tally as a budgeted sale always did. The tally is only ever a count.

### Privacy

- The new record and hook gates live in Neroland Core's progression store, keyed by the player's
  existing game UUID and erased by Core's own erasure hook; this mod stores nothing new. The new
  channels carry a colony id and a count, never a player. See `PRIVACY.md`, *Events and
  broadcasts* and *Progression gates*.

## [0.4.0-beta.1] - 2026-10-11

### Added

- **Export sales are paid through NeroEconomy's budgeted payouts.** With NeroEconomy 0.3.0 or later
  installed, selling the export buffer is paid from its Reserve under the reason `export_sale`,
  counted against the colony exports' own daily budget instead of the small pool shared by mods
  that have not moved over. A full buffer is paid in several payouts of at most `exportPayoutChunk`
  credits (new config key, default 1,000 to match NeroEconomy's `siblingMaxSinglePayout`; a larger
  value is halved automatically when refused). Each payout removes only the goods it paid for and
  the sale stops at the first refusal, so goods never leave the buffer without credits arriving.
  Each payout's request key is the colony id plus a per-colony payout counter, persisted with the
  colony's life record, so a retried payout is recognised and never paid twice.
- **Exports are priced from the market.** With NeroEconomy installed, an item its Merchant Houses
  buy is priced at their live bid for one unmodified unit; the export table times
  `exportValueMultiplier` stays the price for everything else, and for every item without
  NeroEconomy. The GUI preview uses the same prices.
- **Optional stage rewards.** New config key `stageRewardCredits` (default `0`, off): a one-off
  credit reward to the owner each time a colony reaches a new stage, paid through NeroEconomy under
  the reason `stage_reward` and keyed by colony and stage so a stage is never paid twice. Needs
  NeroEconomy; a refused reward is reported to the owner and not retried.
- **A refused sale says why.** A new sale outcome, *Refused*, shows NeroEconomy's own explanation
  (reserve low, today's budget spent, the owner's daily limit reached, economy paused). A partial
  sale reports what was sold and why the rest stayed in the buffer.

### Changed

- **Without NeroEconomy's budgeted API, the deposit's result is checked.** Core's
  `CurrencyApi.deposit` is now made before the goods leave the buffer, and they leave only when it
  reports success.
- **NeroEconomy is now compiled against, optionally.** NeroColonies compiles against NeroEconomy's
  public API (`compileOnly`, never bundled) and touches it from one bridge class, loaded only when
  NeroEconomy is present. The sibling API version is checked at start-up; with NeroEconomy absent or
  older than API 1 nothing changes. The optional dependency now names a floor of `0.3.0-beta.1`
  (NeoForge and Forge `versionRange`, Fabric `breaks`); NeroEconomy is still never required.

### Privacy

- No new player data is stored. NeroEconomy receives only the owner's UUID that NeroColonies already
  holds; request keys carry a colony id and a counter, never a player id or name, and log lines carry
  counts and result names only. See `PRIVACY.md`, *Payments through NeroEconomy*.

## [0.3.1-beta.1] - 2026-10-02

### Added

- **A drop-off at the beacon: `Give needed items`.** A new colony has no depot, so there was nowhere
  obvious to put the Starter Works' materials. The beacon's screen now has a `Give needed items`
  button above the player inventory, on every tab. It hands the colony everything you are carrying
  that its needs list wants, and no more of each thing than it is short of; the rest stays with
  you. Any member may use it. The button lights up only when you are carrying something on the
  list, each need you can pay towards gets a green pip on the Needs tab, and hovering a need says
  how many you are carrying. Food is not taken: it still goes in the food supply slots. The server
  decides what is taken, from its own needs list and your own inventory.
- **"Any ..." needs can be put first.** A need that stands for a tag (any planks, any logs, food)
  can now be clicked on the Needs tab like any other. Prioritising a tag speeds up every trade that
  gathers something in it. The command and the link action still take a single item.

### Changed

- **NeroColonies has its own creative tab.** Every NeroColonies item is now listed in a dedicated
  **NeroColonies** tab (icon: the Colony Beacon) instead of Neroland Core's shared **Neroland** tab.
  Nothing is added to Core's tab any more. No item, block, recipe, tag or save data changed, and the
  Core floor is unchanged.
- **The colony beacon's screen has a new layout that shows everything.** The seven tabs are now a
  rail down the left instead of two cramped rows, the food supply and module slots sit beside the
  player inventory instead of above it, and the content area is twice as tall. Every tab is laid
  out as caption/value rows with gauges, hints wrap instead of ending in "...", and the panel is
  268 x 238 (was 208 x 236).
  - **Needs** lists every need at once (it used to show two and hide the rest behind "+6 more"),
    as an aligned table, and a tag such as `#minecraft:planks` reads "Any planks".
  - **Colony** now also shows the claim radius, the oxygen generator count, and a Construction
    section with a progress bar or the full reason nothing is being built.
  - **Roles** now shows how full the Gratitude Cache is, and five roster lines instead of two.
  - **Tech** now shows research progress and names the nodes that are ready to research.
  - **People**, **Jobs** and **Trade** show their figures as rows with gauges (storage and export
    buffer included) and their hints in full.
  - A tab that needs attention carries a coloured pip on the rail: failed life support, paused
    arrivals, a need the colony cannot meet alone, research that is ready, a full export buffer.
  - Hovering the food or module slots says what goes in them.
  The six food slots moved from one row to a 3 x 2 block; slot order, the menu's contract and every
  synced value are unchanged, so this is client layout only.

## [0.3.0-beta.1] - 2026-10-02

The living-colony release, and the first beta. A colony now starts with two founders and four
Starter Works that the player supplies, and from there grows through five stages on its own: its
people take trades, clear land, build from a catalogue of 51 blueprints, have children, defend the
claim and leave gifts for their owner. Colonists are called **Nerans** everywhere a player reads;
the entity id `nerocolonies:colonist` is unchanged, so existing worlds load (see *Migration*).
Checked so far by automation only: all nine loader/version cells build, `ecjCheck` passes and the
146 JUnit tests pass.

### Added

**Nerans**

- **Twelve trades**, loaded from `data/<ns>/nerocolonies/professions/*.json`: Farmer, Forester,
  Miner, Builder, Hauler, Cook, Toolsmith, Guard, Beastkeeper, Researcher, Quartermaster and Medic.
  A finished building opens places in the trades its blueprint `unlocks` (`per_building` each, up
  to `max_per_colony`), and an adult without a trade takes the open one with the lowest `priority`.
  Numbers and bindings are data; the twelve behaviours are code, and an unknown behaviour id falls
  back to standing at the post.
- **Experience and levels.** Working earns experience; each level above the first (five levels as
  shipped) adds 15% to what the Neran gathers. Changing trade starts again from nothing.
- **Tools.** A trade can name a tool. A Neran is handed one from colony storage, or a Toolsmith
  makes one from a stored iron ingot; it is held in hand, a Neran without it gathers at half rate,
  and it goes back to colony storage on a trade change or on death.
- **Work you can watch.** Farmers harvest ripe crops and replant them, and sow empty farmland from
  stored wheat seeds. Foresters fell logs around their yard and replant a sapling from storage.
  Guards walk the watch posts, Beastkeepers heal the colony's wolves and golems, Medics heal wounded
  Nerans, and Haulers walk between the beacon and the building site. The other trades stand at
  their post. Block changes stay inside the claim and the trade's `work_radius`, and every drop
  goes to colony storage.
- **Work that counts.** Every colony cycle in daylight each tradesperson gathers its trade's
  `outputs` into colony storage with `output_chance`, scaled by morale, level and tool. This runs
  on the colony tick, so a colony produces whether or not anyone is near. Cooks turn stored food
  into food stock and Medics lift morale a little. Output that does not fit in storage is not
  produced; nothing is voided.
- **A daily schedule** read from the dimension clock: work, a midday meal at a granary or canteen,
  an evening at the plaza (or the beacon when there is none), and sleep at home.
- **Status symbols.** A small symbol in front of a Neran's name within 12 blocks says what it is
  doing: working, hauling, no path, hungry, no tool, sleeping, guarding or socialising.
- **Names.** New arrivals get a display name from a pool of 64 in the language file
  (`neranNamesEnabled`). Members may rename a Neran with a name tag; strangers may not.
- **Navigation.** Nerans walk to a standable spot next to their target instead of to the solid
  block itself. A shared stuck detector notices a walk that is going nowhere and works down a
  recovery ladder: plan again, try another side of the target, take a short hop, then leave the
  target alone for 30 seconds and count one stuck event for the colony. The per-colony total is
  shown by `/nerocolonies colony info`.
- **Stuck rescue.** A Neran that gives up a walk while standing inside or right against something
  the colony built or is building, with no standable block beside it, is moved to the nearest safe
  spot within 8 blocks inside the claim. That is the only case: a Neran stuck in open country
  waits out its 30 seconds, so the rescue is never a general teleport.

**Progression**

- **Five stages**: Founding, Settled, Growing, Thriving and Metropolis. A stage never goes back.
  Founding becomes Settled when every Starter Works blueprint has been built once; after that the
  colony needs both a population and a structure count (6 and 6 for Growing, 16 and 14 for
  Thriving, 32 and 24 for Metropolis; six `stage*` config keys). The beacon shows the stage and the
  next milestone, and members online are told when it advances.
- **Starter Works.** The Founder's Lodge, Homestead Farm, Lumber Yard and Mine Head are the only
  things a Founding colony builds, and while it is Founding they are built only from materials the
  player delivers. Nothing is fabricated from scrap, so the first four buildings are the player's
  contribution. They open the Builder, Farmer, Forester and Miner trades.
- **The needs list.** What the colony is short of, worked out fresh each time it is asked for and
  never stored: the unpaid materials of the building under way (or of the next Starter Works), a
  food shortfall against ten cycles of eating, and tools its tradespeople lack. Each line shows how
  much it has, how much it needs and how long its own gatherers would take alone ("not without
  help" when nobody gathers that item, and always for a Starter Works material while the colony
  is Founding). The beacon's new **Needs** tab also shows how long the current building will take
  alone and if supplied now.
- **Needs Board** block. Use it empty-handed to read the list in chat; use it holding an item the
  list wants and that much of the stack goes into colony storage. Food still goes in the beacon's
  supply row.
- **Prioritise a need.** The owner or a Chief may pick one item on the list; the trades that gather
  it work half as fast again (`/nerocolonies colony need prioritise`, the Needs tab, or the link).
- **A growth curve.** A growth score of `population + 2 x structures` runs through a logistic curve
  `g = 1 / (1 + e^(-0.15 x (score - 20)))`. Construction speed is `1 + (growthMaxBuildMultiplier -
  1) x g` (up to 3x as shipped) and, from Growing, the claim radius gains
  `round(growthMaxClaimBonus x g)` blocks (up to 32). The gain is trimmed so a grown claim never
  touches a neighbouring colony's claim.
- **Births.** A colony that is at least Growing, with two adults, a free bed, `breedingSurplusCycles`
  cycles of food in store and morale at `breedingMoraleFloor` or above, rolls
  `breedingBaseChance x (0.25 + 0.75 x g)` each cycle. A child Neran is born, plays near the plaza,
  and grows up after `childGrowthDays` in-game days, when the colony gives it a trade. Births run
  before arrivals in the colony cycle, so one free bed is enough and a child has first call on it
  (`breedingEnabled` turns births off).
- **Slower immigration once a colony can have children.** `immigrationIntervalCycles` (6): once a
  colony is Growing and breeding is on, a newcomer arrives only every that many cycles, and never
  in a cycle a child was born, so the colony grows mostly from within. Before Growing, or with
  breeding off, a newcomer may arrive every cycle as before.
- A `nerocolonies:stage` threshold crossing on Neroland Core's event bus when a colony advances,
  scoped to the colony id like the others.

**Buildings**

- **51 blueprints** (there were 5): the 4 Starter Works, 18 for Settled colonies, 13 for Growing,
  11 for Thriving and 5 for Metropolis.
  - *Settled:* Neran Cottage (three levels), Granary, Canteen, Toolsmith's Forge, Hauler's Depot,
    Watch Post, Well Plaza, Kennel, Needs Board Pavilion, Gratitude Cache Pavilion and Planning
    Hall, plus the five original structures.
  - *Growing:* Longhouse, Market Square, Barracks, Golem Forge, Med Bay, Stables Pasture, Windmill,
    Quarry Terrace, Greenhouse, Workshop Hall and Watchtower (three levels).
  - *Thriving:* Grand Town Hall, Colony Citadel, Hydroponic Spire, Crystal Biodome, Observatory,
    Grand Bazaar, Amphitheatre, Nexus Spire, Sky Bridge, Lighthouse and Harbour.
  - *Metropolis:* Arcology Tower, Skyport, Colossus, Floating Garden and Grand Archive.
- **Blueprint format.** A palette entry may be a full block-state string
  (`minecraft:oak_stairs[facing=north,half=bottom]`), so stairs, slabs, logs and doors are placed
  the right way round. New fields: `stage`, `level`, `upgrade_to`, `unlocks`, `roles`, `capacity`
  and `rotate`. A character mapped to `minecraft:air` is a clear cell. Instead of `palette` and
  `layers` a blueprint may name a vanilla structure file with `structure`
  (`data/<ns>/structure/<path>.nbt`); block-entity contents in the file are ignored. No shipped
  blueprint uses a structure file.
- **Land clearing.** Natural blocks in the way of a building (block tag `nerocolonies:clearable`,
  whose surface part is `nerocolonies:clearable_vegetation`) are cleared first, top down, and their
  drops go to colony storage. Nothing in `nerocolonies:protected`, no block with a block entity and
  nothing outside the claim is ever broken (`landClearingEnabled`).
- **Siting.** A site may be up to two blocks uneven once vegetation is ignored, keeps a two-block
  street to every other finished building, and the building is turned so its front faces the
  beacon when the blueprint allows it.
- **Upgrades.** A standing building whose blueprint names an `upgrade_to` the colony's stage and
  research allow is rebuilt in place as the next level (Neran Cottage and Watchtower, I to III).
  Blocks in the way of the new level are returned to colony storage, except anything in
  `nerocolonies:protected` or with a block entity, which is left where it is.
- **Entrance check.** When a building with an interior is finished, a bounded flood fill checks it
  can be walked into; if not, a doorway is opened in the wall nearest its access spot.
- **Builders.** Each Builder standing at the site adds 50% to the build rate, up to four.
- **Size limits.** `maxBlueprintFootprint` (32) and `maxBlueprintHeight` (40); larger blueprints
  are skipped. The format itself allows 48 by 48 by 64.
- `tools/gen_blueprints.py` generates the whole catalogue from parametric shapes and
  `tools/check_blueprints.py` validates it. `CREDITS.md` records that every shipped design is
  original.

**Roles and defence**

- **Owner, Chief, Ally, Enemy.** An Ally may use the colony's blocks, contribute to its needs and
  rename its Nerans. A Chief may also plan buildings, add and remove Allies and Enemies and
  prioritise a need. Only the owner makes or unmakes Chiefs, renames the colony and shares the
  Gratitude Cache. Operators act as the owner. Each list holds at most 64 players.
- **The rules.** Nobody changes the owner's role or their own. Removing or marking a Chief takes
  the owner. Marking a member as an Enemy removes them from the colony first and has to be
  confirmed. An operator who is online cannot be marked. Making somebody an Ally or a Chief clears
  an Enemy mark.
- **Commands.** `/nerocolonies colony role <ally|chief|enemy> <add|remove|list> <colony> ...`.
  `list` answers with a count, the cap and the caller's own role, never a roster. `<player>` is an
  online player's name or a UUID.
- **Roles tab** on the beacon: every member sees their own role and three counts. A viewer who may
  manage members also sees who is on the lists and can add or remove an online player by name (see
  `PRIVACY.md` for exactly what is sent).
- **Guards.** Guard Nerans, and only Guards, fight: hostile mobs (never creepers) and players on
  the colony's Enemy list, inside the claim plus `guardPursuitMargin` (16). They never attack the
  owner, an operator, a player in creative or spectator mode, another Neran or a guardian animal.
  `guardsAttackEnemyPlayers` turns the player half off.
- **Guardian animals.** A Kennel keeps two wolves and a Golem Forge one iron golem. A Beastkeeper
  replaces a missing one each cycle from colony storage (two bones for a wolf, four iron blocks for
  a golem). They follow the same target rule as the Guards.
- **Roles in the data export.** `/nerocolonies data export` also lists the colonies the caller is
  a Chief of (`chief_of_colonies`) and the colonies that list the caller as an Enemy
  (`enemy_of_colonies`). Still nobody else's id.
- **Retribution.** When a player on a colony's Enemy list kills that colony's owner (directly,
  with a projectile, or through a pet they own), they come off that colony's Enemy list. The
  colony's online members are told that an enemy has claimed retribution, naming nobody. Otherwise
  only the owner or a Chief can lift an enmity, so with PvP off that is the only way.

**Gratitude Cache**

- One cache per colony, 27 slots, kept with the colony rather than in a block: every Gratitude
  Cache block in the claim opens the same contents and breaking one loses nothing.
- With a Gratitude Cache Pavilion and a Quartermaster, the colony rolls the loot table
  `nerocolonies:gratitude/tier_<n>` for its stage (1 for Founding to 5 for Metropolis) every
  `cacheStockIntervalCycles` (36) cycles. A rare roll includes a **Thank-you Note**. A roll that
  does not fit is dropped whole and nothing is added, so no part of it is voided; the "cache is
  full" event and alert go out once, and not again until a roll fits.
- Only the owner may open it, until the owner shares it with the colony's members
  (`/nerocolonies colony cache share`, the beacon, or the link).

**Colony Planner**

- **Colony Planner** item, for the owner and Chiefs. Use it in the air to pick the next building
  the colony has unlocked, sneak-use to turn it, use it on the ground for a particle outline of the
  footprint the server has checked, and use the same spot again within 30 seconds to confirm.
- A plan jumps the colony's own queue, oldest first, and is then paid for and built like any other
  building. Up to `maxConcurrentPlans` (4) wait at once; a plan whose site has been blocked by the
  time its turn comes is dropped.
- **Chief's Planning Table** block and `/nerocolonies colony plan list|cancel` show what can be
  planned and what is queued.

**Companion link (schema version 2)**

- Six new sections: `summary`, `needs`, `buildings`, `professions`, `roles` and `cache`. `roles`
  carries the requester's own role and three counts; `buildings` lists blueprints, never
  positions; `cache` says how full the Gratitude Cache is, never what is in it.
- Two new actions: `prioritise_need` (owner or Chief) and `toggle_cache_sharing` (owner). Both
  check the caller's stored role on every call. `prioritise_need` refuses a `#tag` need as a
  validation error: only a single item can be prioritised.
- Six new member-scoped events (`stage`, `neran_born`, `needs`, `enemy`, `cache`, `guards`) and
  three new alerts (enemies inside the claim, the Gratitude Cache is full, the colony needs help).
  An enemy event carries a count, never who.

**Gallery**

- `/nerocolonies gallery`, for an operator in creative mode: every blueprint built on a lit floor
  around the caller (upgrade chains at their top level), and a court with a stall for each trade,
  an AI course (a door house, a maze that ends in "no path", a claim-edge walk), a guard demo and a
  Gratitude Cache stocked with one roll of every stage's table.
- `/nerocolonies gallery release` lets the held demo mobs go; `/nerocolonies gallery clear` removes
  the blocks, the entities and the records.
- The gallery is one ownerless sandbox colony that never runs a colony cycle and appears in no link
  section, event or alert. It needs its whole footprint loaded, there is one per server, and
  whatever stood above its floor is cut away and not put back by `clear`.

**Blocks, items and config**

- Needs Board, Gratitude Cache and Chief's Planning Table blocks, and the Colony Planner and
  Thank-you Note items. The three blocks and the planner have recipes and JEI and EMI information
  pages.
- 22 config keys for the above, all server-authoritative: the six `stage*` thresholds,
  `growthMaxBuildMultiplier`, `growthMaxClaimBonus`, `breedingEnabled`, `breedingBaseChance`,
  `breedingSurplusCycles`, `immigrationIntervalCycles`, `breedingMoraleFloor`, `childGrowthDays`,
  `maxBlueprintFootprint`,
  `maxBlueprintHeight`, `landClearingEnabled`, `maxConcurrentPlans`, `guardsAttackEnemyPlayers`,
  `guardPursuitMargin`, `cacheStockIntervalCycles` and `neranNamesEnabled`.

**Tests**

- The JUnit suite grew to 146 tests in 12 classes (`:neoforge:<mc>:test`), covering the growth
  curve and stage rule, the breeding gate, needs estimates and ordering, the permission table,
  block-state parsing, blueprint rotation, turning a site to face the beacon, profession levels,
  the day schedule, target resolution, the stuck detector and the lenient codecs.

### Changed

- **Colonists are now Nerans** in every player-facing string. The entity id `nerocolonies:colonist`
  and the config key names (`colonistsPerColony`, `founderColonistCount`, `maxLoadedColonists`)
  are unchanged.
- **A new colony starts in Founding.** It used to start building from scrap at once; now the four
  Starter Works wait for the player's materials.
- **Colonies clear their own sites.** A site no longer has to be empty, flat ground, and buildings
  are turned to face the beacon.
- **The five original blueprints were redesigned** with doors, interiors and new material lists
  (Habitat Pod, Farm Plot, Depot Shed, Oxygen Hut, Research Cabin).
- **Construction speeds up as a colony grows** (the growth curve and Builders on site), on top of
  the existing supplied and unsupplied rates.
- **`maxAutoStructures` is now the cap for a Settled colony**; each stage past Settled adds the
  same again (12, 24, 36 and 48 as shipped).
- **`colonistsPerColony` defaults to 48** (was 24), which leaves room for the Metropolis threshold.
- **Permissions are decided in one place.** Every colony block, the beacon's actions, the
  commands and the link actions ask the same role table. Managing the access list used to be the
  owner's alone; a Chief may now add and remove Allies. A player marked as an Enemy is refused
  even if stale data left them on a list. A refusal says whether the player is unknown to the
  colony or lacks the rank.
- **`/nerocolonies colony access ...` is the older spelling of `role ally ...`** and keeps
  working. `access list` now answers any member (it was owner only).
- **`/nerocolonies colony info`** adds the stage, structures built, stuck events, births and the
  three role counts. `reload-check` also reports professions.
- **The beacon has seven tabs** (Needs and Roles are new). When the labels do not fit on one row
  the strip becomes two shorter rows.
- **Job stations** are staffed by adults with no trade or with a trade that lists that station;
  children never staff one. Tradespeople keep the workplace their trade gave them.
- **Link visibility follows roles.** A companion client sees the colonies its player owns or is an
  Ally or Chief of; a player a colony has marked as an Enemy sees nothing of it. Schema version 1
  sections are unchanged.
- **Erasure under the `dissolve` policy cleans up at once.** The dissolved colony's goods, build
  record, life record and role lists go with the colony record, not at the next server start.
- The erasure log line also counts Chief and Enemy listings removed.

### Fixed

- Nerans were sent to the solid block of their home or workstation, which could not be reached
  from some sides. They now walk to a standable neighbour.
- A finished building with no way in is given a doorway instead of standing sealed.
- Trees, grass and snow no longer stop a colony finding a site: they are cleared.
- Blueprints placed every block in its default state, so stairs, slabs, logs and doors could not
  face the right way. Palettes now carry block states and turn with the building.
- The link module had no `summary` section, so a client that asked for one was given nothing. It
  now answers one.

### Fixed (audit)

From the October 2026 audit (items AUD-01 to AUD-40).

- **Nerans no longer vanish when a colony's chunk reloads.** The colony uses its saved housing
  figure until the first housing sweep after a load has finished, and never grows or shrinks the
  roster before then. Previously every colonist above the two founders was removed on each reload.
- **Nerans far from any member move again.** Quiet mode used to stop them pathing entirely (and,
  for half of them, stopped their goals from ever starting). They now start walks less often, and a
  walk under way always finishes.
- **Construction never builds a block into a Neran.** Cells with anyone standing in them are
  held; Nerans in the way are moved to a spot just outside the footprint, which is also where the
  builder now stands (it used to be sent to the first cell to be built).
- **Nerans open and close wooden doors**, and drop a walk that keeps failing for half a minute
  instead of re-planning it forever.
- Day and night follow the dimension clock with hysteresis, so thunderstorms no longer send Nerans
  home and rain no longer makes them flicker. New `fixedTimeIsDay` config for dimensions without a
  day/night cycle.
- Arrivals spawn only on solid, dry, hazard-free ground outside the structure being built, preferring
  a spot that can walk to the beacon.
- The roster counts Nerans up to 16 blocks past the claim edge (they are walked back rather than
  replaced) and sheds the most recent arrival first, never a founder. Nerans now persist whether
  they are a founder and when they arrived.
- Catch-up after a reload no longer applies the full overcrowding penalty.
- **Privacy:** new colonies are named `Colony N` instead of `<player>'s Colony`; erasure under the
  transfer policy also replaces the colony's name; a one-time pass renames existing colonies still
  carrying their owner's name.
- **Saved data:** one unreadable entry (an item from a removed mod, a bad id) is skipped instead of
  failing the whole file, and an unreadable file is copied to `.dat.corrupt-<time>` before recovery
  starts that store empty.
- Access-log retention now runs every hour, not only at server start.
- Access-list members receive the colony's link events and alerts, not only the owner.
- Crash reports also scrub UUID-shaped strings. Performance tracing is off (nothing used it), and the
  privacy docs no longer promise breadcrumbs or timing data that were never sent.
- The beacon says why arrivals are paused (food, life support, housing full, caps) and why
  construction is idle (no flat site, cap reached, nothing needed, ...).
- JEI and EMI information pages for every colony block.
- Performance: the housing sweep runs inside the colony tick budget, the roster is queried once per
  colony cycle, the server-wide population sum is computed once per tick, Nerans cache their
  colony record, and the beacon reads construction state once per tick.
- New `debugFastGrowth` config (off by default) that compresses timings for testing.
- First automated tests (pure JVM, run by `:neoforge:<mc>:test`).
- Removed dead code; corrected drifted docs.

### Migration

What happens to a world last saved with 0.2.0-alpha.1, the first time it loads:

- **Nerans.** The entity id is unchanged, so every colonist loads as a Neran. The new fields are
  absent from old saves and read as: adult, no trade, no experience, empty carry inventory, not a
  founder, arrived at time zero. Existing Nerans keep whatever name they had (none, unless a
  player named them); generated names go to new arrivals only. The colony hands out trades on its
  next cycle, once it has a building that opens them.
- **Stage.** A colony with no stage on record is placed the first time it is asked: **Settled** if
  it has already built a housing blueprint and a farm blueprint, or has more Nerans than
  `founderColonistCount`; otherwise **Founding**. A colony placed in Founding builds only the
  Starter Works, and only from delivered materials, until all four stand. A colony placed in
  Settled still builds the four Starter Works, from scrap or from supplies: they sort ahead of
  everything else it chooses for itself.
- **Structures built before 0.3** are remembered as counts, not as places. They still count
  towards stage thresholds, the growth curve, each blueprint's `max` and the structure cap, and
  their housing blocks and job stations work as before. They do not open trades, are not meal,
  social or guard-post destinations, cannot be upgraded and are not listed in the link `buildings`
  section.
- **A build in progress.** All five original blueprints changed shape. A build whose saved block
  count no longer matches its blueprint is abandoned on the first cycle (what was placed stays)
  and the colony chooses again.
- **Access list.** Nothing moved: every player on a colony's access list is now an Ally with the
  rights they had. Chief and Enemy lists start empty in a new `nerocolonies:roles` store.
- **Colony names.** A one-time pass renames any colony still called `<owner's name>'s Colony`,
  and any ownerless colony in that pattern, to `Colony N`. A colony renamed by hand is left alone.
- **Saved data.** The colony record itself did not change. Two stores are created on first use:
  `nerocolonies:roles` and `nerocolonies:life` (stage, counters, the Gratitude Cache). The build
  record gains finished-structure positions and the plan queue.
- **Config.** `colonistsPerColony` now defaults to 48. A config that still sets 24 keeps a colony
  below the 32 Nerans Metropolis needs, so raise it by hand if you want that stage. The 22 new
  keys take their defaults. No other default changed.
- **Link clients.** The module reports schema version 2. The five version 1 sections and both
  version 1 actions are unchanged, so a version 1 client keeps working and simply does not see
  the new sections.

## [0.2.0-alpha.1] - 2026-09-24

EMI compatibility. No gameplay, id, tag or config change.

### Added

- **EMI support.** Every NeroColonies recipe uses a vanilla recipe type, which EMI shows on its own, so
  nothing needed a plugin. The build now compiles against the community EMI Unofficial Port (Unstable),
  the only EMI build for Minecraft 26.x, and dev clients load it with `-PwithEmi` (default runs stay
  JEI-only). EMI stays optional.

## [0.1.0-alpha.1] - 2026-09-20

Minecraft **26.3** support, plus the changes previously listed under *Unreleased*.

The 0.1.0 build, feature-complete: the foundation wiring, the colony record and claim model, the
colony command block, the datapack content loaders, colonist NPCs and housing, life support, the
colony tick with food and morale, automated jobs and colony storage, research, exports and planetary
outposts, the command tree and privacy surface, the NeroLink module, the compatibility bridges, and
the assets, lang and documentation pass — plus founder colonists and autonomous construction, which
close the loop that makes a colony grow without being told to. Everything below is compile-verified
across all six cells
(`:{fabric,neoforge,forge}:{26.1.2,26.2}:build`) with `ecjCheck` clean on one cell per loader;
runtime verification is the remaining stage.

### Changed

**GUI overhaul — every screen**

- **Every slot now has a frame.** `NeroColoniesScreen` paints an 18x18 recessed well under each slot
  the menu declares, walking `menu.slots` rather than a per-screen list of coordinates, so a well can
  never drift from the slot it belongs to. Groups of slots (supply, modules, the storage grid and the
  player's own inventory) additionally sit in a recessed tray. The screens painted their hull but not
  their slots before this, which left the player looking at floating items on a flat rectangle and
  the player inventory looking detached from the panel entirely.
- **No text can leave the panel.** New `wrappedLabel` / `clampedLabel` / `labelRight` helpers measure
  against the font and fold or ellipsise; every hint, status and datapack-supplied name on all six
  screens goes through one of them. Previously the long hint lines (the research hint, the life-support
  status, the station's five idle reasons) were drawn as plain single-line labels and ran past the
  right edge of the hull.
- **A gauge always has a track.** The trough and its quarter ticks are painted before the fill, so a
  gauge at zero reads as an empty bar rather than as a missing one, and gauges carry a right-aligned
  percentage on their caption line.
- **The beacon's tab strip is a real control.** Tab widths are measured from the font at `init` time
  and spread across the panel with even padding, with distinct idle / hover / selected states and a
  selected tab that opens into the content area below it. The old strip used fixed 33px cells, which
  ran "Colony" and "People" together in English, clipped the selected label, and would have failed in
  most other languages.
- **The beacon panel is 208x236** with the supply and module rows in one labelled band above the
  player inventory, a hint naming the depot as the home for construction materials (they do not go in
  the food row), and the Colony tab's construction readout kept and split into a progress line plus an
  actionable "add its materials to colony storage" line. **No slot index moved** — the menu's slot
  order (3 modules, 6 supply, 27 inventory, 9 hotbar) and its 18-int `ContainerData` are unchanged;
  only slot coordinates did.
- Layout constants for every screen now live on the **menu** and are consumed by the screen, so the
  painted frames and the real slot positions come from one source. The oxygen generator, job station
  and outpost beacon gained a module tray with a caption in the title band; the colony depot gained a
  status row so its unlocked-slot count no longer overprints the first row of its grid; the research
  screen gained a rule between its two panes, a hover state on the list, wrapped node titles and a
  capped cost list, and its pager no longer collides with the player inventory.
- New lang keys: `gui.nerocolonies.slots.modules`, `gui.nerocolonies.value.percent`,
  `gui.nerocolonies.beacon.supply_hint`, `gui.nerocolonies.build.materials_hint`,
  `gui.nerocolonies.access.online_hint`, `gui.nerocolonies.research.cost_more`.
- JEI pins moved to the newest published builds on each Minecraft version: `29.40.0.101` (26.1.2), `30.35.0.223` (26.2) and `31.3.0.18` (26.3). Compile-time API only — JEI remains a soft dependency and the shipped jar gains no hard requirement.

### Added

**Textures — the whole referenced set, generated**

- **17 placeholder textures**, filling every path the mod already referenced: the twelve block faces
  (`colony_beacon`, `outpost_beacon`, `oxygen_generator`, `colony_depot`, `research_station`, the
  four job stations, the three habitat tiers), the four upgrade-module items, and the colonist's
  64x64 entity sheet. Before this, every block and item rendered as the missing-texture checker.
- **`tools/gen_textures.py`** is the entry point — `./gradlew genAssets`, or
  `python tools/gen_textures.py` directly (`--force` to replace the set, `--list` for a dry run).
  It is **additive**: an existing PNG is never overwritten, so hand-drawn replacements survive every
  rerun and the script only fills gaps. It has **no third-party dependency** — PNGs are encoded with
  `zlib` + `struct`, so `genAssets` is green on a bare Python 3 with no Pillow.
- **The art follows the GUI palette**, so a block and its screen read as the same machine: dark hull
  plate (the screens' `0x141C26` panel / `0x2A3A4D` edge) with a per-family accent — colony cyan
  `0x4FB3D9` for the beacons, oxygen cyan `0x6FD3E8` for life support, work green `0x8FD96F` as the
  job stations' shared status strip, depot amber `0xD9A64F`, research violet `0x9F7FE0`. Habitat
  tiers use a lighter panel that brightens per tier. Upgrade modules share one casing and differ
  only in glyph and hue, so they read as a family against the `0x232F3F` slot fill.
- **The colonist sheet is painted against the model's real UV map** — vanilla biped offsets plus the
  6x8x3 suit pack at `texOffs(0, 32)` — rather than as an abstract field, so the helmet visor, chest
  panel, belt, cuffs and boots land on the faces they belong to.
- **Every run reports coverage.** The script scans the mod's own blockstates, models and item
  definitions for `nerocolonies:block/…` / `nerocolonies:item/…` references and the colonist
  renderer for its entity path, then fails if a reference has no painter, a painter has no
  reference, a referenced model file is absent, or a written PNG is missing or empty. Current run:
  17 referenced, 17 painted, 0 orphans.
- Nothing is written into `textures/gui/`: every screen paints procedurally and references no sheet.

**Founder colonists and autonomous construction**

- **Founder colonists.** Placing a colony beacon now puts `founderColonistCount` colonists (default
  2) on the ground next to it immediately, rather than waiting for housing to exist first. They are
  held on the roster regardless of housing capacity — a floor, not an exemption: they still count
  toward `colonistsPerColony` and `maxLoadedColonists`, and they get exactly the same life-support,
  food and morale treatment as anybody else. Replacing a lost founder is the one case exempt from the
  food/life-support growth gate, because a colony with nobody left cannot build the farm or the
  generator that would fix the problem it is being gated on.
- **Autonomous construction.** A colony now builds itself. Every colony cycle a colony with nothing
  under way picks the highest-priority blueprint it is allowed to build, finds a site inside its own
  claim, and lays `constructionBlocksPerCycle` blocks per cycle (default 2) until it is done. The
  player's lever is **supply, not command**: if the blueprint's materials are in colony storage they
  are consumed once and the build runs at full rate; if they are not, the colonists fabricate from
  scrap at `constructionUnsuppliedFactor` (default 0.25), free but slow. The check re-runs every
  cycle, so bringing materials speeds up a build already in progress.
- **Blueprints are datapack content** at `data/<ns>/nerocolonies/blueprints/*.json` — a character
  grid with a palette, a category, a priority, a per-colony cap, an optional research prerequisite
  and an `ItemTarget` material list. Deliberately a hand-authorable text format rather than structure
  NBT. Loaded by `ColonyDefinitions` with the same never-crash `ValidationIssue` treatment as every
  other schema: an unregistered palette block leaves a hole and the rest still builds, a missing
  material only means the blueprint always builds unsupplied, and only a blueprint that would place
  nothing at all is dropped.
- Five starter blueprints ship: **Habitat Pod** (housing, ×6), **Farm Plot**, **Depot Shed**,
  **Oxygen Hut** and **Research Cabin**, all built from blocks that already exist. Housing blueprints
  are only eligible while the colony is short of bunks, so housing tracks population pressure instead
  of sprawling to the edge of the claim.
- **Safety rules, all enforced per block at placement time, not merely when the site was chosen:**
  inside the claim only; only into replaceable blocks, so a player's build is never overwritten;
  loaded chunks only, never loading one; flat ground within a few blocks of the beacon's level; solid
  support under the bottom layer. Building pauses (never cancels, never demolishes) on morale
  work-stop, on life support `FAILED`, on an empty roster when `constructionRequiresColonist` is set,
  and at `maxAutoStructures`.
- **Offline catch-up advances fabrication credit and places no blocks**, capped at four cycles'
  worth, so returning to a colony never triggers a burst of block placement in a chunk that has just
  loaded.
- One otherwise-idle colonist is pointed at the active site as a **builder** — a role on the existing
  `jobId` field, reassigned from scratch each cycle, drawn from whoever the job board did not need.
  It is presentation only: placement is colony-tick logic and never waits for a colonist to arrive.
- Surfaced on the beacon's Colony tab (`Building <name> - 34%`, or `Fabricating …` when unsupplied),
  through three new synced data slots and three new `ColonySnapshotPayload` fields; a completed
  structure fires Core's new colony-scoped `nerocolonies:structures` threshold channel, pushes an
  owner-scoped `construction` NeroLink event, and triggers an immediate housing rescan so a finished
  habitat raises capacity within seconds.
- New saved data `nerocolonies:construction` (through `SavedDataRecovery`, like every other store),
  keyed by colony id and holding blueprint counts plus the in-progress site. Nothing player-shaped,
  so erasure is unaffected. Forgotten on every dissolve path, and swept for orphans.
- New config keys: `founderColonistCount`, `constructionEnabled`, `constructionBlocksPerCycle`,
  `constructionUnsuppliedFactor`, `constructionRequiresColonist`, `maxAutoStructures`.
- New wiki page `wiki/Construction.md`; `reload-check` now reports the blueprint count.

**Commands, admin and the privacy surface — Stage 10**

- A single `/nerocolonies` tree, built once in shared code and registered identically on all three
  loaders. Player level: `colony list`, `colony info [<colony>]`, `colony rename`,
  `colony access list|add|remove`, `data export`, `data erase`. Operator level (permission 2, the
  same as `/neroland`): `colony dissolve|transfer|tp|set-morale|grant-research|sell`, `admin list`,
  `reload-check` and `purge-stale`.
- **`data export` is the data-access path and `data erase` the erasure path**, both acting on the
  calling player only. `erase` routes through Core's shared `PlayerDataErasure` hook, so one request
  purges the caller across **every** installed Nero mod rather than only this one — the same call
  Core's own `/neroland data eraseme` makes from the other end.
- **No command prints an owner or a member.** `admin list` reports colony ids, names, dimensions and
  state; `colony access list` and `colony info` answer with a *count*. That holds for operators too:
  an operator who needs to know who plays where has the server's own player data, not this mod's.
  Output goes to the invoker alone (no operator broadcast), the one exception being the destructive
  `colony dissolve`, which announces a colony name and nothing else.
- **`<player>` is a name or a raw UUID, never a profile-cache lookup.** An access list has to be
  manageable for somebody who is offline, and turning an offline name into a UUID means driving a
  name/UUID correlation lookup from user input. To add somebody who is offline, use their UUID; the
  beacon's own editor stays online-only for the same reason.
- `reload-check` re-reads the colony content if the datapacks changed, reports what survived, lists
  every dropped or ignored definition with its reason, and re-sends the new content to anyone with a
  colony screen open. `purge-stale` runs the retention sweep on demand and reports three counts.
- Brigadier suggestions scoped to the invoker: a player is offered their own colony ids (with the
  colony name as the hint), an operator every colony; research node ids are read greedily because
  they contain `:` and `/`.
- An unexpected failure in any subcommand is caught, reported politely and sent to the opt-out crash
  reporter with the **subcommand name only** — never its arguments, which may name a player.
- `lifecycle/ServerStateReset` — one server-started/server-stopped seam, wired from all three
  loaders, that clears the four JVM-lifetime caches (`JobBoard`, `LifeSupport`, `ColonySync`,
  `ColonyDefinitions`) so a second single-player world does not inherit the first world's stations
  and content, and records the running server for the link module to find.

**The NeroLink module, alerts and progression gates — Stage 11**

- `link/ColonyLinkModule` registers three surfaces with Core's link API, **last** in common init and
  wholly inside a `try/catch`: a broken link module must never take the colony layer down with it.
  `linkModuleEnabled=false` registers nothing and silences every publisher.
- Five read sections — `colonies`, `colonists`, `jobs`, `research`, `exports` — each scoped by one
  rule in one place: **the colonies the requesting UUID owns or is on the access list of**, and never
  widened for permission level. An operator's powers belong to a live command source, not to a UUID
  arriving over a bridge.
- **Membership is a count in every payload.** No section, event, action result or alert ever contains
  another player's UUID, name or position. The only coordinates anywhere are the requester's own
  colony beacons; stations, housing and generators are counts and stable indexes.
- Two actions. `toggle_export` routes every loaded station running one **job** (not one station — a
  station handle would mean sending an app a list of block positions) to the export buffer or back to
  storage, and requires the player to be online because the permission this mod defines is asked of a
  live player. `acknowledge_alert` acks one of your own alerts in Core's store and works offline.
  **`set_job_priority` is deliberately absent**: the job board has no priority model in 0.1.0, and an
  action by that name would invent a mechanic through the back door.
- Five owner-scoped events (`life_support`, `morale`, `food`, `exports`, `construction`) and one
  broadcast (`colony_state`). The broadcast reaches every session, so it carries a colony id, a
  dimension and a state — **not even the colony's name**.
- Two alerts through Core's per-player store: life support failed (critical) and morale collapsed
  (warning), raised for the colony's owner alone, **rate-limited to once per five minutes per colony**
  so a flapping generator cannot spam a companion client. A colony with no owner raises nothing.
- `progression/ColonyGates` — two soft datapack gates, `nerocolonies:established` (on founding, next
  to Core's `first_colony`) and `nerocolonies:self_sufficient` (housed, fed, breathing and working).
  Both ship as ordinary `data/nerocolonies/neroland_gates/*.json` so a pack can re-scope them.
  **NeroColonies writes them and never reads them** — nothing in this mod is gated, ever.

**Compatibility and interop — Stage 12**

- `nerocolonies:supply_drop_target` block and item tags on the colony beacon and colony depot, so
  NeroLogistics (or anything else) has a marker to aim a delivery at. Everything else needed for
  pipes, drones, AE2 and Create already works: colony storage and the export buffer are plain item
  capabilities with no NeroColonies-specific API to depend on.
- NeroAgriculture interop stays **tags only** — food is recognised through the `colony_food` tag
  family, with no class reference in either direction. NeroEconomy needs nothing bespoke: it
  registers itself as Core's currency provider and the Stage 9 valuation picks it up. Nerospace stays
  behind the one reflective planet adapter. No third-party mod is a dependency, hard or soft, in any
  build script.

**Assets, lang, wiki and privacy docs — Stage 13**

- **Loot tables for all twelve blocks**, plus `minecraft:mineable/pickaxe` and
  `minecraft:needs_stone_tool` tags. Every block is declared `requiresCorrectToolForDrops`, so
  without these they dropped nothing at all when mined.
- **Sixteen crafting recipes**, vanilla ingredients only, with a real tier-up in both chains:
  habitat pod → module → block, and outpost beacon → colony beacon. Nothing references another mod's
  item, so no recipe can dangle.
- Lang completeness pass: every command message, refusal and report now has a translation key. No
  hard-coded English remains in Java.
- `PRIVACY.md`, `USING-CORE.md` and a full `wiki/`: `Home`, `Colony-Basics`, `Life-Support`,
  `Jobs-and-Research`, `Exports-and-Outposts`, `Content-Format`, `Commands`, `Admin-Guide`, `Config`,
  `Link-Module`, `Data-Storage` and `Telemetry`.

**Jobs, colony storage and the export buffer — Stage 7**

- **Job stations produce on the colony tick, not their own.** A station files itself with
  `colony/JobBoard` (the same self-registration pattern the oxygen generator uses for life support)
  and the colony's cycle runs every station it owns inside the one `colonyTickBudgetMs` watchdog. A
  colony's whole production cost is therefore inside the budget that exists to bound it, instead of
  spread across N block-entity tickers.
- One `JobStationBlockEntity` serves all four station blocks: what a station *does* comes from the
  datapack jobs that name its **block id**, so a pack can add a job to an existing station — or point
  one at another mod's block — with no code at all.
- Throughput is `baseRate x colonists x morale x SPEED modules x power`. **Unpowered is slow, not
  stopped** (35% rate), following the same graceful-failure rule as the beacon and life support.
- Job slots are first-fit in a stable position order and capped by `jobSlotsPerColony` plus research;
  colonists are assigned to stations and reassigned when one is broken. A job that needs hands and
  has none simply does nothing.
- `colony/ColonyStores` — a `SavedData` holding each colony's working stock and export buffer, kept
  off the `Colony` record so a 16-field value that is copied every tick does not carry two 54-slot
  item lists. Dissolving a colony drops and forgets its store in one operation.
- `colony/ColonyStorage` — one shared stock per colony, sized by `CAPACITY` modules in the beacon
  (18 slots plus 9 per module). Slots past the gate refuse insertion but still read and extract, so
  removing a module strands nothing.
- New `colony_depot` block: a window onto the colony's stock. Every depot in a claim shows the same
  goods — a depot adds *access*, not capacity — and it has nothing to drop when broken.
- **Colony storage and the export buffer are standard item capabilities.** They are appended to the
  colony beacon's container index space, so the loader capability registrations that already wrap it
  expose them to pipes, hoppers, AE2 and Create with **no NeroColonies-specific API** and no
  per-loader change.
- All-or-nothing crafting: destination room is checked before inputs are consumed, so a full colony
  never quietly eats its own inputs, and nothing this mod produces is destroyed by a race.

**Research trees and the research station — Stage 8**

- `research_station` block and a paged, branch-grouped research screen with locked / available /
  affordable / researched states, cost lines and a spend button. The graph is drawn as an indented
  list rather than a free-form canvas: it comes from datapacks, so its size is unknown at build time
  and this reads correctly at any pack size.
- Spending consumes the node's cost from **colony storage** and 5,000 energy from the station, then
  adds the node id to the colony record. Everything — existence, prerequisites, duplicates,
  affordability, permission — is decided server-side; the client sends an id and nothing more.
- **Research is colony-local**: it lives on the colony record, is shared by everyone with access, is
  therefore not personal data, and is discarded when the colony is dissolved.
- Client sync on NeroColonies' own channel: the research graph and export manifest (cached against
  the content generation) plus the viewing player's colony snapshot, sent **when a player opens a
  colony interface** and after every action. No join hook and no timer — which also means `/reload`
  needs no reload listener, because the generation is compared on every open.
- One serverbound `ColonyIntentPayload` covers research, access changes and selling. Nothing off the
  wire is trusted: reach, claim, permission and op code are all re-derived server-side, and every
  intent is answered with the authoritative snapshot.
- **The access-list editor is in the beacon GUI at last** — and the client is never sent the access
  list, only its size. The owner types a name, the server resolves it and answers with a count. A
  client told who is on a colony's list has been told where those people play; names are resolved
  against online players only.
- Client mirrors (`ClientColonyDefinitions`, `ClientColonySnapshot`) are immutable snapshots in one
  volatile field, cleared on disconnect — now wired on **all three loaders**, not just Fabric.

**Exports and planetary outposts — Stage 9**

- `colony/ExportBuffer` — a bounded, **extract-only** region of the colony store. Jobs flagged
  `export` route their output here; nothing outside the colony may insert, so what is in it is
  exactly what the colony produced for sale. A full buffer *blocks* further export production rather
  than voiding it.
- Valuation through Core's `CurrencyApi` + `CoreCurrencies.CREDITS`, with **exactly one code hook**:
  `ExportEntry.baseValue`. There is no pricing engine here and there will not be one — NeroEconomy
  owns pricing when it exists, and registers itself as Core's provider with no change on this side.
- The sale is guarded on `CurrencyApi.hasRealProvider()`: Core's in-memory fallback does not persist,
  so paying into it would take the goods and give nothing back. With no provider the sale is refused,
  the goods stay put and the player is told why (the log-and-skip rule NeroQuests uses for currency
  rewards). Overlapping export tables resolve to the **highest** value that matches.
- A Sell button and a live credit estimate on the beacon's Trade tab.
- **Per-station output routing.** A job station can be flipped between "to storage" and "to exports"
  from its own screen, on top of whatever the job's JSON `export` flag says. The JSON says what a
  recipe is *for*; the switch says what this colony is doing with it today — without it, whether a
  colony can trade at all would be a datapack's decision rather than a player's.
- `outpost_beacon` block: a small remote claim tied to a parent colony. It shares the parent's
  claim and permission context, has its own `outpostClaimRadius` (widened by a `RANGE` module), and
  has **no research, no morale, no housing and no food store** — its job stations run on the parent's
  colony tick, under the parent's morale, feeding the parent's storage.
- Outpost rules: max `outpostsPerColony`, same dimension, within `outpostMaxDistance`, never inside a
  colony claim or another outpost. The parent is the nearest colony the placer may act on.
  **An outpost cannot graduate into a colony in 0.1.0** — break it and place a beacon.
- An orphaned outpost (parent dissolved) goes inert immediately and is swept by the retention pass.
  It is never silently re-parented to a neighbour, which would be a claim exploit.

**Datapack content — Stage 3**

- Four content types loaded from datapacks at
  `data/<namespace>/nerocolonies/{jobs,research,housing,exports}/**.json`, each keyed by its file
  path so a pack overrides a definition simply by shipping the same id.
- `content/ColonyDefinitions` — lazy, cached, and reload-aware: the cache is keyed on the running
  server's `ResourceManager` instance, so `/reload` is detected in pure common code with no
  per-loader reload listener and no divergence between loaders. A `generation()` counter lets
  anything derived from the content know when to rebuild.
- **Bad content is never fatal.** Malformed JSON, unknown research-effect types, jobs naming an
  unregistered station or an item from an absent mod, exports whose tag resolves to nothing,
  dangling research prerequisites and research cycles are all logged, collected as
  `ValidationIssue`s and dropped or pruned. The rest of the pack still loads.
- Research effects are a dispatched codec (`housing_tier`, `job_unlock`, `job_slots`,
  `oxygen_efficiency`, `export_unlock`, `morale_bonus`). An unrecognised `type` decodes to an inert
  `Unknown` that logs once, so a pack written for a newer NeroColonies never bricks an older jar.
- A baseline content set: three housing tiers (habitat pod → module → block), four jobs (farming,
  hydroponics, refining, fabrication), eight research nodes across four branches (Habitation, Life
  Support, Industry, Trade) and three export entries. All magnitudes are config-scaled, so the JSON
  is shape rather than balance.

**Colonists, housing and population — Stage 4**

- The `colonist` entity: an **interchangeable labour unit** with exactly four persistent fields
  (colony, home, workstation, job) and no others. No names, no personalities, no schedules. It
  carries nothing player-shaped at all and is therefore never in scope for an erasure request.
- Vanilla goal AI only: float, walk to the workstation by day, walk home at night, stay inside the
  claim, look around. Colonists never break or place blocks, never attack, and have no target
  selector.
- Three habitat blocks plus four job-station blocks. Housing is matched by **block id** against the
  datapack housing tiers, so a datapack can declare any block in the game as colony housing with no
  code on either side.
- `colony/HousingScan` — a cursor over the claim's chunks with a per-slice budget; only a completed
  cycle commits its totals, so capacity never flickers. Unloaded chunks are skipped, never loaded.
- `colony/Population` — the roster grows toward `min(housingCapacity, colonistsPerColony)` one
  colonist per colony tick, gated on life support and food. Losing housing shrinks the roster and is
  the only path by which a colonist is ever removed.
- AI tick-down: with no owner or access-list member within `aiActiveRadius`, a colonist's goals run
  on one tick in four and pathfinding is suspended.

**Life support — Stage 5**

- `oxygen_generator` machine: spends grid power to synthesise oxygen into a Neroland Core gas tank
  (`Identifier`-keyed, millibuckets, gas id `nerospace:oxygen`), with side configuration, upgrade
  modules and a comparator output. Because the tank speaks Core's gas capability, any gas pipe or
  tank can fill or drain it with no NeroColonies-specific API.
- Running generators register themselves with their colony's life support, so the colony tick drains
  from a list instead of searching its claim for machines.
- Life-support state machine: `OK → DEGRADED (grace) → FAILED`. Failure drives morale decay and
  nothing else — it never kills a colonist. Recovery is immediate once oxygen returns.
- **Nerospace is a soft dependency**, consulted only for per-dimension breathability and hazard
  through a single reflective adapter on its published `nerospace.api` facade. With Nerospace absent
  every dimension is breathable, no dimension is hazardous, and life-support machinery is still
  buildable and still runs. Core's `SpaceTags` is honoured as an advisory hint when Nerospace is
  absent, so another mod's planet dimension still needs life support.

**Food, morale and the colony tick — Stage 6**

- `colony/ColonyTicker` — colonies tick on a staggered schedule (offset by their own id, so N
  colonies never share a game tick) under a server-wide `colonyTickBudgetMs` watchdog. A colony that
  is due when the budget is spent stays due and runs on a later tick; deferrals are reported as one
  aggregate line, never per colony.
- **Offline catch-up, not always-on ticking.** Colonies tick only while their beacon chunk is
  loaded; on return, the missed window is clamped to `catchUpMaxHours` and applied in one aggregate
  step at `catchUpEfficiency`. Bounded cost, no chunk-loader exploit, and still a reward for coming
  back.
- Food is recognised **entirely through item tags** (`nerocolonies:colony_food`, which ships
  including `#c:foods` and `#c:crops`), never hard-coded item ids — so NeroAgriculture's produce,
  another farming mod's crops and vanilla bread all feed a colony with no compat code. Bulk staples
  are eaten first, so a mixed supply line does not consume the valuable item on its way to export.
- Six food supply slots on the colony beacon, fillable by hand, hopper or pipe.
- `colony/Morale` — 0–100, recalculated every cycle from config-weighted housing comfort, food,
  life support, overcrowding and (with Nerospace) planet hazard, plus research bonuses. Morale moves
  toward its target and is never snapped.
- Morale drives a smooth production multiplier down to `moraleMinMultiplier` and a hard work-stop at
  `moraleWorkStopThreshold`. **The failure curve is life support loss → morale decay → work stop →
  idle, and it stops there. No colonist is ever deleted.**
- Core threshold events published on crossings only, for `nerocolonies:{food_stock,oxygen,morale}`.
  The event scope is a **colony id — never a player** — so other mods (NeroQuests objectives, for
  instance) can react with zero coupling and no personal data crossing the bus.

### Added (Stages 0–2)

**Neroland Core dependency (1.10.0) — Stage 0**

- NeroColonies now builds and runs against **Neroland Core 1.10.0**, its only hard dependency.
  Every loader manifest declares it as required with `ordering = "AFTER"`, and the version floor is
  the compiled Core version so an outdated Core is refused by the loader instead of failing later
  with a missing method.
- Core supplies the registration seam, the shared config framework, the shared creative tab, the
  per-player data-erasure hook, the machine block-entity base (energy buffer + upgrade modules),
  the universal side-configuration framework, the energy capability lookups and the progression
  gates.
- Optional, runtime-detected soft dependencies declared in every manifest (`ordering = "AFTER"`,
  never mandatory): **Nerospace**, **NeroAgriculture**, **NeroLogistics**, **NeroEconomy** and
  **Energized Power**. NeroColonies runs standalone without any of them.
- Fabric access widener entry for the `BlockEntityType` constructor, which is private on 26.1.2 and
  public on 26.2.

**Platform seams — Stage 0**

- `platform/Services`, `PlatformInfo` and `NetworkPlatform`, one implementation per loader behind
  `META-INF/services`. Every seam is resolved during mod construction, never lazily on a tick path.
- `PlatformInfo` answers mod version, development environment, physical side, `isModLoaded`, the
  loaded-mod list and the config directory — public manifest strings and local paths only.

**Configuration — Stage 0**

- New `config/nerocolonies.properties`, hot-reloadable with `/neroland config reload`. The whole
  0.1.0 schema lands at once — claims and caps, population and performance budgets, offline
  catch-up, life support, the full morale weight set, jobs, exports, outposts, privacy and
  ecosystem integration switches. Every gameplay key is server-authoritative.
- `telemetryEnabled` is deliberately **not** server-authoritative: crash-reporting opt-out is a
  per-client choice a server must never force.

**Telemetry — Stage 0**

- Opt-out, NeroColonies-only Sentry crash reporting: `sendDefaultPii=false`, no hostname, no user
  identity, OS-account names scrubbed from file paths, per-session de-duplication and a hard cap of
  10 events per session.
- **Live and opt-out.** A real NeroColonies Sentry project (EU ingest) is configured, so reports are
  sent unless the player sets `telemetryEnabled=false` in `config/nerocolonies.properties` — a
  client-local key a server can never override. The unconfigured-build guard remains in the code: a
  fork or stripped build whose DSN is back to the placeholder stays a hard no-op and opens no
  connection. See `PRIVACY.md` and `wiki/Telemetry.md` for the full disclosure.

**Networking — Stage 0**

- `network/ColonyNetwork` on its own channel `nerocolonies:main` — a declare-once payload registry
  each loader wires to its own API. It does not reuse Core's channel, whose payload lists are
  drained during Core's own bootstrap. The payload list is legitimately empty at this stage.

**Colony record, claims and permissions — Stage 1**

- `colony/Colony`, an immutable record with a codec: id, name, dimension, beacon position, claim
  radius, owner, access list, timestamps, morale, population, housing capacity, research, life
  support, food stock and outposts. Player-supplied names are sanitised and length-capped on every
  write.
- `colony/ColonyState`, a `SavedData` store on the overworld (`nerocolonies:colonies`) with three
  indexes: by id, by dimension, and a chunk-key index so "which colony owns this block?" is O(1).
- `data/SavedDataRecovery` — the ecosystem's crash-proof saved-data guard. Every accessor goes
  through it; a corrupt file degrades to an empty index instead of an unloadable world.
- A retention sweep that runs **once per server**, dropping expired access-log rows and colonies
  whose beacon block is gone. Unloaded chunks are never treated as evidence.
- `colony/ColonyClaims` — placement validation (per-player cap, server cap, minimum beacon spacing,
  claim overlap), `canBuild`, `canAccess`, and the owner-or-operator dissolve rule.
- `colony/ColonyApi` — the public query surface, **boolean-only**. No method returns an owner UUID
  or a player name.
- `colony/AccessLog` — optional and **OFF by default**. When enabled it records only
  `{player UUID, action, timestamp}`; never chat, never IP, never coordinates beyond a colony id.

**Colony command block — Stage 2**

- `colony_beacon` block, block entity, `BlockItem` and menu. Placing it founds a colony; sneak-
  breaking it as the owner or an operator dissolves one. A refused placement removes the block and
  hands the item back with a translated reason.
- Founding calls `ProgressionGates.tryOpen(CoreGates.FIRST_COLONY)` — `tryOpen`, never `open`, and
  nothing in NeroColonies ever requires a gate to be open.
- Four upgrade module items (speed, efficiency, range, capacity) driving Core's `UpgradeType`
  framework; range modules widen the claim radius live.
- Side configuration on the beacon (energy in, upgrade modules in) plus per-loader energy and item
  capability registration, so cables, pipes, hoppers and third-party automation work with no
  NeroColonies-specific API.
- `menu/MenuOpener` — one guarded door for every `openMenu` call site, so a misbehaving hybrid
  server platform cancels a GUI instead of taking down the server thread.
- Colony beacon screen with five status tabs (Colony / People / Jobs / Tech / Trade), a morale
  gauge, a power gauge, a life-support light and population, food, radius and count readouts — all
  synced through the menu's data slots.
- Every item joins Core's shared creative tab (no mod-owned tab) and the
  `neroland:highlight/{machines,upgrades}` tags.

### Privacy

- The per-player data-erasure hook is registered **early** in common init, before any colony can
  exist. Erasure strips the UUID from every access list, deletes its access-log rows, and either
  transfers owned colonies to the server (default) or dissolves them, per
  `erasureOwnedColonyPolicy`. Transfer is the default so an erasure request cannot be used to grief
  a shared colony.
- Erasure and retention log **counts only**, never identity.

### Notes

- **Textures are placeholder art, generated, not drawn.** Every referenced texture now ships — 12
  block faces, 4 upgrade-module items and the colonist's 64x64 entity sheet — so nothing renders as
  the missing-texture checker any more, but they are programmer art and the real art pass will
  replace them wholesale. See the *Added* entry above for the generator. **All six screens remain
  painted procedurally** — panel, slot wells, trays, gauges, tabs and buttons are all `fill`s — so
  no screen needs a PNG and `textures/gui/` is deliberately empty.
- The access-list editor in the beacon GUI (People tab, owner only) resolves names against **online
  players only** — an offline lookup means consulting the profile cache, which is where names and
  UUIDs are correlated, and doing that from a packet a client can send at will is not a trade this
  mod makes. The offline path is `/nerocolonies colony access add <colony> <uuid>`.
- Client sync is sent when a player opens a colony interface and after every action, not on join and
  not on a timer. A player who never opens a colony screen never receives either payload.
- `JobBoard` and `LifeSupport` hold session state rebuilt from self-registration on load; both are
  now cleared on server stop through `lifecycle/ServerStateReset`, together with the definition and
  content caches, so two worlds in one JVM no longer share them.

### Minecraft 26.3

- **Minecraft 26.3** as a new Stonecutter node on every loader — NeoForge `26.3.0.7-beta`,
  Forge `26.3-66.0.2` and Fabric (fabric-api `0.161.0+26.3`, NeoForm `26.3-1`) — built alongside
  26.1.2 and 26.2, so every release now ships **nine** loader × version jars.
- VS Code run/debug configurations (`.vscode/launch.json`, `.vscode/tasks.json`) gain the three
  26.3 cells; the "Build all" task now builds all nine.
- CI (`multiloader.yml`, `publish.yml`) builds, attaches and publishes the 26.3 jars.
- Requires **Neroland Core 1.13.0** (was `1.10.0`) — the first Core release with a 26.3
  build. The loader range still derives from the pin (`[${nerolandcore_version},2.0)`).

### 26.3 port notes

- Block classes build their codecs through Core's `BlockCodecs` (26.3 removed block-type codecs); `codec()` is kept without `@Override` so one source compiles on every version.
- 26.3 API differences are handled with Stonecutter blocks: `PoseStack#rotate` (was `mulPose`), the new `Prediction` argument on `drop` / `placeItemBackInInventory`, `setPermanentlyInvulnerable`, and similar renames.
- Build: the shared `common/` Java source is now preprocessed by Stonecutter for every non-active node (`stonecutterProcessCommon`), so common code can carry `//? if >=26.3 {` blocks, and `common/src/main/resources-<mc>` overlay folders are merged over the shared resources for matching nodes (`mergeCommonResources`). The active node still compiles the raw `common/` folder.
- Build plugins aligned with Neroland Core: ModDevGradle `2.0.147` (the older 2.0.141 cannot set up NeoForge 26.3), ForgeGradle `7.0.40`, Stonecutter `0.9.8`.
