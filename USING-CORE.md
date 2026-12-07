# Using Neroland Core

Every Neroland Core API NeroColonies consumes, what it is used for, and where.

**Core floor: `1.29.0`** (`nerolandcore_version` in `gradle.properties`). The manifest dependency
range floors at the compiled Core version on purpose, so the loader refuses a Core too old to have
the APIs this mod compiles against rather than failing later with a `NoSuchMethodError`.

Neroland Core is NeroColonies' **only hard dependency**. Every other Nero mod is optional and
NeroColonies degrades gracefully without them; no third-party mod is depended on at all.

## The table

| Core package / class | Used for | Where |
| --- | --- | --- |
| `config.ConfigSchema`, `config.ConfigValue`, `config.ConfigManager` | The whole config schema — `config/nerocolonies.properties`, hot-reloadable via `/neroland config reload`, with server-authoritative flags per key | `common/src/main/java/za/co/neroland/nerocolonies/config/NeroColoniesConfig.java` |
| `registry.RegistrationProvider`, `RegistrationProvider.RegistryEntry` | Loader-agnostic registration of blocks, items, block entities, entity types, menus and the mod's own creative tab | `common/.../registry/NeroColoniesBlocks.java`, `NeroColoniesItems.java`, `NeroColoniesBlockEntities.java`, `NeroColoniesEntityTypes.java`, `NeroColoniesMenus.java`, `NeroColoniesCreativeTab.java`; `forge/.../forge/NeroColoniesForge.java`; `neoforge/.../neoforge/NeroColoniesNeoForge.java` |
| `entity.EntityRegistrationSupport` | Declaring the Neran's attributes (entity id `nerocolonies:colonist`) through Core's cross-loader entity seam. No spawn placement is registered — a Neran is grown by a colony, never spawned naturally | `common/.../registry/NeroColoniesEntityTypes.java` |
| `machine.AbstractMachineBlockEntity` | The base class for all six block entities: energy buffer, upgrade container, side config plumbing and the shared server ticker | `common/.../block/entity/ColonyBeaconBlockEntity.java`, `ColonyDepotBlockEntity.java`, `JobStationBlockEntity.java`, `OutpostBeaconBlockEntity.java`, `OxygenGeneratorBlockEntity.java`, `ResearchStationBlockEntity.java`; the six block classes that build their tickers (`block/ColonyBeaconBlock.java`, `ColonyDepotBlock.java`, `JobStationBlock.java`, `OutpostBeaconBlock.java`, `OxygenGeneratorBlock.java`, `ResearchStationBlock.java`); and all three loader capability classes |
| `sideconfig.SideConfig`, `SideMode`, `SidePreset`, `Channel`, `RelativeFace`, `SlotGroup` | Per-face item / energy / gas routing on every machine, and the item-slot filtering the `WorldlyContainer` implementations delegate to | `common/.../block/entity/ColonyBeaconBlockEntity.java`, `ColonyDepotBlockEntity.java`, `JobStationBlockEntity.java`, `OutpostBeaconBlockEntity.java`, `OxygenGeneratorBlockEntity.java`, `ResearchStationBlockEntity.java` (the research station uses every one of these except `SlotGroup` — it has no item slots) |
| `upgrade.UpgradeType` | The four upgrade modules — `SPEED`, `EFFICIENCY`, `RANGE`, `CAPACITY` — and reading installed module counts (`RANGE` widens a claim, `CAPACITY` sizes colony storage) | `common/.../registry/NeroColoniesItems.java`, `common/.../block/entity/ColonyBeaconBlockEntity.java`, `common/.../block/entity/OutpostBeaconBlockEntity.java` |
| `upgrade.UpgradeContainer` | The module-item classifier every machine's upgrade container is built with | `common/.../item/ColonyUpgradeItem.java` |
| `gas.GasBuffer`, `gas.NeroGasStorage`, `gas.NeroGases` | The oxygen generator's 16,000 mB tank, its capability surface, and the empty-gas sentinel used on load | `common/.../block/entity/OxygenGeneratorBlockEntity.java`; `gas.NeroGasStorage` also in `forge/.../forge/ForgeColonyCapabilities.java` |
| `energy.NeroEnergyStorage` | The energy capability surface exposed on Forge; the endpoints colony power sharing draws from and inserts into (since 1.0.0) | `forge/.../forge/ForgeColonyCapabilities.java`; `common/.../content/PowerRules.java`, `common/.../colony/ColonyPower.java` |
| `platform.EnergyLookup` | `EnergyLookup.INSTANCE.find(level, pos, face)` finds the energy of a colony building's block for power sharing (since 1.0.0), through a face so the block's side config holds; it also adapts Forge Energy on NeoForge and Forge | `common/.../colony/ColonyPower.java` |
| `platform.FabricEnergyLookup`, `platform.FabricGasLookup` | Registering the energy and gas capabilities on Fabric | `fabric/.../fabric/FabricColonyCapabilities.java` |
| `platform.ForgeEnergyLookup`, `platform.ForgeGasLookup` | The same on Forge | `forge/.../forge/ForgeColonyCapabilities.java` |
| `platform.NeoForgeEnergyLookup`, `platform.NeoForgeGasLookup` | The same on NeoForge | `neoforge/.../neoforge/NeoForgeColonyCapabilities.java` |
| `economy.CurrencyApi`, `economy.CoreCurrencies` | Selling the export buffer: `CurrencyApi.hasRealProvider()` guards the sale, and `CurrencyApi.deposit(..., CoreCurrencies.CREDITS, ...)` pays the colony's owner (its result is checked; goods leave only on success). This is the fallback path: with NeroEconomy's budgeted sibling API installed, the sale is paid through it instead (`compat/neroeconomy/NeroEconomyBridge`). The client snapshot also carries `hasRealProvider()` so the GUI can say why selling is unavailable | `common/.../colony/ExportBuffer.java`; `common/.../network/ColonySnapshotPayload.java` |
| `progression.ProgressionGates`, `progression.CoreGates`, `progression.GateDefinitions`, `progression.Gate` | `ProgressionGates.tryOpen(player, CoreGates.FIRST_COLONY)` when a colony is founded, plus NeroColonies' own gates, which ship as datapack files under `data/nerocolonies/neroland_gates/`: two **soft gates** (`established`, `self_sufficient`) opened only once their own `requires` are met (`tryOpen`, or the offline-capable `isOpen` + `open` UUID overloads of Core 1.15.0 after checking `GateDefinitions` ourselves), and nine **record gates** (`stage_*`, `life_support_online`, `food_secure`, `first_research`, `first_export`, `first_outpost`) written with the plain UUID `open` because they have no `requires`. NeroColonies never *requires* a gate to be open, not even its own. Controlled by `gateWritesEnabled` | `common/.../block/ColonyBeaconBlock.java`, `common/.../block/OutpostBeaconBlock.java`, `common/.../progression/ColonyGates.java`, `common/.../colony/ColonyTicker.java`, `ColonyProgress.java`, `Research.java`, `ExportBuffer.java` |
| `link.NeroLinkRegistry`, `link.LinkModuleInfo`, `link.LinkSnapshotProvider`, `link.LinkActionHandler`, `link.LinkActionResult`, `link.LinkEvent`, `link.LinkAlert`, `link.LinkAlerts` | The whole companion-app surface (schema version 2): eleven per-player snapshot sections, four actions, eleven member-scoped events plus one broadcast, and five rate-limited alerts through Core's per-player alert store. Registered **last** in common init, wholly inside a `try/catch`, and only when `linkModuleEnabled` is on. NeroColonies ships no server of its own — a separate bridge mod reads Core's registry | `common/.../link/ColonyLinkModule.java`, `ColonyLinkSnapshots.java`, `ColonyLinkSections.java`, `ColonyLinkActions.java`, `ColonyLinkEvents.java`, `ColonyLinkAccess.java` |
| `map.MapLayerProvider`, `map.MapLayerRegistry`, `map.MapLayerSink`, `map.MapLayerInfo`, `map.MapMarker`, `map.MapArea`, `map.MapAreaStyle`, `map.MapLabel`, `map.MapLine`, `map.MapFlow`, `map.MapCard`, `map.MapAlert`, `map.MapAlerts`, `map.MapScope`, `map.MapViewer`, `map.MapBounds` | Map layers for any map mod that reads Core's registry: colony borders with a beacon card (the link module's `summary` section for that colony), buildings, outposts and (Core 1.27.0, NeroColonies 1.1.0) laid paths as idle lines, all scoped to the viewer's own and member colonies; plus a located enemy alert at the beacon for the players the `enemy` link alert goes to. Registered with a `try/catch`; NeroColonies depends on no map mod | `common/.../map/ColonyMapLayers.java`, `ColonyMapAccess.java`, `ColonyMapSource.java`, `PathLines.java`, `ColonyMapAlerts.java`; `common/.../colony/ColonyDefence.java` |
| `event.ThresholdEvents` | Publishing colony food, oxygen, morale, structure-count, stage, population, research and export-sale threshold crossings on Core's shared event bus through the sourced `fire("nerocolonies", crossing)` (Core 1.15.0), scoped to a **colony id** and never to a player. Controlled by `thresholdEventsEnabled` | `common/.../colony/ColonyTicker.java`, `common/.../colony/ColonyProgress.java`, `common/.../colony/ColonyCrossings.java` |
| `event.CoreEvents.onProgression`, `progression.GateEvents.GateChange`, `progression.GateScope` | Listening for the two hook gates (`nerocolonies:hook/supply_drop`, `hook/morale_boost`) a quest pack's `mod_hook` reward opens for a player, applying the effect to that player's own colony and closing the gate again to re-arm it. The change's target UUID is used only to find the colony and is never logged | `common/.../progression/QuestHooks.java` |
| `data.PlayerDataErasure` | Registering NeroColonies' eraser so one POPIA/GDPR request purges a player across every Nero mod: the owner slot, every Ally, Chief and Enemy listing, and the access log. Registered early, ahead of the stores it purges | `common/.../data/NeroColoniesData.java` |
| `worldgen.SpaceTags` | `SpaceTags.isSpace(level)` as the **advisory** signal that a dimension needs life support, used only when no planet mod is installed to answer authoritatively | `common/.../compat/CompatRegistry.java` |
| `client.notify.NeroNotifications` | `NeroNotifications.reserve(..., Corner.TOP_LEFT, ...)` keeps the colony needs panel's place in Core's shared HUD notification stack, so other mods' cards stack below it (since 1.0.2, Core 1.28.0). Client only; the reserved height is the panel's drawn bottom edge, 0 while it is hidden | `common/.../client/ClientNeedsHud.java`, called from each loader's client setup |

## Things NeroColonies deliberately does *not* take from Core

- **No claim layer.** Core has none, so the claim, role (Owner, Chief, Ally, Enemy) and
  operator-override model is NeroColonies' own.
- **No shared creative tab.** NeroColonies has its own **NeroColonies** tab
  (`registry/NeroColoniesCreativeTab`) and adds nothing to Core's shared **Neroland** tab.
  `registry.CoreCreativeTab` is deliberately unused.
- **No HTTP or outbound networking.** Core ships none and neither does this mod; a companion app is
  served by a separate bridge mod.

## See also

- [`wiki/Config.md`](wiki/Config.md) — the config schema built on Core's framework
- [`wiki/Data-Storage.md`](wiki/Data-Storage.md) — the erasure hook in practice
- [`wiki/Exports-and-Outposts.md`](wiki/Exports-and-Outposts.md) — the currency API in practice
- [`wiki/Life-Support.md`](wiki/Life-Support.md) — Core's gas system and the space dimension tag
- [`PRIVACY.md`](PRIVACY.md)
