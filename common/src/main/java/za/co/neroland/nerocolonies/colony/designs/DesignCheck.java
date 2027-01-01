package za.co.neroland.nerocolonies.colony.designs;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.plan.Plan;
import za.co.neroland.nerolandcore.plan.PlanBlocks;
import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Construction;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.BlockStateText;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;

/** Checks a drawing against this server's blocks, trades and settings (since 1.16.0). */
public final class DesignCheck {

    /** Blocks no design may hold, for example storage blocks that keep their contents. */
    public static final TagKey<Block> NEVER = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "never_in_designs"));

    /** Blocks a trade works at that its profession file does not name, because only one building has them. */
    private static final Set<Identifier> SPECIAL = Set.of(own("research_station"), own("planning_table"),
            own("gratitude_cache"), own("trade_dock"));

    private DesignCheck() {
    }

    private static Identifier own(String path) {
        return Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, path);
    }

    /** Whether a block may be part of a design. */
    public static boolean allowed(BlockState state) {
        return !state.is(NEVER) && PlanBlocks.copies(state);
    }

    /** The widest a design may be. */
    public static int largest() {
        return Math.min(NeroColoniesConfig.DESIGN_MAX_SIZE.get(), NeroColoniesConfig.MAX_BLUEPRINT_FOOTPRINT.get());
    }

    /** The tallest a design may be. */
    public static int highest() {
        return Math.min(NeroColoniesConfig.DESIGN_MAX_SIZE.get(), NeroColoniesConfig.MAX_BLUEPRINT_HEIGHT.get());
    }

    /** The trades a workplace can be designed for, by name. */
    public static List<Identifier> trades(MinecraftServer server) {
        Map<Identifier, Blueprint> pack = ColonyDefinitions.packBlueprints(server);
        return ColonyDefinitions.professionsForServer(server).keySet().stream()
                .filter(trade -> DesignBlueprints.template(pack, trade) != null)
                .sorted(java.util.Comparator.comparing(Identifier::getPath)).toList();
    }

    /** The stations a trade can work at; a workplace for it needs one of them. Empty when it needs none. */
    public static Set<Identifier> stations(MinecraftServer server, Identifier trade) {
        ProfessionDefinition profession = ColonyDefinitions.professionsForServer(server).get(trade);
        if (profession != null && !profession.stations().isEmpty()) {
            return new HashSet<>(profession.stations());
        }
        Blueprint template = DesignBlueprints.template(ColonyDefinitions.packBlueprints(server), trade);
        Set<Identifier> special = new HashSet<>();
        if (template != null) {
            for (String text : template.palette().values()) {
                Identifier id = text.equals(Blueprint.CLEAR) ? null : BlockStateText.blockId(text);
                if (id != null && SPECIAL.contains(id)) {
                    special.add(id);
                }
            }
        }
        return special;
    }

    /**
     * What keeps {@code plan} from being a level of a design, with a number for each sentence.
     *
     * @param before the level below it, which {@link DesignLevels} has fitted it onto; null for level I
     */
    public static Map<DesignProblem, Integer> check(MinecraftServer server, Plan plan, @Nullable Plan before,
            Design.Purpose purpose, @Nullable Identifier trade) {
        Map<DesignProblem, Integer> problems = new EnumMap<>(DesignProblem.class);
        int missing = PlanBlocks.missing(plan).size();
        if (missing > 0) {
            problems.put(DesignProblem.MISSING_BLOCKS, missing);
        }
        int forbidden = 0;
        List<@Nullable BlockState> states = PlanBlocks.states(plan);
        for (BlockState state : states) {
            if (state == null || !allowed(state)) {
                forbidden++;
            }
        }
        for (Plan.Cell cell : plan.cells()) { // a door or a bed that is cut in half by the edge
            BlockState state = states.get(cell.block());
            for (PlanBlocks.Part part : state == null ? List.<PlanBlocks.Part>of() : PlanBlocks.parts(state)) {
                if (!inside(plan, cell, part.offset())) {
                    forbidden++;
                }
            }
        }
        if (forbidden > missing) {
            problems.put(DesignProblem.FORBIDDEN_BLOCKS, forbidden - missing);
        }
        if (plan.sizeX() > largest() || plan.sizeZ() > largest() || plan.sizeY() > highest()) {
            problems.put(before == null ? DesignProblem.TOO_LARGE : DesignProblem.LEVEL_TOO_LARGE, largest());
        }
        if (!problems.isEmpty()) {
            return problems;
        }
        Set<Identifier> stations = purpose == Design.Purpose.WORK && trade != null ? stations(server, trade)
                : Set.of();
        problems.putAll(DesignRules.check(grid(server, plan, states, stations), purpose, !stations.isEmpty()));
        if (before != null) {
            int moved = moved(before, plan, states);
            if (moved > 0) {
                problems.put(DesignProblem.LEVEL_KEEPS, moved);
            }
            if (same(before, plan)) {
                problems.put(DesignProblem.LEVEL_SAME, 0);
            }
        }
        return problems;
    }

    private static boolean inside(Plan plan, Plan.Cell cell, BlockPos offset) {
        int x = cell.x() + offset.getX();
        int y = cell.y() + offset.getY();
        int z = cell.z() + offset.getZ();
        return x >= 0 && y >= 0 && z >= 0 && x < plan.sizeX() && y < plan.sizeY() && z < plan.sizeZ();
    }

    /** The drawing as {@link DesignRules} sees it. */
    private static DesignRules.Grid grid(MinecraftServer server, Plan plan, List<@Nullable BlockState> states,
            Set<Identifier> stations) {
        int width = plan.sizeX();
        int height = plan.sizeY();
        int depth = plan.sizeZ();
        int[] cells = new int[width * height * depth];
        int[] light = new int[cells.length];
        Set<Identifier> homes = ColonyDefinitions.housingByBlock(server).keySet();
        Map<BlockState, Integer> known = new HashMap<>();
        for (Plan.Cell cell : plan.cells()) {
            BlockState drawn = states.get(cell.block());
            if (drawn == null) {
                continue;
            }
            List<PlanBlocks.Part> parts = PlanBlocks.parts(drawn);
            for (int i = 0; i < parts.size(); i++) {
                PlanBlocks.Part part = parts.get(i);
                int x = cell.x() + part.offset().getX();
                int y = cell.y() + part.offset().getY();
                int z = cell.z() + part.offset().getZ();
                int index = (y * depth + z) * width + x;
                int flags = known.computeIfAbsent(part.state(), state -> flags(state, homes, stations));
                if (i > 0) {
                    flags &= ~(DesignRules.BED | DesignRules.STATION);
                }
                cells[index] |= flags;
                light[index] = Math.max(light[index], part.state().getLightEmission());
            }
        }
        return new DesignRules.Grid(width, height, depth, cells, light);
    }

    private static int flags(BlockState state, Set<Identifier> homes, Set<Identifier> stations) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        VoxelShape shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        double top = shape.isEmpty() ? 0.0D : shape.max(net.minecraft.core.Direction.Axis.Y);
        int flags = DesignRules.BUILT;
        if (state.getBlock() instanceof DoorBlock door && door.type().canOpenByHand()) {
            flags |= DesignRules.DOOR;
        } else if (top > 0.25D) {
            flags |= DesignRules.SOLID | (top <= 1.0D ? DesignRules.STAND : 0);
        }
        if (state.canOcclude() && Block.isShapeFullBlock(shape)) {
            flags |= DesignRules.OPAQUE;
        }
        if (state.getBlock() instanceof FallingBlock) {
            flags |= DesignRules.FALLS;
        }
        if (state.getBlock() instanceof BedBlock || homes.contains(id)) {
            flags |= DesignRules.BED;
        }
        if (stations.contains(id)) {
            flags |= DesignRules.STATION;
        }
        return flags;
    }

    /** How many beds, doors, chests and stations of the level below are not where they were: nobody moves those. */
    private static int moved(Plan before, Plan next, List<@Nullable BlockState> states) {
        Map<BlockPos, BlockState> now = new HashMap<>();
        for (Plan.Cell cell : next.cells()) {
            BlockState state = states.get(cell.block());
            if (state != null) {
                now.put(new BlockPos(cell.x(), cell.y(), cell.z()), state);
            }
        }
        int dx = (next.sizeX() - before.sizeX()) / 2;
        int dz = next.sizeZ() - before.sizeZ();
        List<@Nullable BlockState> old = PlanBlocks.states(before);
        int moved = 0;
        for (Plan.Cell cell : before.cells()) {
            BlockState state = old.get(cell.block());
            if (state == null || !Construction.staysInUpgrades(state)) {
                continue;
            }
            BlockState there = now.get(new BlockPos(cell.x() + dx, cell.y(), cell.z() + dz));
            if (there == null || !PlanBlocks.stands(state, there)) {
                moved++;
            }
        }
        return moved;
    }

    private static boolean same(Plan before, Plan next) {
        return before.sizeX() == next.sizeX() && before.sizeZ() == next.sizeZ()
                && texts(before).equals(texts(next));
    }

    private static List<String> texts(Plan plan) {
        List<String> out = new ArrayList<>(plan.cells().size());
        for (Plan.Cell cell : plan.cells()) {
            out.add(cell.x() + "," + cell.y() + "," + cell.z() + "=" + plan.blocks().get(cell.block()));
        }
        return out;
    }
}
