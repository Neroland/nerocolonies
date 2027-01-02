# Project context for AI coding agents — nerocolonies

> Modrinth is temporarily being removed from the upload and is no longer being referenced. Avoid making references to modrinth.

> `CLAUDE.md` and `AGENTS.md` are kept **byte-identical**; update both together.

## The mod

- **NeroColonies** — the settlement layer of the Neroland sci-fi Minecraft mod ecosystem, built on
  **Neroland Core**. A colony beacon claims ground and two founders arrive; the player supplies four
  Starter Works, and from then on the colony grows through five stages on its own. Everything
  belongs to the colony rather than to any one block — one shared store, one population of
  **Nerans** (each with a trade), one morale figure, one research tree, one export buffer, one
  needs list, one Gratitude Cache.
- **Player-facing name: Nerans.** The colony's people are *Nerans* in every string a player reads.
  The entity id stays `nerocolonies:colonist`, the classes stay `Colonist*` and the config keys
  stay `*Colonist*`, so existing worlds and configs load. Never rename any of them.
- Mod id: **`nerocolonies`** (matches the registry namespace + every loader manifest). Package root:
  `za.co.neroland.nerocolonies`. Author: **Neroland**.
- Version: **2.0.0** (`mod_version`), the release of the ten big features. New state of a feature goes in its own package and side store.
- **Visitors and the Inn (2.0.0)**, in `colony/visitors/`. The side store `ColonyVisitors` is the truth: each `Guest` has an id, a kind and
  joy, and `entity/VisitorEntity` is only its body (same id, never saved, can't be hurt, never a Neran: nothing that counts people may count it).
  `VisitorCycle` is the one place a visit counts, by the body (`VisitorGoal`) or by the colony cycle after a grace time, never both; numbers are in
  the pure `VisitorRules`. What guests leave goes to `till` and is settled by `VisitorTakings`: coins on the path of `ExportBuffer.sell`, or a
  parcel of goods, within `visitorDailyCoins`. `InnDesk` checks and changes everything for a player. What they visit is data
  (`data/<ns>/nerocolonies/attractions/`, `AttractionDefinition`): a building's id, never a class or a dependency. An Inn is the blueprint role `inn`.
- **The colony tour (2.0.0)** is in `colony/tour/`. `TourPlaces` reads what a colony has to show, the pure `TourRules` picks and orders the stops, and
  `Tours` runs them: one guest, one guide, all of it session memory with an erasure hook. `TourDesk` checks everything for a player; what needs
  attention is for members only. The guide (`entity/ai/TourGoal`) is never taken from a child or a Guard, and the colony cycle does its work.
  Lines are data (`tour/`, `content/TourDefinition`): a new building, role or trade needs one (`TourFilesTest`), and a feature that is no
  building gets its stop in `TourPlaces`. Text goes out as keys (`Words`), never a player's name or place. `entity/TourMarkerEntity` is only a
  picture, seen by its guest alone. The tour also runs in the two sandbox colonies.
- **School and masters (2.0.0)**, in `colony/school/`. `SchoolCycle` is the one place a day's lesson or visit counts (in class through
  `LearnGoal` and `TeachWork`, else by the colony cycle at noon and evening, never twice), pairs apprentices and makes masters; numbers are in the
  pure `SchoolRules`. A classroom is a School Board and the stairs that face it (`SchoolSites`, blueprint role `school`). `SchoolDesk` checks and
  changes everything for a player. Side store `ColonySchool` holds a `Pupil` for each Neran entity id: never a player, and `name` only when it is
  one of the mod's own name keys (`Pupil.generated`), never a name tag's text. Nobody loses what they know: change a trade through
  `ColonistEntity.setProfession` only. `Signature` signs what a master makes in `OrderCycle.stepFinished`: only items that wear out and never stack.
- **The Deep Mine (2.0.0)** is dug under the Mine Head, in `colony/mine/`. `MineLayout` and `MineRules` are pure and see the world only through
  `MineWorld` (`ServerMineWorld` live, a fake in tests): a cell is opened only once all its sides are closed, so water, lava and caves never
  get in. `MineCycle.dig` is the one place a block is dug, for a Miner (`MineWork`) and for the colony cycle alike, so nothing is paid twice.
  `MineDesk` checks and changes everything for a player; side store `ColonyMines`, no player in it. The lift (`entity/MineLiftEntity`, saved)
  carries players and Nerans; nobody may ever be lost in it: whatever ends it puts riders down at a stop. `OreCartEntity` is only a picture.
  Ores are data (`mine_ores/`), drills are tagged machines in `nerocolonies:mine_drills`. Nothing off the server tells where a mine or find is.
- **Own buildings (2.0.0)** let players design buildings, in `colony/designs/`. The Design Book (`item/DesignBookItem`, through
  `ServerPlayerGameModeMixin`) marks a house, Core's `plan` package reads it (never write a plan or code format here), and a `Design`
  (one to three immutable plans, facing south) goes into the side store `ColonyDesigns`. `DesignBlueprints` turns each level into an
  ordinary `Blueprint` with the id `nerocolonies:own/<number>/<level>`, which `ColonyDefinitions` adds to what the pack brings: ask
  `blueprint...` lookups as always, and `packBlueprints` only where a player's design must not count (the colony's own choice of what
  to build). `DesignDesk` is the one place that checks and changes a design for a player; `DesignRules` and `DesignLevels` are pure.
  A design pays for each block as it is laid, for what `DesignCosts` says (`PlanBlocks.materials`): what a block gives when broken
  must never be worth more than it cost. Codes and files are hostile input: cap before decoding, and check them like a marked
  house. A deleted design in use is only retired, and its blueprints stay until the last building is gone.
- **Building jobs (2.0.0)** give buildings of other mods a real job, in `colony/duty/`. A duty file
  (`data/<ns>/nerocolonies/duties/`, `content/DutyDefinition`, pure `DutyRules`) names buildings and one kind of `Duty`; loading adds
  the trade to their `unlocks`. `Duties` keeps when each is due and `Duties.perform` is the one place a job is done, by `DutyWork`
  (behaviour `nerocolonies:duty`) or, two cycles later, by the colony cycle. A sibling is reached by data, Core or an item's own saved
  data (`ForeignData`), never a class. Whatever concerns a player (trophies, standing) is for the owner only, read when used, never kept.
  `JobDesk` checks and changes everything for a player.
- **Tagged machines (2.0.0)** let the colony look after machines players built, in `colony/machines/`: a
  Machine Tag (`item/MachineTagItem`, through `ServerPlayerGameModeMixin`) puts a `TaggedMachine` into the side store `MachineTags`
  (`nerocolonies:machines`, no player in it). `MachineDesk` is the one place that checks and changes one for a player: the screen,
  `MachineCommands` and the tag all go through it; `MachineView` is what screen, commands and the link section `machines` show;
  `MachineRules` is pure. The items are moved by `MachineTending` and `TendWork` like those of mod buildings. Suggested settings are
  data (`content/MachinePreset`, `machine_presets/`). Ask `ClaimChecks` and the container itself before tagging; never reach into
  storage blocks (`nerocolonies:not_machines`). `entity/MachineTagEntity` is only a picture, kept by `MachineLabels`.
