package za.co.neroland.nerocolonies.colony.designs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.plan.Plan;
import za.co.neroland.nerolandcore.plan.PlanBlocks;
import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.ColonyStage;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;

/**
 * Turns the buildings colonies designed themselves (since 1.16.0) into ordinary {@link Blueprint}s, so the colony
 * builds, lives in, works in, repairs and upgrades them through the very same code as its own. A workplace takes
 * everything but its blocks (stage, research, roles, jobs) from the building of the datapacks that its trade belongs
 * to, and {@link #actsAs} names that building for whatever is looked up by building id.
 *
 * <p>The ids are {@code nerocolonies:own/<number>/<level>}.
 */
public final class DesignBlueprints {

    /** What the path of a design's blueprint id starts with. */
    public static final String PATH = "own/";

    /** Most standing buildings of one design. */
    private static final int MAX_STANDING = 64;

    private static final int PRIORITY = 1;
    private static final char FIRST_KEY = '\u4e00';
    private static final char CLEAR_KEY = '.';

    private static volatile Map<Identifier, Identifier> actsAs = Map.of();

    private DesignBlueprints() {
    }

    /** Whether this is the blueprint of a colony's own design. */
    public static boolean isOwn(@Nullable Identifier blueprint) {
        return blueprint != null && blueprint.getPath().startsWith(PATH)
                && blueprint.getNamespace().equals(NeroColoniesCommon.MOD_ID);
    }

