package za.co.neroland.nerocolonies.map;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyConstruction;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPaths;
import za.co.neroland.nerocolonies.colony.ColonyRoles;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.ColonyStorageBlocks;
import za.co.neroland.nerocolonies.colony.Outpost;
import za.co.neroland.nerocolonies.colony.trade.ColonyTrade;
import za.co.neroland.nerocolonies.colony.trade.Load;
import za.co.neroland.nerocolonies.colony.trade.TradeLane;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerolandcore.freight.Freight;
import za.co.neroland.nerolandcore.freight.FreightState;

/**
 * What the map provider reads, behind one seam so tests can seed it without a server. The live implementation reads
 * only state already in memory: the colony, role, life, path and storage stores, the construction record and the loaded
 * blueprint table. It never loads a chunk and never reads a block.
 */
public interface ColonyMapSource extends ColonyMapAccess.Roles {

    /** A finished colony building: its centre and its blueprint's display-name lang key. */
    record Building(BlockPos centre, String nameKey) {
    }

    /** A Storage Crate ({@code crate}) or Colony Depot. */
    record Storage(ResourceKey<Level> dimension, BlockPos pos, boolean crate) {
    }

    /**
     * One trade lane, seen from the colony that sends (1.10.0).
     *
     * @param id      stable within the map: the lane's number, or a load's when its lane is closed
     * @param items   how many items are on their way along it now
     * @param blocked whether it can't run: no Trade Dock or no carrier at one of its ends
     */
    record TradeRun(long id, UUID from, UUID to, int items, boolean blocked) {
    }

    /** Colonies this player owns or is on the access list of (the store's {@code memberOf}). */
    List<Colony> memberColonies(UUID player);

    boolean sandbox(UUID colonyId);

    List<Outpost> outposts();

    List<Building> buildings(Colony colony);

    List<Storage> storage(UUID colonyId);

    /**
     * The path cells this colony has laid, as packed block positions ({@code ColonyPaths}' {@code laid} list, 1.1.0).
     * Never the cells still waiting to be laid.
     */
    List<Long> laidPaths(UUID colonyId);

    /**
     * The trade lanes this colony sends along, and loads still on their way along a closed one (1.10.0). Names the
     * other colony by id only: whether its place may be shown is the layer's question.
     */
    List<TradeRun> tradeRuns(UUID colonyId);

    /** The live source for {@code server}, or {@code null} without one. */
    static ColonyMapSource of(MinecraftServer server) {
        if (server == null) {
            return null;
        }
        return new ColonyMapSource() {
            @Override
            public List<Colony> memberColonies(UUID player) {
                ColonyState state = ColonyState.get(server);
                List<Colony> out = new ArrayList<>();
                for (UUID id : state.memberOf(player)) {
                    Colony colony = state.colony(id);
                    if (colony != null) {
                        out.add(colony);
                    }
                }
                return out;
            }

            @Override
            public boolean isChief(UUID colonyId, UUID player) {
                return ColonyRoles.get(server).isChief(colonyId, player);
            }

            @Override
            public boolean isEnemy(UUID colonyId, UUID player) {
                return ColonyRoles.get(server).isEnemy(colonyId, player);
            }

            @Override
            public boolean sandbox(UUID colonyId) {
                return ColonyLife.isSandbox(server, colonyId);
            }

            @Override
            public List<Outpost> outposts() {
                return new ArrayList<>(ColonyState.get(server).allOutposts());
            }

            @Override
            public List<Building> buildings(Colony colony) {
                // The same centre ColonyBuildings.placed computes, without its access-spot block reads.
                ColonyConstruction.Plan plan = ColonyConstruction.get(server).peek(colony.colonyId());
                if (plan == null) {
                    return List.of();
                }
                Map<Identifier, Blueprint> blueprints = ColonyDefinitions.blueprintsForServer(server);
                List<Building> out = new ArrayList<>();
                for (ColonyConstruction.Structure structure : plan.structures()) {
                    Blueprint blueprint = blueprints.get(structure.blueprint());
                    if (blueprint == null) {
                        continue;
                    }
                    int w = blueprint.width(structure.rotation());
                    int d = blueprint.depth(structure.rotation());
                    out.add(new Building(structure.origin().offset(w / 2, 0, d / 2), blueprint.nameKey()));
                }
                return out;
            }

            @Override
            public List<Storage> storage(UUID colonyId) {
                List<Storage> out = new ArrayList<>();
                for (ColonyStorageBlocks.Box box : ColonyStorageBlocks.get(server).boxes(colonyId)) {
                    out.add(new Storage(box.dimension(), box.pos(), box.crate()));
                }
                return out;
            }

            @Override
            public List<Long> laidPaths(UUID colonyId) {
                ColonyPaths.Network network = ColonyPaths.get(server).peek(colonyId);
                return network == null ? List.of() : List.copyOf(network.laid());
            }

            @Override
            public List<TradeRun> tradeRuns(UUID colonyId) {
                ColonyTrade store = ColonyTrade.get(server);
                ColonyTrade.Account account = store.peek(colonyId);
                List<TradeRun> out = new ArrayList<>();
                Map<Long, TradeRun> moving = new LinkedHashMap<>();
                for (Load load : store.loads()) {
                    if (load.from().equals(colonyId)
                            && Freight.status(server, load.ticket()).state() == FreightState.MOVING) {
                        moving.merge(load.lane(),
                                new TradeRun(load.lane(), colonyId, load.to(), load.items(), false),
                                (x, y) -> new TradeRun(x.id(), colonyId, x.to(), x.items() + y.items(), false));
                    }
                }
                if (account != null) {
                    for (TradeLane lane : account.lanes()) {
                        TradeRun run = moving.remove(lane.id());
                        out.add(new TradeRun(lane.id(), colonyId, lane.to(), run == null ? 0 : run.items(),
                                lane.status() == TradeLane.Status.NO_DOCK
                                        || lane.status() == TradeLane.Status.NO_ROUTE));
                    }
                }
                out.addAll(moving.values()); // loads whose lane was closed after they left
                return out;
            }
        };
    }
}
