package za.co.neroland.nerocolonies.colony.tour;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyBuildings;
import za.co.neroland.nerocolonies.colony.ColonyConstruction;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyNeeds;
import za.co.neroland.nerocolonies.colony.ColonyProgress;
import za.co.neroland.nerocolonies.colony.ColonyRepairs;
import za.co.neroland.nerocolonies.colony.Construction;
import za.co.neroland.nerocolonies.colony.Population;
import za.co.neroland.nerocolonies.colony.duty.Duties;
import za.co.neroland.nerocolonies.colony.duty.Duty;
import za.co.neroland.nerocolonies.colony.machines.MachineRules;
import za.co.neroland.nerocolonies.colony.machines.MachineTags;
import za.co.neroland.nerocolonies.colony.machines.MachineView;
import za.co.neroland.nerocolonies.colony.machines.TaggedMachine;
import za.co.neroland.nerocolonies.colony.orders.ColonyOrders;
import za.co.neroland.nerocolonies.colony.streets.ColonyStreets;
import za.co.neroland.nerocolonies.colony.walls.Alarm;
import za.co.neroland.nerocolonies.colony.walls.ColonyWalls;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.content.TourDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.ai.profession.WorkLedger;

/**
 * What there is to see in a colony, and what can be said about it (since 2.0.0). Reads what the colony knows
 * anyway and changes nothing; it never loads a chunk.
 */
public final class TourPlaces {

    private static final String KEY = "tour.nerocolonies.";
    private static final String NO_NAME = KEY + "something";

    /** The most lines about work and about trouble one stop has. */
    public static final int MAX_WORK = 4;
    public static final int MAX_TROUBLE = 4;

    /** Places that are no building. Their lines are in the tour files under {@code nerocolonies:place/<name>}. */
    public enum Spot {
        BEACON, SITE, ORDERS, TRAM, GATE, BELL;

        String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * One place.
     *
     * @param look     the middle of what is shown
     * @param stand    where guide and guest stand
     * @param top      how high it is, for the pin
     * @param reach    how far from its middle it still is "here"
     * @param building the building it is, or null
     */
    public record Place(TourRules.Site site, Words name, String line, BlockPos look, BlockPos stand, double top,
            int reach, Spot spot, @Nullable ColonyBuildings.Placed building) {
    }

    private TourPlaces() {
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, path);
    }

    /** Where every tour starts. */
    public static Place beacon(ServerLevel level, Colony colony) {
        BlockPos at = colony.beaconPos();
        return spot(level, colony, Spot.BEACON, at, beside(level, at), 1.0D, 3, 100, false);
    }

    /** Every place of a colony but the beacon. */
    public static List<Place> all(ServerLevel level, Colony colony, boolean member) {
        List<Place> out = new ArrayList<>();
        MinecraftServer server = level.getServer();
        UUID id = colony.colonyId();
        for (ColonyBuildings.Placed placed : ColonyBuildings.placed(level, colony)) {
            if (level.isLoaded(placed.centre())) {
                out.add(building(level, colony, placed, member));
            }
        }
        ColonyConstruction.Plan plan = ColonyConstruction.get(server).peek(id);
        if (plan != null) {
            for (ColonyConstruction.Plan.Build build : plan.builds()) {
                Blueprint blueprint = build.active() == null ? null
                        : ColonyDefinitions.blueprint(build.active()).orElse(null);
                if (blueprint != null && build.origin() != null && level.isLoaded(build.origin())) {
                    out.add(site(level, colony, build, blueprint, member));
                }
            }
        }
        ColonyOrders.Account orders = ColonyOrders.get(server).peek(id);
        if (orders != null) {
            GlobalPos counter = orders.counterPlaces().stream()
                    .filter(at -> at.dimension().equals(level.dimension()) && level.isLoaded(at.pos())).findFirst()
                    .orElse(null);
            if (counter != null) {
                out.add(spot(level, colony, Spot.ORDERS, counter.pos(), beside(level, counter.pos()), 1.2D, 3, 50, false));
            }
        }
        ColonyStreets.Account streets = ColonyStreets.get(server).peek(id);
        if (streets != null) {
            nearest(level, colony, streets.stops().stream().map(BlockPos::of).toList()).ifPresent(at ->
                    out.add(spot(level, colony, Spot.TRAM, at, beside(level, at), 2.5D, 4, 50, false)));
        }
        ColonyWalls.Account walls = ColonyWalls.get(server).peek(id);
        if (walls != null) {
            nearest(level, colony, walls.gatePlaces()).ifPresent(at ->
                    out.add(spot(level, colony, Spot.GATE, at, at, 4.5D, 5, 55, false)));
            nearest(level, colony, walls.bells()).ifPresent(at ->
                    out.add(spot(level, colony, Spot.BELL, at, beside(level, at), 1.2D, 3, 45, false)));
        }
        return out;
    }

