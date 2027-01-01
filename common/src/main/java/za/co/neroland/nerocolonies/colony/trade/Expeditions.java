package za.co.neroland.nerocolonies.colony.trade;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyCrossings;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.FoodSupply;
import za.co.neroland.nerocolonies.colony.Population;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.colony.duty.RelicDuty;
import za.co.neroland.nerocolonies.progression.ColonyGates;

/**
 * Sends Nerans out with food and a tool and brings them home (since 1.10.0). They always come back, on time and
 * all of them; only what they find is up to chance.
 */
public final class Expeditions {

    private Expeditions() {
    }

    /** How many of a colony's Nerans are away. */
    public static int away(MinecraftServer server, UUID colonyId) {
        ColonyTrade.Account account = ColonyTrade.get(server).peek(colonyId);
        return account == null ? 0 : account.away();
    }

    /** The entities the Nerans who are away were before they left (since 2.0.0). */
    public static java.util.Set<UUID> awayIds(MinecraftServer server, UUID colonyId) {
        ColonyTrade.Account account = ColonyTrade.get(server).peek(colonyId);
        java.util.Set<UUID> out = new java.util.HashSet<>();
        if (account != null) {
            account.expeditions.forEach(trip -> trip.party().forEach(one -> one.before().ifPresent(out::add)));
        }
        return out;
    }

    /** Grown-ups who can go: no children and no Guards. The least practised go first, founders last. */
    private static List<ColonistEntity> candidates(ServerLevel level, Colony colony) {
        List<ColonistEntity> out = new ArrayList<>(Population.colonistsOf(level, colony));
        out.removeIf(neran -> neran.isChildNeran() || neran.isGuard());
        out.sort(Comparator.comparing(ColonistEntity::isFounder)
                .thenComparing(neran -> neran.professionId() != null)
                .thenComparingInt(ColonistEntity::professionXp)
                .thenComparing(ColonistEntity::getStringUUID));
        return out;
    }

    /** The largest party that could leave this dock now, or 0. */
    public static int largestParty(ServerLevel level, Colony colony, ColonyTrade.Account account) {
        return account.dock == null ? 0 : largestParty(level, colony, account.dock.level());
    }

    /** The largest party a building of this level could send now, or 0. */
    public static int largestParty(ServerLevel level, Colony colony, int buildingLevel) {
        long adults = Population.colonistsOf(level, colony).stream().filter(neran -> !neran.isChildNeran()).count();
        return ExpeditionRules.largestParty(buildingLevel, (int) adults, candidates(level, colony).size());
    }

    /**
     * Sends a party out. Food and the tool leave storage only when everything is there.
     *
     * @return the message key of what happened
     */
    static String send(ServerLevel level, ColonyTrade store, ColonyTrade.Account account, Colony colony,
            ExpeditionKind kind, int size) {
        if (!ExpeditionKind.dockKinds().contains(kind)) {
            return TradeDesk.NO_DOCK;
        }
        return account.dock == null && NeroColoniesConfig.EXPEDITIONS.get() ? TradeDesk.NO_DOCK
                : send(level, store, account, colony, kind, size, account.dock == null ? 0 : account.dock.level());
    }

    /** As above, from a building of {@code buildingLevel} instead of the dock (since 2.0.0). */
    public static String send(ServerLevel level, ColonyTrade store, ColonyTrade.Account account, Colony colony,
            ExpeditionKind kind, int size, int buildingLevel) {
        MinecraftServer server = level.getServer();
        if (!NeroColoniesConfig.EXPEDITIONS.get() || ColonyLife.isSandbox(server, colony.colonyId())) {
            return TradeDesk.EXPEDITIONS_OFF;
        }
        if (!account.expeditions.isEmpty()) {
            return TradeDesk.ONE_AT_A_TIME;
        }
        int largest = largestParty(level, colony, buildingLevel);
        if (largest == 0) {
            return TradeDesk.TOO_FEW;
        }
        int party = Math.max(ExpeditionRules.MIN_PARTY, Math.min(largest, size));
        int food = party * kind.foodPerNeran();
        if (FoodSupply.storedFood(server, colony.colonyId()) < food) {
            return TradeDesk.NO_FOOD;
        }
        ItemStack tool = ColonyStorage.take(server, colony.colonyId(), toolTarget(kind), 1);
        if (tool.isEmpty()) {
            return TradeDesk.NO_TOOL;
        }
        packFood(server, colony, food);
        List<Expedition.Traveller> travellers = new ArrayList<>();
        for (ColonistEntity neran : candidates(level, colony).subList(0, party)) {
            travellers.add(new Expedition.Traveller(Optional.ofNullable(neran.professionId()), neran.professionXp(),
                    neran.isFounder(), neran.arrivedAt(), neran.nameToKeep(), Optional.of(neran.getUUID())));
            neran.returnInventoryToStorage();
            neran.discard();
        }
        Population.invalidate(colony.colonyId());
        long now = ColonyTrade.now(server);
        account.expeditions.add(new Expedition(store.nextId(), kind, travellers, List.of(tool), now,
                now + ExpeditionRules.length(kind, NeroColoniesConfig.EXPEDITION_LENGTH_PERCENT.get())));
        store.setDirty();
        return TradeDesk.SENT;
    }