- **Colony orders (2.0.0)** live in `colony/orders/`: an Order Board takes "make N once" or "keep
  N in stock", and a Pickup Counter hands out what is done. Making files (`data/<ns>/nerocolonies/making/`, `MakingDefinition`,
  pure `MakingRules`) say what a building's trade can make, `RecipeBook` turns them into `MakingRecipe`s from the server's own
  recipes, the pure `OrderPlanner` splits orders into steps (stock first, minus `OrderReserves`), and `OrderCycle` hands out
  batches to `OrderWork` or does them itself once a trade's Nerans had their turn. `OrderDesk` is the one place that checks and
  changes orders for a player. `OrderCycle.stepFinished` is the one moment a step is done: anything about who made what
  belongs there. A tool a Neran works with is made by the colony cycle only.
- **Streets, bridges and trams (2.0.0)** live in `colony/streets/`. `Footfall` (memory) counts steps, `Streets` is the colony cycle
  and the one place Builders ask for work, and everything that stands is a `Piece` of a `StreetPart` in the side store `ColonyStreets`.
  `StreetWork` lays one piece (price, land rules, goods out of storage), and a dug-up piece goes back into the queue. Pure rules:
  `StreetRules`, `Crossings` (bridges and steps), `TramRules`, `TrackShape`. `StreetDesk` is the one place that checks and changes
  streets for a player: Planner (`StreetPlanner`) and `StreetCommands` both go through it. `Trams` drives one unsaved `entity/TramEntity`
  a colony over the line of `TramLines`: riders are vanilla passengers, never cargo, and whatever ends a ride sets them down beside
  the track. A handcart is a picture of what a Porter holds (`CarryRules`). Foreign stations are block tags (`tram_connections/`).
- **Walls, gates and the alarm bell (2.0.0)** live in `colony/walls/`. A `Wall` is a line, a grade and gates in the side store `ColonyWalls`; the
  pure `WallLayout` turns it into `WallPiece`s (`WallLayoutTest` walks it in 3D: nobody gets in, every tower can be climbed), `Walls` is
  the colony cycle and what Builders ask for work, and `WallWork` is the one write path. `WallDesk` checks and changes everything for a player
  (`WallPlanner`, `WallCommands`, the bell). A wall must never cut a Neran off: `Walls.routeNeeded` and the cut-off check add gates. `Gates` opens
  and shuts them: a member can open any, a visitor can always get out, and `nerocolonies:neran_doors` lets Nerans plan through. `Alarm` is
  session memory (pure `AlarmRules`): every alarm ends by itself, attacks nobody and names nobody; `ColonyDefence.isValidTarget` stays the one
  rule. Goals: `TakeCoverGoal`, `ManWallGoal`.