    /** The number of the design an id belongs to; 0 for any other blueprint. */
    public static long number(@Nullable Identifier blueprint) {
        if (!isOwn(blueprint)) {
            return 0L;
        }
        String rest = blueprint.getPath().substring(PATH.length());
        int slash = rest.indexOf('/');
        try {
            return slash <= 0 ? 0L : Long.parseLong(rest.substring(0, slash));
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    /** The building of the datapacks that {@code blueprint} works as; itself unless it is a design for a trade. */
    public static Identifier actsAs(Identifier blueprint) {
        return isOwn(blueprint) ? actsAs.getOrDefault(blueprint, blueprint) : blueprint;
    }

    /**
     * Every design of this server as blueprints. Called while the definitions are read, so it takes what it needs
     * instead of asking for it.
     */
    public static Map<Identifier, Blueprint> all(MinecraftServer server, Map<Identifier, Blueprint> pack,
            Map<Identifier, ProfessionDefinition> professions) {
        Map<Identifier, Blueprint> out = new LinkedHashMap<>();
        Map<Identifier, Identifier> works = new HashMap<>();
        for (Design design : ColonyDesigns.get(server).all()) {
            Blueprint template = design.trade().map(trade -> template(pack, trade)).orElse(null);
            for (int level = 1; level <= design.levels().size(); level++) {
                Blueprint blueprint = of(design, level, template);
                if (blueprint == null) {
                    break;
                }
                out.put(blueprint.id(), blueprint);
                if (template != null) {
                    works.put(blueprint.id(), template.id());
                }
            }
        }
        actsAs = Map.copyOf(works);
        DesignCosts.clear();
        DesignOrder.clear();
        return out;
    }

    /**
     * NeroColonies' own workplace of a trade: the one a colony can have first. Null when the trade has none, and then
     * no design can be made for it.
     */
    @Nullable
    public static Blueprint template(Map<Identifier, Blueprint> pack, Identifier trade) {
        return pack.values().stream()
                .filter(blueprint -> blueprint.id().getNamespace().equals(NeroColoniesCommon.MOD_ID)
                        && !isOwn(blueprint.id()) && blueprint.category() != Blueprint.Category.HOUSING
                        && blueprint.unlocks().contains(trade))
                .min(Comparator.comparing(Blueprint::stage).thenComparing(blueprint -> blueprint.level())
                        .thenComparing(blueprint -> blueprint.id().toString()))
                .orElse(null);
    }

    /** What a level is called: the design's name, with the level once there is more than the first. */
    static String name(String name, int level) {
        return level <= 1 ? name : name + (level == 2 ? " II" : " III");
    }

    @Nullable
    private static Blueprint of(Design design, int level, @Nullable Blueprint template) {
        Plan plan = design.plan(level);
        return plan == null ? null : blueprint(design.id(level), name(design.name(), level), design.purpose(),
                design.trade().orElse(null), template, level,
                level < design.levels().size() && !design.retired() ? design.id(level + 1) : null, plan);
    }

    /** One plan, whose front faces south, as a blueprint; null when nothing of it can be built here. */
    @Nullable
    static Blueprint blueprint(Identifier id, String name, Design.Purpose purpose, @Nullable Identifier trade,
            @Nullable Blueprint template, int level, @Nullable Identifier next, Plan plan) {
        int width = plan.sizeX();
        int depth = plan.sizeZ();
        int height = plan.sizeY();
        char[][] rows = new char[height * depth][width];
        for (char[] row : rows) {
            Arrays.fill(row, ' ');
        }
        Map<String, Character> keys = new LinkedHashMap<>();
        boolean[] built = new boolean[width * depth];
        boolean any = false;
        List<@Nullable BlockState> states = PlanBlocks.states(plan);
        for (int pass = 0; pass < 2; pass++) { // what the plan says first, second halves where there is room
            for (Plan.Cell cell : plan.cells()) {
                BlockState state = states.get(cell.block());
                List<PlanBlocks.Part> parts = state == null ? List.of() : PlanBlocks.parts(state);
                if (parts.size() <= pass) {
                    continue;
                }
                PlanBlocks.Part part = parts.get(pass);
                int x = cell.x() + part.offset().getX();
                int y = cell.y() + part.offset().getY();
                int z = cell.z() + part.offset().getZ();
                if (x < 0 || y < 0 || z < 0 || x >= width || y >= height || z >= depth
                        || rows[y * depth + z][x] != ' ') {
                    continue;
                }
                String text = text(part.state());
                rows[y * depth + z][x] = keys.computeIfAbsent(text, t -> (char) (FIRST_KEY + keys.size()));
                built[z * width + x] = true;
                any = true;
            }
        }
        if (!any) {
            return null;
        }
        List<String> layout = new ArrayList<>(rows.length);
        for (int row = 0; row < rows.length; row++) {
            for (int x = 0; x < width; x++) {
                if (rows[row][x] == ' ' && built[row % depth * width + x]) {
                    rows[row][x] = CLEAR_KEY;
                }
            }
            layout.add(new String(rows[row]));
        }
        Map<Character, String> palette = new LinkedHashMap<>();
        keys.forEach((text, key) -> palette.put(key, text));
        palette.put(CLEAR_KEY, Blueprint.CLEAR);
        Blueprint.Category category = template != null ? template.category()
                : purpose == Design.Purpose.HOME ? Blueprint.Category.HOUSING : Blueprint.Category.CIVIC;
        ColonyStage stage = template != null && template.stage().atLeast(ColonyStage.SETTLED) ? template.stage()
                : ColonyStage.SETTLED;
        List<String> roles = template != null ? template.roles()
                : List.of(purpose == Design.Purpose.HOME ? "sleep" : "social");
        Blueprint bare = new Blueprint(id, name, category, PRIORITY, MAX_STANDING,
                template == null ? Optional.empty() : template.research(), palette, layout, List.of(), width, depth,
                height, stage, Optional.ofNullable(next), level, trade == null ? List.of() : List.of(trade),
                template == null ? Blueprint.Capacity.NONE : new Blueprint.Capacity(0, 0, template.capacity().jobs()),
                roles, Optional.empty(), true);
        return bare.withMaterials(DesignCosts.list(DesignCosts.total(bare)));
    }

    /** A block state as blueprint text: its id and every property that differs from the usual. */
    static String text(BlockState state) {
        StringBuilder out = new StringBuilder(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        BlockState plain = state.getBlock().defaultBlockState();
        char before = '[';
        for (Property<?> property : state.getProperties()) {
            if (!state.getValue(property).equals(plain.getValue(property))) {
                out.append(before).append(property.getName()).append('=').append(value(state, property));
                before = ',';
            }
        }
        return before == '[' ? out.toString() : out.append(']').toString();
    }

    private static <T extends Comparable<T>> String value(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }
}