    public static ItemTarget toolTarget(ExpeditionKind kind) {
        Optional<Identifier> id = Optional.ofNullable(Identifier.tryParse(kind.tool()));
        return kind.toolIsTag() ? new ItemTarget(Optional.empty(), id, 1) : new ItemTarget(id, Optional.empty(), 1);
    }

    private static void packFood(MinecraftServer server, Colony colony, int items) {
        int left = items;
        for (ItemStack stack : ColonyStorage.stacks(server, colony.colonyId())) {
            // Taken by kind, so linked crates count as well as the colony's own storage.
            while (left > 0 && FoodSupply.isFood(stack)) {
                int got = ColonyStorage.take(server, colony.colonyId(), TradeCycle.target(TradeCycle.id(stack)), left)
                        .getCount();
                if (got == 0) {
                    break;
                }
                left -= got;
            }
            if (left <= 0) {
                return;
            }
        }
    }

    /** Brings home whoever is due. */
    static void tick(ServerLevel level, ColonyTrade store, ColonyTrade.Account account, Colony colony) {
        if (account.expeditions.isEmpty() || !level.dimension().equals(colony.dimension())) {
            return;
        }
        long now = ColonyTrade.now(level.getServer());
        for (Expedition trip : account.expeditions()) {
            if (now >= trip.returns()) {
                home(level, store, account, colony, trip, now);
            }
        }
    }

    private static void home(ServerLevel level, ColonyTrade store, ColonyTrade.Account account, Colony colony,
            Expedition trip, long now) {
        BlockPos near = account.dock == null ? null : account.dock.pos().relative(account.dock.facing(), 2);
        if (trip.kind() == ExpeditionKind.RELICS) {
            near = RelicDuty.door(level, colony, near);
        }
        List<Expedition.Traveller> waiting = new ArrayList<>();
        // Off the list first: the roster counts everybody on it as away.
        int index = account.expeditions.indexOf(trip);
        account.expeditions.remove(index);
        for (Expedition.Traveller traveller : trip.party()) {
            Expedition.Traveller wiser = new Expedition.Traveller(traveller.profession(),
                    traveller.xp() + (traveller.profession().isPresent() ? ExpeditionRules.XP : 0),
                    traveller.founder(), traveller.arrivedAt(), traveller.name(), traveller.before());
            if (!Population.comeHome(level, colony, wiser, near)) {
                waiting.add(traveller);
            }
        }
        store.setDirty();
        boolean first = !trip.tool().isEmpty();
        if (!waiting.isEmpty()) {
            // Nowhere to stand for some: they wait outside, and the goods have come in already.
            account.expeditions.add(index, new Expedition(trip.id(), trip.kind(), waiting, List.of(),
                    trip.departed(), trip.returns()));
        }
        if (!first) {
            return;
        }
        List<ItemStack> goods = new ArrayList<>();
        for (ItemStack tool : trip.tool()) {
            ItemStack worn = tool.copy();
            if (worn.isDamageableItem()) {
                worn.setDamageValue(ExpeditionRules.wear(worn.getDamageValue(), worn.getMaxDamage()));
            }
            goods.add(worn);
        }
        Identifier table = trip.kind() == ExpeditionKind.RELICS ? RelicDuty.table(level, colony)
                : own("expedition/" + trip.kind().id());
        for (int i = 0; i < trip.party().size(); i++) {
            goods.addAll(roll(level, table));
        }
        if (level.getRandom().nextDouble() < ExpeditionRules.rareChance(trip.kind(), trip.party().size())) {
            goods.addAll(roll(level, own("expedition/rare")));
        }
        goods.removeIf(ItemStack::isEmpty);
        account.parcels.add(new Parcel(Optional.empty(), goods, 0L, now));
        account.trips++;
        ColonyCrossings.count(level.getServer(), colony, ColonyCrossings.EXPEDITIONS_HOME, account.trips);
        ColonyGates.recordForOwner(level.getServer(), colony, ColonyGates.FIRST_EXPEDITION);
        za.co.neroland.nerocolonies.link.ColonyLinkEvents.expeditionHome(colony, trip.party().size());
    }

    private static Identifier own(String path) {
        return Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, path);
    }

    private static List<ItemStack> roll(ServerLevel level, Identifier id) {
        //? if >=1.20.5 {
        LootTable table = level.getServer().reloadableRegistries().getLootTable(net.minecraft.resources.ResourceKey
                .create(net.minecraft.core.registries.Registries.LOOT_TABLE, id));
        //?} else {
        /*LootTable table = level.getServer().getLootData().getLootTable(id);
        *///?}
        return table.getRandomItems(new LootParams.Builder(level).create(LootContextParamSets.EMPTY));
    }

    /** The trip that is away, or null. */
    @Nullable
    public static Expedition current(ColonyTrade.Account account) {
        return account.expeditions.isEmpty() ? null : account.expeditions.get(0);
    }
}