- **Older releases** (1.12.0 spares living trees: ask `Construction.offLimits(state)` (block tags `protected` and
  `living_trees`) before anything the colony breaks or replaces, never the `PROTECTED` tag alone (`LivingTreesTest`). 1.11.0 finishes the block textures with the Neroland block style (`tools/neroland_style.py`).
  1.10.1 files claims per world in `colony/ClaimIndex`: colonies on two worlds may stand at the
  same coordinates, so never key anything by position or chunk alone. 1.10.0 adds trade lanes and expeditions in `colony/trade/`, and the Trade Dock
  (`block/TradeDockBlock`, three blueprint levels); see "Goods are in exactly one place" below. A colony cycle
  (`TradeCycle`) plans loads from a lane's standing orders, Porters (`DockWork`) or the cycle itself bring the goods to the
  dock, and a carrier takes them. `TradeDesk` is the one place that checks and changes trade for a player: the dock's
  screen, `TradeCommands` and the link actions all go through it, and `TradeView` is what they all show. Expedition finds
  come from `tools/gen_expedition_loot.py` (`--check`; edit the Python, never the JSON). 1.9.0 adds linked crates: `colony/LinkedCrates` finds containers in the block tag
  `nerocolonies:linked_crates` that touch one of the colony's boxes (touching is the opt-in; loaded chunks, own claim or
  outpost, at most 64, session cache, setting `linkedCrates`), and `ColonyStorage`'s reads and draws cover them after the
  colony's own stock through the touching face. Never insert into one, never count it as capacity, and read stock through
  `ColonyStorage.stacks`, not `store.storage()`; 1.8.0 adds the exhibit in Core's Nero Mods Demo world: `demo/NeroColoniesDemoModule`
  (26.3 and newer) lays out one small colony through `colony/GalleryExhibit`, a second sandbox colony with a fixed made-up
  id that the gallery commands neither find nor clear; its beacon is bound but `sandboxTick` only refreshes readouts, never
  a colony cycle, and its Nerans work through the midday meal because that world's clock stands at noon; 1.7.0 adds
  Minecraft 26.4.1; 1.6.0 meets Neroland Core 1.36.0's breathable-air contract: a Colony Oxygen
  Generator supplies air to players through `BreathableAir.supply` (source `nerocolonies:oxygen_generator/<hex pos>`,
  pure rules in `colony/ColonyAirRules`, keeps `COLONY_RESERVE_MB` for life support, withdrawn in
  `preRemoveSideEffects` / `onRemove` below 1.21.5, never on unload), and `LifeSupport.tick` meets demand from air
  above the beacon that NeroColonies did not make (`breathable(level, pos, MOD_ID)`, loaded chunks only); 1.5.0 shows which Core modules an empty module slot accepts on hover and
  requires Neroland Core 1.35.0; 1.4.0 drops the mod's own four upgrade modules for Neroland Core 1.33.0's
  (`nerolandcore:*_module`; every module slot classifies through `UpgradeModules.CLASSIFIER`, and Core's `LegacyIds`
  loads the old `nerocolonies:*_module` ids as Core's) and names the oxygen generator "Colony Oxygen Generator"; 1.3.0 adds Minecraft 26.4 on NeoForge, Fabric and Forge; 1.2.0 drops the 270-slot storage total: every Storage Crate and Colony Depot adds its
  slots, up to `ColonyStores.MAX_STORAGE_SLOTS` (32,400, the 16-bit screen sync bound); storage is the last window in the
  beacon's slots and grows. 1.1.0 adds map path lines, a beacon card and located enemy alerts on Core 1.27.0, in `map/`; the last release before 1.0.0 was 0.11.0). 0.3 was the living-colony rework (stages, professions, 51 blueprints,
  roles and defence, the Gratitude Cache, the Colony Planner, link schema 2, the gallery); 0.4 added
  NeroEconomy payouts; 0.5 ships the Colony Chronicle quest chapter, nine record gates, three new
  threshold channels and the two quest-hook rewards; 0.7 adds planetary colony types (`ColonyType`,
  derived once at founding from Nerospace's `colonyProfile()`), the `colony_types` content filter,
  six planetary profiles, the terraform claim policy and link schema 3; 0.8 adds the Storage Crate
  (storage lives in crates and depots), materials drawn as blocks are laid, eating from storage, four
  beacon module slots and real work for every trade. 1.0.0 ships all of the following steps together; the
  0.12–0.25 labels below are development step labels, never released versions. 0.12 adds tiered buildings on
  reserved plots, the chest-like storage screen, colony renaming and the needs overlay; 0.13 adds Neran-laid paths (`Paths` A* router,
  `PathWork`, the `ColonyPaths` side store, a speed bonus on `nerocolonies:paths`); 0.14 adds
  building-owned work sites (`WorkSites` geometry, `WorkSiteWork`, the `ColonyWorkSites` side store:
  shared quarries and fields sized by the building's level, reserved ground, fences and lights from
  storage); 0.15 adds pens and goods on foot (the `pen` site kind with `PenRules`
  and the Beastkeeper's `PenWork`: herding one animal at a time, never teleporting, breeding to a cap,
  optional culling, a gate that never stays open; `GoodsWork` + `CarryRules`: Miners, Farmers and
  Foresters walk their gathered goods to a box) and the gallery's path, work-site and pen exhibits
  (`GalleryWorks`); 0.16 adds six trades: the Fisher (`FishWork` + `FishingRules`, a fixed catch
  table, Fishing Hut), the Rancher (`RanchWork`: shears, milks and gathers at the Kennel's pen, which
  `PenWork` then leaves to it), the Miller and Mason (`WorkshopWork` over `TradeRecipes` batches with
  reserves and caps; Mill, Mason's Yard), the Lamplighter (`LampWork` + `PathLighting` + `PathLights`,
  lights beside laid path cells; Planning Hall) and the Porter (`PorterWork`: loose items and
  `CarryRules.relieve` load takeovers; Hauler's Depot); `ColonyPaths` gains capped `laid` and `lit`
  lists; 0.17 adds
  self-maintenance (`RepairRules` (pure) + `RepairQueue` + `ColonyRepairs`: a budgeted blueprint survey
  each colony cycle queues damaged cells (session memory only, capped at 512), Builders and Masons repair
  them from storage through `RepairWork` and `Construction.layBlock`; dug-up laid path cells are re-queued,
  fallen path lights forgotten, quarry and field rings re-dressed; `/nerocolonies colony repairs`;
  the gallery's repairs exhibit).
  0.18 adds mod buildings (blueprints other mods ship under `data/<modid>/nerocolonies/blueprints/`,
  derived by namespace in `ModBuildingRules`, checked by `ModBuildingValidator` and
  `tools/check_blueprints.py --mod`; supply-only, started only with the full bill in storage; orphans
  forgotten once per content load by `OrphanRules` + `ColonyOrphans`; their own gallery district).
  0.19 makes the twelve
  `planetary/*` blueprints level I of chains whose levels II and III Nerospace 2.8.0 ships as mod
  buildings (`upgrade_to` into `nerospace:`; a missing level in an absent or blueprint-less namespace is
  noted quietly through `ModBuildingRules.absentOptionalTarget`) and lets mod buildings use
  `nerocolonies:` blocks and items.
  0.20 adds wonders: `content/WonderDefinition` files under
  `data/<ns>/nerocolonies/wonders/` name a phase chain (an ordinary `upgrade_to` chain, phase 1 at level 1),
  `min_stage`, `colony_types` and an `effect`; `WonderRules` (pure) validates them and computes the
  overlay reach; phases are supply-only, one of each wonder per colony (`Construction.wonderAllows`), and
  wait on the needs list (`Reason.WONDER`); `colony/Wonders` + the `ColonyWonders` side store fire
  `nerocolonies:wonder_phase` and, with Nerospace 2.9.0, spread a `terraform` overlay ring by ring
  (`NerospaceTerraforming.applyTrusted`, past the claim up to the phase radius unless `wonderTerraformPastClaim` is off, never into
  another claim, never loading a chunk) and relieve oxygen demand in `LifeSupport`.
  0.21 adds machine tending: `content/TendingDefinition` files under
  `data/<ns>/nerocolonies/tending/` name a mod's buildings and, per machine block they place, inputs and fuel
  (`keep`, `reserve`, face) and outputs, with a per-machine budget per colony cycle; `TendingRules` (pure)
  validates them and holds the arithmetic; loading adds the nineteenth trade, the Engineer
  (`nerocolonies:engineer`, `TendWork`), to the tended buildings' `unlocks` (blueprint files unchanged);
  `colony/MachineTending` is the guard (own building's blueprint cell, colony, dimension, loaded, claim, same
  block, a `Container`; faces through `WorldlyContainer`), the moves and the colony cycle's fallback for
  machines no Engineer tended within `WINDOW_CYCLES`; shortfalls go on the needs list (`Reason.MACHINES`);
  all of its state is session memory.
  0.22 adds colony power sharing: a tending rule's optional `power` field
  (`{"share": 1..10000000}`) marks its block as a power source; `content/PowerRules` (pure) holds the guard order,
  the fair split (water-filling, odd units to the first) and the simulate-then-commit rounds over Core's
  `NeroEnergyStorage`; `colony/ColonyPower` is the world side: once a colony cycle it draws from its own power
  buildings' blueprint cells up to each share and inserts into the energy-taking blocks of its other finished
  buildings and its oxygen generators (filed with `LifeSupport` whether or not they run; the one player-placed
  exception), through Core's `EnergyLookup` on a face, with the same guard as tending plus `colonyPowerSharing`
  and `colonyPowerPerCycle`; never in the sandbox, never gating life support; session memory only;
  `/nerocolonies colony info` reports each source.
  0.23 adds colony crops: `content/CropDefinition` files under
  `data/<ns>/nerocolonies/crops/` name a mod's buildings and its crops (`seed` item, `crop` block, both of the
  file's own namespace, `min_field_level` 1..3 default 3, `keep` 1..256); `CropRules` (pure) validates them
  (a plain crop block without a block entity only) and holds the share rule (a field's outer ring, its resource
  cells, takes a resource crop while a seed is stored; the inner cells always grow food), replanting and the
  needs rule; `colony/ColonyCrops` resolves a colony's active crops from its finished buildings (session cache);
  the Farmer's existing `FieldWork` sows, harvests (`CropBlock#isMaxAge`) and replants them on the same land
  rules; a shortfall goes on the needs list (`Reason.CROPS`); `/nerocolonies colony info` lists each crop.
  0.24 adds export sales: `content/ExportSaleDefinition` files under
  `data/<ns>/nerocolonies/export_sales/` name a mod's buildings and each one's `items_per_sale` (1..3456);
  `ExportSaleRules` (pure) validates them and holds the rate (the best finished building's, never summed) and
  the due rule; `colony/ExportAutoSale` sells every `exportAutoSaleIntervalCycles` colony cycles through
  `ExportBuffer.sell(server, colony, maxItems)`, the one sale path the beacon button and `colony sell` use (same
  owner payee, prices, keys and budgets; no price bonus; never in the sandbox; session memory only);
  `/nerocolonies colony info` reports it. NeroEconomy's Trading Post is the first selling building.
  0.25 adds building morale: `content/MoraleBonusDefinition` files under `data/<ns>/nerocolonies/morale/` name a
  mod's buildings and each one's `bonus` (whole morale points, 1..10); `MoraleBonusRules` (pure) validates them and
  holds the best-not-summed rule and the cap; `colony/ColonyMoraleBonus` (session cache only) gives the best
  finished building's bonus, cut to `moraleBuildingBonusCap` and off with `moraleBuildingBonus`, never in the
  sandbox; `Morale.target` adds it next to the research bonus (still clamped); `/nerocolonies colony info`
  reports it. NeroDecor's Promenade is the first morale building.
  All of 1.0.0 is verified by the cell builds (the 26.3 cells and NeoForge 1.21.1), `ecjCheck` and the JUnit
  suite. Since then the `check*` client game tests play each feature in a real client (see "Build & verify").
- Targets **MC 1.20 through 26.4.1** (`mc_versions`) on **NeoForge (1.20.2+), MinecraftForge/Forge (all but 1.20.5, which
  Forge has not released), and Fabric** → **60 cells**, the same matrix as Neroland Core (old-version code lives in `//?` blocks and the rename list in
  `stonecutter.gradle.kts`; the source stays in the 26.x state).
  **Java 25.** Mappings = official Mojang names (26.x ships de-obfuscated; no Parchment).
- **Neroland Core is the only hard dependency** (floor 1.44.0, the `nerolandcore_version` pin). Nerospace, NeroAgriculture,
  NeroLogistics, NeroEconomy and Energized Power are optional, detected once at init, and interop
  runs through tags and capabilities. No third-party mod is a dependency in any build script.
- **NeroQuests is never a dependency, in any form** — no import, no manifest entry, no `compileOnly`.
  The quest pack under `data/nerocolonies/neroquests/` is inert data plus lang keys; the only
  contract with a quest mod is Core's gates and threshold bus. `QuestPackTest` checks the pack.

## Working rules

- **Keep responses concise and direct** — minimal verbosity, minimal formatting.
- **POPIA & GDPR**: keep all logging/telemetry/scripts compliant — only public version strings, never
  personal data; minimise data, set retention limits, support export/erasure and opt-out.
- **NEVER commit or push automatically.** Leave changes **staged**; the developer reviews and commits
  with native git (the source of truth).
- **Use relative paths only** — never hard-code machine-specific absolute paths in committed files.
- **Never run commands against production databases.** Treat any DB command as illustrative.

## Architecture rules that are not negotiable

- **Server-authoritative.** The client renders synced state and never decides a colony outcome. Every
  intent off the wire is re-derived server-side (reach, claim, permission, op code) before it acts.
- **The public ownership surface is boolean-only.** `ColonyApi` answers "is this claimed?", "may this
  player build here?" — it never returns an owner UUID or a player name, and neither does any
  payload, command, snapshot, event, alert, log line or telemetry field. Membership is reported as a
  **count**; the link surface adds only the requester's **own** role.
- **One narrow exception: the Roles tab.** A viewer who may manage a colony's members (owner, Chief
  or operator) is sent the *names* on that colony's Ally, Chief and Enemy lists, resolved on the
  server when `ColonySnapshotPayload` is built, never stored or logged, and never with a UUID on the
  wire. Nobody else is sent names, and nothing else may copy this exception.
- **Every permission question goes through `colony/ColonyPermissions`** (`can`, `check`, `allows`)
  and every role change through `colony/ColonyMembership`, so commands, the GUI and link actions
  cannot disagree. Hierarchy: Owner ⊃ Chief ⊃ Ally; operators act as owner in game, never over the
  link. An Enemy is never a member.
- **Role lists are the only stored player ids besides the owner slot.** Allies are the access list
  on the `Colony` record; Chiefs and Enemies live in `ColonyRoles`. Each list is capped at 64,
  lives as long as its colony, and is purged by the erasure hook in `data/NeroColoniesData` —
  an Enemy listing included. Kill attribution (the retribution rule) and the Colony Planner's
  selection are memory-only: never store or log either.
- **Every `SavedData` accessor goes through Neroland Core's `SavedDataRecovery`**
  (`za.co.neroland.nerolandcore.data`). A direct `getDataStorage().computeIfAbsent(...)` is a
  review failure, and the erasure hook calls `SavedDataRecovery.backupNow` for every store it
  purges so the erasure reaches Core's last-known-good backup too.
- **Every `openMenu` call goes through `menu/MenuOpener`.**
- **Colony storage lives in boxes.** Capacity comes only from the Storage Crates and Colony Depots
  recorded in `colony/ColonyStorageBlocks` (plus beacon `CAPACITY` modules while a box stands), with no fixed total; a
  colony with none has no storage, and the Starter Works wait for one. A box going (player break or
  `prune`) goes through `ColonyStorage.settle`, which packs the goods into what is left and drops only
  the overflow. A build's materials stay in storage and are consumed per block laid
  (`Construction.remainingMaterials`); never take them up front.
- **`Colony` has 17 components and its codec is split** (`BASE_MAP_CODEC` with the sixteen 0.6
  fields, plus `colony_type`, both over one flat map; `ColonyCodecCompatTest` guards it). The
  seventeenth, `colonyType`, was the owner-approved exception (D10). Do not add more: new
  per-colony state goes in a side store, not on the record: `ColonyStores` (goods),
  `ColonyConstruction` (builds, finished structures, plans), `ColonyRoles` (Chiefs and Enemies),
  `ColonyLife` (stage, counters, Gratitude Cache, prioritised need, sandbox flag), `ColonyPaths`
  (routed buildings, queued path cells), `ColonyWorkSites` (work sites), `ColonyWonders`
  (wonders) and `trade/ColonyTrade` (`nerocolonies:trade`: sister colonies, lanes, loads, parcels, expeditions), `orders/ColonyOrders` (`nerocolonies:orders`: orders, goods at the counter, counter
  positions; never who ordered), `machines/MachineTags` (`nerocolonies:machines`: tagged machines) and `duty/ColonyJobs`
  (`nerocolonies:jobs`: faction, today's deliveries and notices, switches; never who), `streets/ColonyStreets` (`nerocolonies:streets`: streets,
  bridges, tram line), `walls/ColonyWalls` (`nerocolonies:walls`: walls, gates, bells), `designs/ColonyDesigns`
  (`nerocolonies:designs`: players' building plans; never who drew one or where), `mine/ColonyMines` (`nerocolonies:mines`: Deep Mines) `school/ColonySchool` (`nerocolonies:school`: what Nerans learned) and `visitors/ColonyVisitors` (`nerocolonies:visitors`: fame, guests and sums of an Inn). Machine tending, colony power, colony crops, export sales and building morale add no store: `MachineTending`, `ColonyPower`, `ColonyCrops`, `ExportAutoSale` and `ColonyMoraleBonus` are session memory. Every dissolve
  path, erasure under the `dissolve` policy included, must forget all of them at once:
  `Construction.forget` drops the build record, the role lists, the life record, the path
  network, the work sites, the wonders (rolling their overlays back) trade (`TradeCycle.forget`) and orders (`OrderCycle.forget`), and the goods
  go through `ColonyStores`. Where a colony is given up in play, `TradeCycle.goodsHome` runs first, and `OrderCycle.goodsHome`, so goods on the dock
  come back with the rest.
- **Goods are in exactly one place.** A traded item is in colony storage, in a Porter's hands, on a lane as waiting
  cargo, in a carrier's care, or in a parcel on the receiving dock. The parts of an order are in storage, in a Neran's hands
  or done and on the counter. Move it, never copy it, and take it out before
  putting it down. Carriers are reached only through Core's `Freight`; `CaravanFreight` is NeroColonies' own carrier, and
  `entity/TradeCartEntity` is only its picture: it holds no goods, and only a cart told to `standStill()` is saved.
- **Expeditions always come home.** The Nerans who are away live in the trade store and count as residents; nothing
  that happens may lose one or its experience. Nothing sent to a screen, the app, the map, a log or an event may carry
  a player or a position from trade: the other end of a lane is a colony id and a name, and the map layer
  `nerocolonies:trade_lanes` draws a lane only for a viewer who may see both colonies. The sandbox never trades.
- **A Neran carries only this:** colony id, home, workstation and job, founder flag and arrival
  time, profession id and experience, a nine-slot carry inventory, child flag and birth time, and
  an optional generated display name from the lang-file pool. Nothing player-shaped goes on the
  entity, and a generated name never comes from a player.
- **The colony changes blocks only under the land rules.** Construction, land clearing, path laying and
  the Farmer, Forester and Miner behaviours break and place blocks, always inside the claim (re-checked
  per cell), never a block in `nerocolonies:protected`, never a block entity, never into a cell a
  living entity occupies, and with every drop going to colony storage. Clearing touches only
  `nerocolonies:clearable`; the Miner breaks only `nerocolonies:quarryable` and never beside a fluid;
  fields and quarries are never sited on the colony's buildings or the active site. A work site's
  reserve is kept two blocks clear of buildings, plots, the active site and other reserves, and new
  buildings, plots, hand placements and paths keep off it; dressing a site places only fences and
  lights taken from storage, into air or clearable vegetation.
- **Only Guards and guardian animals fight, and `ColonyDefence.isValidTarget` is the one rule:**
  hostile mobs (not creepers) and players on the colony's Enemy list, inside the claim plus
  `guardPursuitMargin`. Nothing else is ever targeted.
- **Autonomous planning is the default.** Only the owner and Chiefs place buildings by hand (the
  Colony Planner), every placement is validated on the server, and a plan is paid for and built
  like any other building.
- **Population grows two ways, births first.** From the Growing stage a birth is rolled before
  arrivals each cycle (two adults, one free bed, a food surplus, morale). Arrivals into free housing
  are gated on food and life support, and once a colony is Growing with breeding on a newcomer comes
  only every `immigrationIntervalCycles` cycles (`Population.arrivalDue`).
- **The stuck rescue is the only teleport.** `Construction.rescue` moves a Neran that gave up a
  walk only when it is inside or against a colony structure or the active site with no standable
  neighbour, to the nearest safe spot within 8 blocks in the claim. Never widen it.
- **A claim grows only into free ground.** The growth bonus goes through `ColonyClaims.clampGrowth`
  and never reaches a neighbouring colony's claim.
- **Working Nerans gather for real; the colony tick is the fallback.** The behaviours in
  `entity/ai/profession` do each trade's job and put real drops in colony storage. A trade's
  `outputs` are still rolled in `Professions.produce` for every Neran whose trade has **not** done
  productive work within `WorkAccounting.WINDOW_CYCLES` (2) colony cycles, so a quiet colony keeps
  producing and a working Neran is never paid twice. The last-work times live in the Neran's
  session-only `WorkMemory` and are never saved. Goods only ever move: carried goods are taken out
  of storage exactly, and anything undeliverable goes back to storage.
- **No Core gate is ever required.** `progression/ColonyGates` *writes* gates for other mods to
  read and never reads one for access. The two soft gates (`established`, `self_sufficient`) honour
  their `requires` (`tryOpen`, or the offline UUID path that checks `GateDefinitions` first); the
  **record gates** (`stage_*`, `life_support_online`, `food_secure`, `first_trade`, `first_expedition`, `first_order`, `first_master`, `first_guest`, `first_tour`,
  `first_research`,
  `first_export`, `first_outpost`) have no `requires` and go through `ColonyGates.record`. Only
  gates that ship a file under `data/nerocolonies/neroland_gates/` may ever be written: Core resolves
  an undefined gate to server scope. Colony stages are the mod's own progression: they live in
  `ColonyLife` and only ever go up.
- **Hook gates (`hook/supply_drop`, `hook/morale_boost`) are records a quest mod opens**, handled
  in `progression/QuestHooks`: effect to the player's own colony, then `close` to re-arm. Never
  check one for access; never log the target UUID.
- **Broadcasts and threshold events carry a colony id, never a person.** Every `ThresholdEvents.fire`
  passes `NeroColoniesCommon.MOD_ID` as the source. New count-style channels go through
  `colony/ColonyCrossings`.
- **The gallery's sandbox colony stays invisible:** it never runs a colony cycle and never appears
  in a link section, event, alert, gate write or threshold event. Never mark a real player as an
  Enemy in it.
- **Graceful failure, always.** Life support loss → morale decay → work stop → idle. Nerans are
  never removed as a punishment (losing housing is the only removal path); produced goods are
  never voided, and a Gratitude Cache roll that does not fit is skipped whole, never half added.
- **Mod buildings are derived, pure and supply-only.** A blueprint is a mod building when its namespace
  is not `nerocolonies` or `minecraft` and belongs to a loaded mod (`content/ModBuildingRules`, no
  Blueprint field). It places only its own, `nerolandcore`, `nerocolonies` or air blocks and lists only
  own/core/`nerocolonies` items or own/`nerolandcore`/`neroland` tags (never `c:`), at least one material,
  is never a Starter Works and upgrades only within its namespace; a violator is dropped. A
  `nerocolonies:` blueprint may upgrade into a mod building; without that mod it has no upgrade. It is never built from scrap, starts only
  with its whole bill in storage, is never a stage requirement and never blocks the queue. Orphans
  (blueprint gone) are forgotten once per content load by `colony/ColonyOrphans`: records, builds, plans,
  work sites, path routes and repairs go, Nerans only lose a trade, blocks are never touched, and a
  `nerocolonies:` id or a failed load is never orphaned.
- **The link module is registered LAST in `NeroColoniesCommon.init()`, wholly inside a `try/catch`.**
  Bump `ColonyLinkModule.SCHEMA_VERSION` (now 5) whenever a section's shape changes.

## Build & verify

- Build the cells with the Gradle wrapper, e.g. `./gradlew :fabric:26.4:build` or all nine:
  `:neoforge:26.1.2:build :neoforge:26.2:build :neoforge:26.3:build :forge:26.1.2:build :forge:26.2:build :forge:26.3:build
  :fabric:26.1.2:build :fabric:26.2:build :fabric:26.3:build`. **Never plain `build`.**
- Static analysis: `./gradlew :fabric:26.4:ecjCheck` (the VS Code Problems panel, via `tools/ecj.prefs`).
  The task only FAILS on errors.
- Tests: `./gradlew :neoforge:26.2:test` runs the pure-JVM JUnit suite in `common/src/test/java`
  (about 790 tests in 154 classes; also part of every `:neoforge:<mc>:build`). `common` is source-only, so
  the NeoForge nodes own test execution. Model tests only: no server or client is started. Put the
  pure half of new logic where a test can reach it.
- Trade check: `./gradlew :fabric:26.4.1:checkTrade` opens the game, founds two colonies, runs one lane and one
  expedition (`TradeClientGameTest`) and fails if an item or a Neran goes missing. Run it after a change in `colony/trade/`;
  its pictures are the source of `art/trade/`.
- Order check: `./gradlew :fabric:26.4.1:checkOrders` has a colony make tools, keep planks in stock and work with an empty forge
  (`OrderClientGameTest`), counting every item. Run it after a change in `colony/orders/`; its pictures are the source of
  `art/orders/`.
- Job check: `./gradlew :fabric:26.4.1:checkJobs -PjobMods=<folder>` plays all ten building jobs in a real game, first by the colony
  alone and then by a Neran, with the released jars of the sibling mods in that folder. Run it after a change in `colony/duty/`; its
  pictures are the source of `art/jobs/`.
- Machine check: `./gradlew :fabric:26.4.1:checkMachines` tags a furnace, a smoker and a brewing stand in a real game, lets the
  colony and then an Engineer work them (`MachinesClientGameTest`) and fails if an item goes missing. Run it after a change to
  tending or `colony/machines/`; its pictures are the source of `art/machines/`.
- Design check: `./gradlew :fabric:26.4.1:checkDesigns` marks a house in a real game, has the colony build, live in, repair and upgrade it, and
  shares it by code and file (`DesignsClientGameTest`), counting every block and item. `DesignBlockChecks` lays and breaks every block a design
  may hold and fails when one gives more than it costs. Run it after a change in `colony/designs/`, `Construction` or repairs; its
  pictures are the source of `art/designs/`.
- Street check: `./gradlew :fabric:26.4.1:checkStreets` grows streets, a bridge, steps and a tram line in a real game, rides along and
  counts a Porter's cartload (`StreetsClientGameTest`). Run it after a change in `colony/streets/`, paths or Neran walking; its
  pictures are the source of `art/streets/`.
- Wall check: `./gradlew :fabric:26.4.1:checkWalls` has a colony wall itself in, upgrade the wall and take it down in a real game, shuts the gates
  at night and rings the bell (`WallsClientGameTest`). Run it after a change in `colony/walls/` or to Neran walking; its pictures are the
  source of `art/walls/`.
- Height check: `./gradlew :fabric:26.4.1:checkHeights` has a colony on a hill build in the valley and one below a cliff build on top of it
  (`HeightsClientGameTest`). `SiteHeights` says how far up and down a site may be and which sites need a way to the beacon. Run it after a
  change to `Construction`'s search for a site or to `LongWay` (how a Neran who sees no way finds the stairway); its pictures are the source of `art/heights/`.
- Beacon check: `./gradlew :fabric:26.4.1:checkBeacon` shows every stage and light of the beacon and clicks the border button in a real
  game (`BeaconClientGameTest`). The pure `block/BeaconLight` and `colony/BorderLayout` hold the rules, `colony/ClaimBorder` is session memory.
  The models come from `tools/gen_beacon_models.py` (`--check`; edit the Python, never the JSON); its pictures are the source of `art/beacon/`.
- Mine check: `./gradlew :fabric:26.4.1:checkMine` has a colony dig a shaft and a whole level in a real game, rides the lift, opens the finds,
  stops and closes the mine (`MineClientGameTest`), counting every block. Run it after a change in `colony/mine/` or to the lift; its pictures
  are the source of `art/mine/`.
- Inn check: `./gradlew :fabric:26.4.1:checkInn` has Nerans build an Inn and visitors come, look round, shelter, sleep, move in and go home, and
  the same by the colony cycle alone (`InnClientGameTest`). Run it after a change in `colony/visitors/`; its pictures are the source of `art/inn/`.
- School check: `./gradlew :fabric:26.4.1:checkSchool` plays a school day in a real game: a class, visits, a new trade, talents, a master, signed
  tools, and the same by the colony cycle alone (`SchoolClientGameTest`). Run it after a change in `colony/school/`, `Professions` or
  `OrderCycle.stepFinished`; its pictures are the source of `art/school/`.
- Tour check: `./gradlew :fabric:26.4.1:checkTour` takes the whole tour, a trade's and a mod's in a real game, with a guide, without one and in the
  gallery (`TourClientGameTest`). Run it after a change in `colony/tour/` or to Neran walking; its pictures are the source of `art/tour/`.
- Carrier check: `./gradlew :fabric:26.4.1:checkCarriers -PwithCarriers` trades by caravan, ship, rocket and train, and with a
  colony on Luna, with NeroLogistics, NeroShips and Nerospace in one game (`fabric/src/gametestCarriers`;
  `-PcarrierTrips=ship,luna` runs only those trips). Run it after a change in `colony/trade/` or to Core's freight contract.
- A Cowork agent sandbox cannot decompile Minecraft — run builds natively (or via the local gradle MCP)
  on the developer's machine.
- **Verify the cells build before marking a task done.** Never sign off on an uncompiled change.

## Repo layout — flattened cross-loader build

- **The build IS the repo root.** `common/` (shared source spliced into every node), `neoforge/`
  (ModDevGradle), `forge/` (ForgeGradle), `fabric/` (Fabric Loom). Root build files: `settings.gradle.kts`,
  `stonecutter.gradle.kts` (the REAL root build script; Stonecutter repoints `buildFileName` here — the
  root `build.gradle.kts` is a comment-only file kept for Dependabot), `gradle.properties`, `gradlew`, `gradle/`. Every build script is **Kotlin DSL**
  (`.gradle.kts`); each loader's `build.gradle.kts` is the central script for all of its nodes.
- **Version/loader axis = Stonecutter.** Each loader×MC is a real node `:<loader>:<mc>`
  (`:fabric:26.1.2 :fabric:26.2 :fabric:26.3 :neoforge:26.1.2 :neoforge:26.2 :neoforge:26.3 :forge:26.1.2 :forge:26.2 :forge:26.3`). `common` is
  NOT a node — its source is spliced via `rootProject.ext.commonJava` / `commonResources`. Dependency pins
  live in `gradle.properties` as `*_version_<mc>` keys; `mc_versions=1.20,1.20.1,1.20.2,1.20.3,1.20.4,1.20.5,1.20.6,1.21.1,1.21.3,1.21.4,1.21.5,1.21.8,1.21.10,1.21.11,26.1,26.1.1,26.1.2,26.2,26.3,26.4`.
- **Version-specific code in `common/`.** Non-active nodes run `common/` through Stonecutter (`stonecutterProcessCommon`), so shared code uses the same `//? if >=26.3 {` blocks as the loader `src/` trees. Keep the files in the vcsVersion state, and never put a `*/` inside a disabled block. Datapack files whose format differs by version go in `common/src/main/resources-<mc>/`, which is merged over `common/src/main/resources` for every node at or above `<mc>` (`mergeCommonResources`).

- **Shared build conventions.** The scripts apply the `za.co.neroland.*` convention plugins from
  [neroland-gradle](https://github.com/Neroland/neroland-gradle) (`settings`, `controller`, `neoforge`, `forge`,
  `fabric`) and hold only what this mod does differently, through the `neroland { }` extension. Change shared build
  behaviour in neroland-gradle, not here; plugin and loader-tool versions are pinned there.

## Package map

```text
za.co.neroland.nerocolonies
├── NeroColoniesCommon            the 11-step init(); quest hooks are step 10b, link module step 11
├── config/ telemetry/ platform/  Core config, opt-out Sentry, ServiceLoader seams
├── network/                      own channel, snapshot + definitions payloads, intents
├── data/                         erasure registration, LenientCodecs
├── lifecycle/ServerStateReset    server started/stopped; clears the JVM-lifetime caches
├── colony/                       Colony, ColonyState, ColonyApi, ColonyClaims, AccessLog,
│                                 ColonyTicker, ColonyCatchUp, ColonyStorage/Stores, ExportBuffer,
│                                 HousingScan, JobBoard, Morale, LifeSupport, Population, Research,
│                                 Construction + ColonyConstruction (building, clearing, plans),
│                                 ColonyBuildings (finished buildings and their roles),
│                                 ColonyStage, Growth, ColonyProgress (stages and the curve),
│                                 ColonyNeeds, Professions, ColonyPlanner, GratitudeCache,
│                                 ColonyRoles, ColonyPermissions, ColonyMembership, ColonyDefence,
│                                 ColonyLife (side store), ColonyGallery + GalleryLayout/Court/Kit,
│                                 Paths (pure A*) + PathWork + ColonyPaths (Neran-laid paths),
│                                 PathLights (pure) + PathLighting (the Lamplighter's lights),
│                                 WorkSites + PenRules (pure) + WorkSiteWork + ColonyWorkSites
│                                 (work sites and animal pens), GalleryWorks (pure, the gallery's
│                                 path, work-site and repairs exhibits), RepairRules (pure) +
│                                 RepairQueue + ColonyRepairs (self-maintenance, session only),
│                                 OrphanRules (pure) + ColonyOrphans (forgetting removed
│                                 mods' buildings), Wonders + ColonyWonders (wonders and their
│                                 terraform overlays), MachineTending (tended machines: guard,
│                                 moves, fallback; session only), ColonyPower (power sharing;
│                                 session only), ColonyCrops (colony crops; session only),
│                                 ExportAutoSale (export sales; session only),
│                                 ColonyMoraleBonus (building morale; session only)
│   ├── trade/                    TradeRules + ExpeditionRules (pure), TradeLane, Load, Parcel, Expedition,
│                                 ColonyTrade (side store), TradeCycle (planning, sending, arrivals),
│                                 TradeDesk (every player change), TradeView (what screens and the app
│                                 show), TradeDocks, CaravanFreight, TradeTraffic (the carts in the
│                                 world), Expeditions + ExpeditionKind
│   ├── orders/                   OrderPlanner + MakingRecipe + Order (pure), RecipeBook, OrderReserves,
│                                 ColonyOrders (side store), OrderCycle (plan, batches, fallback),
│                                 OrderDesk (every player change), OrderView
│   ├── machines/                 MachineRules (pure), TaggedMachine, MachineTags (side store), TaggedMachines (reading
│                                 and moving), MachineDesk (every player change), MachineView, MachineLabels
│   ├── designs/                  Design, ColonyDesigns (side store), DesignBlueprints, DesignCosts, DesignRules + DesignLevels +
│                                 DesignOrder (pure), DesignCheck, DesignFiles, DesignSessions, DesignDesk (every player
│                                 change), DesignView, ExampleHouse
│   ├── MakeRoom                  somebody on the spot of a block to lay steps aside
│   ├── streets/                  StreetRules, Crossings, TramRules, TrackShape, Footfall (pure), ColonyStreets (side
│                                 store), Streets, StreetWork, StreetGround, TramLines, Trams, StreetDesk, StreetPlanner
│   ├── walls/                    WallRules, WallLayout, AlarmRules (pure), ColonyWalls (side store), Walls, WallWork, WallGround,
│                                 Gates, Alarm, Shelter, WallDesk (every player change), WallPlanner, WallExhibit
│   ├── mine/                     MineLayout + MineRules + LiftRules (pure), MineWorld, Mine, ColonyMines (side store),
│                                 ServerMineWorld, MineSites, MineCycle, MineDesk (every player change), MineView, MineTraffic
│   ├── visitors/                 VisitorRules (pure), Guest + ColonyVisitors (side store), Inn, VisitorCycle, VisitorTakings,
│                                 InnDesk (every player change), InnView, InnExhibit
│   ├── school/                   SchoolRules (pure), Pupil + ColonySchool (side store), SchoolSites, SchoolCycle, SchoolDesk
│                                 (every player change), SchoolView, Signature, SchoolExhibit
│   ├── tour/                     TourRules (pure), TourPlaces, Tours (session only), TourDesk, Words
│   └── duty/                     Duty (the ten kinds), Duties (when and by whom), ColonyJobs (side store), JobRules (pure),
│                                 one *Duty class a kind, JobDesk (every player change), Tune, ForeignData
├── content/                      ColonyDefinitions + the six datapack record types + effects;
│                                 Blueprint, BlockStateText, StructureNbt, ProfessionDefinition,
│                                 ModBuildingRules (pure) + ModBuildingValidator (mod buildings),
│                                 WonderDefinition + WonderRules (pure) (wonders),
│                                 TendingDefinition + TendingRules (pure) (machine tending),
│                                 MachinePreset + MachinePresetRules (pure) (suggested settings),
│                                 PowerRules (pure) (colony power sharing),
│                                 CropDefinition + CropRules (pure) (colony crops),
│                                 ExportSaleDefinition + ExportSaleRules (pure) (export sales),
│                                 MoraleBonusDefinition + MoraleBonusRules (pure) (building morale),
│                                 MakingDefinition + MakingRules (pure) (colony orders)
├── registry/ block/ item/ menu/  registration, blocks and block entities, menus (via MenuOpener)
├── entity/                       ColonistEntity (the Neran), NeranStatus
│   │                             TradeCartEntity (the caravan's picture)
│   └── ai/                       DayCycle, WalkToGoal + the walk goals, WorkGoal, GuardTargetGoal,
│                                 nav/ (NeranNavigation, TargetResolver, StuckDetector,
│                                 NeranNodeEvaluator: plans through nerocolonies:neran_doors),
│                                 profession/ProfessionBehaviours (the twenty-two behaviours),
│                                 profession/SiteDressing (work-site fences, gates and lights),
│                                 profession/PenWork (the Beastkeeper's pen), profession/GoodsWork
│                                 + CarryRules (pure) (goods on foot to a box), profession/
│                                 FishWork + FishingRules (pure), RanchWork, WorkshopWork (Miller,
│                                 Mason), LampWork, PorterWork, DockWork (the Porter
│                                 loads the Trade Dock), RepairWork (Builder and Mason
│                                 repairs), TendWork (the Engineer), TeachWork (the Teacher; LearnGoal
│                                 takes pupils to class)
├── client/                       client caches, screens, renderers
├── command/                      NeroColoniesCommands (the /nerocolonies tree, built once in
│                                 common) + GalleryCommand, TradeCommands, OrderCommands, MachineCommands,
│                                 DesignCommands, SchoolCommands, InnCommands, TourCommands
├── link/                         ColonyLinkModule/Snapshots/Sections/Trade/Orders/Machines/School/Visitors/Actions/Events/Access
├── progression/                  ColonyGates (soft + record gates, written and never read),
│                                 QuestHooks (the two mod_hook reward gates)
└── compat/                       CompatRegistry, the NerospaceCompat façade, the compile-time
                                  Nerospace bridge (compat/nerospace, found via META-INF/services,
                                  left out with nerospace_compat=false), and the JEI/EMI pages
```

## Conventions (cross-loader)

- **Resources are HAND-AUTHORED in `common/src/main/resources`** — the multiloader does not run datagen.
  Validate JSON after edits. Gameplay content (jobs, research, housing, exports, blueprints,
  professions) lives under `data/nerocolonies/nerocolonies/**` and is loaded at runtime, not baked in.
- **The one exception is the blueprint catalogue**, which is generated: change
  `tools/gen_blueprints.py` and run `python3 tools/gen_blueprints.py` from the repo root (it
  overwrites the blueprint JSON and runs `tools/check_blueprints.py`). A hand edit to a generated
  blueprint is lost on the next run. Every shipped design must stay original; an imported design
  needs a licence that allows redistribution and a row in `CREDITS.md`.
- **Block textures go through `tools/neroland_style.py`** (`save_block` from a generator, `--check` to verify; the same
  file in every Neroland mod). It keeps every pixel's colour and only changes shading; natural blocks are skipped by
  name. Never run a hue change over a block. `tools/gen_textures.py` draws them all and saves through it.
- **Platform seams via ServiceLoader (no Architectury).** Put loader-agnostic code in `common/`; ship one
  impl per loader plus a `META-INF/services` entry. Keep `common/` free of `net.neoforged.*` /
  `net.fabricmc.*` / `net.minecraftforge.*` imports.
- **Resolve every service during construction/`init()`, never lazily mid-tick.**
- Loader entry points: `NeroColoniesFabric` (+ `NeroColoniesFabricClient`), `NeroColoniesForge`,
  `NeroColoniesNeoForge` — each calls `NeroColoniesCommon.init()` during construction, then wires its own
  networking, capabilities and events (`*ColonyEvents`: commands, server started/stopped, a living
  death for the retribution rule, and a player leaving to drop the planner's selection).
- NeoForge/Forge debug tasks use `-PnerocoloniesDebug`; Fabric Loom honours Gradle `--debug-jvm`.

## IDE (VS Code) run & debug

- Workspace: **`nerocolonies.code-workspace`** (single-root `"."`). Import the Stonecutter nodes as **static
  Eclipse projects**: `./gradlew eclipse` (live Buildship/Loom import is disabled —
  `java.import.gradle.enabled=false`). Re-run `./gradlew eclipse` after dependency changes, then reload
  VS Code. Per-node Eclipse project names are `nerocolonies-<loader>-<mc>`.
- **Run/Debug** a cell from `tasks.json` / `launch.json`.

## Wiki — keep `wiki/` updated

- This mod has its own **dedicated wiki** in `wiki/` at the repo root: the player- and
  contributor-facing docs for NeroColonies. It is published to the GitHub wiki by `wiki.yml`, and
  `wiki-guard.yml` blocks private references — **edit `wiki/`, never the `.wiki` repo**.
- **Whenever you add, change, or remove a feature, update `wiki/` in the same change** — treat the
  wiki as part of "done"; code without a matching wiki update is incomplete.
- One page per topic; keep `wiki/Home.md` as the index that links every page, with relative links
  between pages. Validate Markdown via the gradle MCP `markdown_check` (honours `.markdownlint.json`).
- The wiki is **per-mod** — document only NeroColonies here; cross-mod / ecosystem concepts belong in the
  relevant other mod's own wiki.
- The living-colony pages are `wiki/Progression.md`, `wiki/Nerans-and-Professions.md`,
  `wiki/Buildings.md`, `wiki/Roles-and-Defence.md`, `wiki/Gratitude-Cache.md` and `wiki/Gallery.md`.
- `PRIVACY.md` and `USING-CORE.md` at the repo root are part of the same contract: privacy behaviour
  and the Core API surface must stay true of the code. `art/*.md` are the public store pages: keep
  them true as well, and never reference `docs/` or any internal file from them.

## DO NOT

- Commit or push automatically — leave changes staged for the developer.
- Hard-code absolute machine paths in committed files.
- Add loader-specific code to `common/` — use the platform seams.
- Return an owner UUID, a player name or an access list from any public API, payload, command,
  snapshot, event or alert (the Roles-tab roster above is the only exception).
- Store or log a player name, a killer's identity or a planner selection.
- Rename the `nerocolonies:colonist` entity id or the `Colonist*` classes, or say "colonist" in
  player-facing text.
- Grow the `Colony` record past its 17 components (the codec is already split once).
- Add a hard dependency on any mod other than Neroland Core.

## Translation workflow

English is the source language for new and changed text. Community translations are intended to be contributed through Weblate; other-language translations are not required when implementing a feature. Preserve existing translations. This supersedes older instructions that require translating every change.