    private static java.util.Optional<BlockPos> nearest(ServerLevel level, Colony colony, List<BlockPos> places) {
        return places.stream().filter(level::isLoaded)
                .min(Comparator.comparingDouble(at -> at.distSqr(colony.beaconPos())));
    }

    private static Place spot(ServerLevel level, Colony colony, Spot spot, BlockPos look, BlockPos stand, double top,
            int reach, int weight, boolean attention) {
        Identifier id = id("place/" + spot.id());
        String line = ColonyDefinitions.tourLines().line(id, List.of(), List.of());
        return new Place(new TourRules.Site(id.toString(), NeroColoniesCommon.MOD_ID,
                spot == Spot.GATE || spot == Spot.BELL ? List.of(id("guard").toString()) : List.of(), 1, look.getX(),
                look.getZ(), attention, weight), Words.of(KEY + "place." + spot.id()),
                line == null ? KEY + "line.place." + spot.id() : line, look, stand, top, reach, spot, null);
    }

    /** A dry spot next to a block, or the block above it. */
    private static BlockPos beside(ServerLevel level, BlockPos at) {
        for (int out = 2; out > 0; out--) {
            for (Direction side : new Direction[] {Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.NORTH}) {
                for (int dy : new int[] {0, -1, 1}) {
                    BlockPos feet = at.relative(side, out).offset(0, dy, 0);
                    if (level.isLoaded(feet) && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                            && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
                            && level.getFluidState(feet).isEmpty()
                            && level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)) {
                        return feet;
                    }
                }
            }
        }
        return at.above();
    }

    // --- buildings ------------------------------------------------------------------

    private static Place building(ServerLevel level, Colony colony, ColonyBuildings.Placed placed, boolean member) {
        Blueprint blueprint = placed.blueprint();
        Identifier id = placed.kind();
        List<Identifier> trades = blueprint.unlocks();
        List<String> roles = blueprint.roles();
        String line = ColonyDefinitions.tourLines().line(id, trades, roles);
        if (line == null) {
            line = KEY + "line." + (trades.isEmpty() ? blueprint.capacity().housing() > 0 ? "home" : "other" : "work");
        }
        // The next level of a building has the same name; the level is said beside it.
        int weight = (trades.isEmpty() ? 0 : 40) + Math.min(3, roles.size()) * 8 + (blueprint.capacity().housing() > 0 ? 6 : 0)
                + (NeroColoniesCommon.MOD_ID.equals(id.getNamespace()) ? 0 : 10);
        int width = blueprint.width(placed.structure().rotation());
        int depth = blueprint.depth(placed.structure().rotation());
        BlockPos stand = placed.access() != null ? placed.access() : placed.centre();
        boolean attention = member && !trouble(level, colony, placed).isEmpty();
        return new Place(new TourRules.Site(TourDefinition.family(id).toString(), placed.structure().blueprint()
                .getNamespace(), trades.stream().map(Identifier::toString).toList(), blueprint.level(),
                placed.centre().getX(), placed.centre().getZ(), attention, weight), Words.of(blueprint.nameKey()),
                line, placed.centre(), stand, blueprint.height() + 0.5D, Math.max(width, depth) / 2 + 4, Spot.SITE,
                placed);
    }

    private static Place site(ServerLevel level, Colony colony, ColonyConstruction.Plan.Build build,
            Blueprint blueprint, boolean member) {
        int width = blueprint.width(build.rotation());
        int depth = blueprint.depth(build.rotation());
        BlockPos centre = build.origin().offset(width / 2, 0, depth / 2);
        BlockPos stand = Construction.accessSpot(level, colony, build.origin(), blueprint, build.rotation());
        boolean attention = member && !Construction.remainingMaterials(blueprint, build.cursor(), build.total())
                .isEmpty() && !build.supplied();
        Place spot = spot(level, colony, Spot.SITE, centre, stand == null ? centre : stand, blueprint.height() + 0.5D,
                Math.max(width, depth) / 2 + 4, 60, attention);
        TourRules.Site site = spot.site();
        return new Place(new TourRules.Site(site.kind(), site.mod(), List.of(id("builder").toString()), 1, site.x(),
                site.z(), attention, site.weight()),
                Words.of(KEY + "place.site", Words.name(blueprint.nameKey())), spot.line(), centre, spot.stand(),
                spot.top(), spot.reach(), Spot.SITE, null);
    }

    // --- who works there ------------------------------------------------------------

    /** Who works at a place, one line for each trade. */
    public static List<Words> work(ServerLevel level, Colony colony, Place place) {
        List<Words> out = new ArrayList<>();
        if (place.spot() == Spot.BEACON) {
            MinecraftServer server = level.getServer();
            int people = Population.colonistsOf(level, colony).size();
            out.add(Words.of(KEY + "work.people", people));
            out.add(Words.of(KEY + "work.stage", Words.name("stage.nerocolonies."
                    + ColonyProgress.stage(server, colony).name().toLowerCase(java.util.Locale.ROOT))));
            out.add(Words.of(KEY + "work.morale", (int) Math.round(colony.morale())));
            return out;
        }
        Map<String, List<ColonistEntity>> trades = new TreeMap<>();
        for (ColonistEntity neran : Population.colonistsOf(level, colony)) {
            Identifier trade = neran.professionId();
            if (trade == null || neran.isChildNeran()) {
                continue;
            }
            boolean here = place.building() != null ? worksIn(level, colony, neran, trade, place.building())
                    : place.site().trades().contains(trade.toString());
            if (here) {
                trades.computeIfAbsent(trade.toString(), key -> new ArrayList<>()).add(neran);
            }
        }
        trades.forEach((id, nerans) -> {
            ProfessionDefinition trade = ColonyDefinitions.profession(Identifier.parse(id)).orElse(null);
            WorkLedger.Task task = nerans.stream().filter(neran -> !Tours.guiding(neran)).map(ColonistEntity::task)
                    .filter(one -> one != WorkLedger.Task.IDLE).findFirst().orElse(WorkLedger.Task.IDLE);
            String name = Words.name(trade == null ? id : trade.nameKey());
            if (task == WorkLedger.Task.IDLE) {
                out.add(Words.of(KEY + "work.trade", nerans.size(), name));
            } else {
                out.add(Words.of(KEY + "work.busy", nerans.size(), name, Words.name(task.key())));
            }
        });
        if (place.building() != null && place.building().blueprint().capacity().housing() > 0) {
            out.add(Words.of(KEY + "work.beds", place.building().blueprint().capacity().housing()));
        }
        return out.size() > MAX_WORK ? out.subList(0, MAX_WORK) : out;
    }

    /** Whether a Neran works in a building: the nearest one for its trade to its workplace, or else to itself. */
    private static boolean worksIn(ServerLevel level, Colony colony, ColonistEntity neran, Identifier trade,
            ColonyBuildings.Placed placed) {
        if (!placed.blueprint().unlocks().contains(trade)) {
            return false;
        }
        BlockPos from = neran.jobStationPos() != null ? neran.jobStationPos() : neran.blockPosition();
        return ColonyBuildings.unlocking(level, colony, trade).stream()
                .min(Comparator.comparingDouble(one -> one.centre().distSqr(from)))
                .map(one -> one.structure().origin().equals(placed.structure().origin())).orElse(false);
    }

    // --- what needs attention -------------------------------------------------------

    /** What is wrong at a place. Only ever asked for a member of the colony. */
    public static List<Words> trouble(ServerLevel level, Colony colony, Place place) {
        List<Words> out;
        if (place.building() != null) {
            out = trouble(level, colony, place.building());
        } else if (place.spot() == Spot.BEACON) {
            out = colonyTrouble(level, colony);
        } else if (place.spot() == Spot.SITE) {
            out = new ArrayList<>();
            needs(level, colony, out, java.util.Set.of(ColonyNeeds.Reason.CONSTRUCTION, ColonyNeeds.Reason.STARTER));
        } else {
            out = new ArrayList<>();
        }
        return out.size() > MAX_TROUBLE ? out.subList(0, MAX_TROUBLE) : out;
    }

    private static List<Words> colonyTrouble(ServerLevel level, Colony colony) {
        List<Words> out = new ArrayList<>();
        if (Alarm.ringing(colony.colonyId())) {
            out.add(Words.of(KEY + "trouble.alarm"));
        }
        if (colony.morale() < NeroColoniesConfig.MORALE_WORK_STOP_THRESHOLD.get()) {
            out.add(Words.of(KEY + "trouble.morale"));
        }
        if (!ColonyLife.isSandbox(level.getServer(), colony.colonyId())) {
            needs(level, colony, out, java.util.Set.of(ColonyNeeds.Reason.STORAGE, ColonyNeeds.Reason.FOOD,
                    ColonyNeeds.Reason.TOOLS, ColonyNeeds.Reason.REPAIR));
        }
        return out;
    }

    private static void needs(ServerLevel level, Colony colony, List<Words> out,
            java.util.Set<ColonyNeeds.Reason> reasons) {
        for (ColonyNeeds.Need need : ColonyNeeds.derive(level, colony)) {
            if (reasons.contains(need.reason()) && need.missing() > 0 && out.size() < MAX_TROUBLE) {
                out.add(Words.of(KEY + "trouble.needs", need.missing(), need.nameKey().startsWith("need.")
                        || !need.label().startsWith("#") ? Words.name(need.nameKey()) : need.label()));
            }
        }
    }

    private static List<Words> trouble(ServerLevel level, Colony colony, ColonyBuildings.Placed placed) {
        List<Words> out = new ArrayList<>();
        Blueprint blueprint = placed.blueprint();
        for (Map.Entry<Duty, Duties.Post> entry : Duties.posts(level, colony).entrySet()) {
            Duties.Outcome last = Duties.last(colony.colonyId(), entry.getKey());
            if (last != null && !last.lacks().isEmpty()
                    && entry.getValue().placed().structure().origin().equals(placed.structure().origin())) {
                out.add(Words.of("job.nerocolonies.state." + last.state()));
            }
        }
        if (!blueprint.unlocks().isEmpty()) {
            List<ColonistEntity> nerans = Population.colonistsOf(level, colony);
            boolean anybody = nerans.stream().anyMatch(neran -> neran.professionId() != null
                    && worksIn(level, colony, neran, neran.professionId(), placed));
            if (!anybody) {
                ProfessionDefinition trade = ColonyDefinitions.profession(blueprint.unlocks().get(0)).orElse(null);
                out.add(Words.of(KEY + "trouble.nobody", Words.name(trade == null ? NO_NAME
                        : trade.nameKey())));
            }
        }
        int width = blueprint.width(placed.structure().rotation());
        int depth = blueprint.depth(placed.structure().rotation());
        BlockPos from = placed.structure().origin();
        int machines = 0;
        for (TaggedMachine machine : MachineTags.get(level.getServer()).of(colony.colonyId())) {
            BlockPos at = machine.pos();
            if (at.getX() < from.getX() - 1 || at.getX() > from.getX() + width || at.getZ() < from.getZ() - 1
                    || at.getZ() > from.getZ() + depth || machines >= 2) {
                continue;
            }
            MachineRules.Status status = MachineView.read(level, colony, machine).status();
            if (status == MachineRules.Status.WAITING || status == MachineRules.Status.STORAGE_FULL
                    || status == MachineRules.Status.NOT_SET_UP) {
                BlockEntity entity = level.getBlockEntity(at);
                machines++;
                out.add(Words.of(KEY + "trouble.machine_" + status.key(), Words.name(entity == null
                        ? NO_NAME : entity.getBlockState().getBlock().getDescriptionId())));
            }
        }
        int broken = ColonyRepairs.queuedAt(colony.colonyId(), from);
        if (broken > 0) {
            out.add(Words.of(KEY + "trouble.repairs", broken));
        }
        return out;
    }
}
