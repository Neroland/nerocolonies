package za.co.neroland.nerocolonies.colony.designs;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.plan.Plan;
import za.co.neroland.nerolandcore.plan.PlanBlocks;
import za.co.neroland.nerolandcore.plan.PlanCode;
import za.co.neroland.nerolandcore.plan.PlanLimits;
import za.co.neroland.nerolandcore.plan.PlanProblem;
import za.co.neroland.nerolandcore.plan.PlanResult;
import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyConstruction;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.platform.VersionCompat;

/**
 * Everything a player can do with a colony's own designs (since 1.16.0): the Design Book, its screen and the commands
 * all come here, so they cannot disagree. Every answer is a translation key that says what happened.
 */
public final class DesignDesk {

    private static final String KEY = "message.nerocolonies.design.";

    public static final String READ = KEY + "read";
    public static final String SET = KEY + "set";
    public static final String ADDED = KEY + "added";
    public static final String DELETED = KEY + "deleted";
    public static final String RETIRED = KEY + "retired";
    public static final String LEVEL_REMOVED = KEY + "level_removed";
    public static final String SAVED = KEY + "saved";
    public static final String COPIED = KEY + "copied";
    public static final String CLEARED = KEY + "cleared";

    public static final String NOT_ALLOWED = KEY + "not_allowed";
    public static final String OFF = KEY + "off";
    public static final String NO_MARKS = KEY + "no_marks";
    public static final String NO_FRONT = KEY + "no_front";
    public static final String OUTSIDE = KEY + "outside";
    public static final String TOO_FAR = KEY + "too_far";
    public static final String NO_DRAFT = KEY + "no_draft";
    public static final String NO_NAME = KEY + "no_name";
    public static final String NO_TRADE = KEY + "no_trade";
    public static final String NO_DESIGN = KEY + "no_design";
    public static final String NOT_READY = KEY + "not_ready";
    public static final String TOO_MANY = KEY + "too_many";
    public static final String TOO_MANY_LEVELS = KEY + "too_many_levels";
    public static final String IN_USE = KEY + "in_use";
    public static final String LAST_LEVEL = KEY + "last_level";
    public static final String CODE_TOO_LONG = KEY + "code_too_long";
    public static final String NOT_SAVED = KEY + "not_saved";
    public static final String NO_FILE = KEY + "no_file";

    /** What a shared design says it is for, in the plan's own list of extra texts. */
    private static final String PURPOSE = NeroColoniesCommon.MOD_ID + ":purpose";
    private static final String TRADE = NeroColoniesCommon.MOD_ID + ":trade";

    /** The drawing fitted onto the level below it, and what is wrong with it. */
    record Report(List<Plan> levels, List<DesignView.Problem> problems) {
    }

    private DesignDesk() {
    }

    /** Whether the answer is a success, for its colour. */
    public static boolean good(String key) {
        return key.equals(READ) || key.equals(SET) || key.equals(ADDED) || key.equals(DELETED) || key.equals(RETIRED)
                || key.equals(LEVEL_REMOVED) || key.equals(SAVED) || key.equals(COPIED) || key.equals(CLEARED);
    }

    private static MinecraftServer server(ServerPlayer player) {
        return VersionCompat.level(player).getServer();
    }

    private static boolean manages(ServerPlayer player, Colony colony) {
        return ColonyPermissions.can(player, colony, ColonyPermissions.Action.PLAN)
                && !ColonyLife.isSandbox(server(player), colony.colonyId());
    }

    private static boolean enabled() {
        return NeroColoniesConfig.OWN_DESIGNS.get();
    }

    // --- marking ---------------------------------------------------------------------

    /** The colony at {@code pos} whose buildings this player plans; tells them when there is none. */
    @Nullable
    private static Colony colonyFor(ServerPlayer player, BlockPos pos) {
        Colony colony = ColonyState.get(server(player)).colonyAt(VersionCompat.level(player).dimension(), pos);
        if (colony == null) {
            VersionCompat.overlayMessage(player, Component.translatable("message.nerocolonies.plan.outside"));
            return null;
        }
        if (!manages(player, colony)) {
            VersionCompat.overlayMessage(player, Component.translatable(NOT_ALLOWED));
            return null;
        }
        return colony;
    }

    /** Makes the marked box large enough for this block. */
    public static void mark(ServerPlayer player, BlockPos pos) {
        Colony colony = colonyFor(player, pos);
        if (colony == null) {
            return;
        }
        DesignSessions.Session session = session(player, colony);
        if (!DesignSessions.mark(session, VersionCompat.level(player).dimension(), pos)) {
            VersionCompat.overlayMessage(player, Component.translatable(TOO_FAR));
            return;
        }
        tell(player, session, session.front < 0 ? KEY + "marked" : KEY + "marked_front");
    }

    /** Marks the side of the box this block is on as the front. */
    public static void markFront(ServerPlayer player, BlockPos pos) {
        Colony colony = colonyFor(player, pos);
        if (colony == null) {
            return;
        }
        DesignSessions.Session session = session(player, colony);
        if (session.min == null || session.max == null
                || !VersionCompat.level(player).dimension().equals(session.dimension)) {
            VersionCompat.overlayMessage(player, Component.translatable(NO_MARKS));
            return;
        }
        BlockPos at = new BlockPos(Math.clamp(pos.getX(), session.min.getX(), session.max.getX()),
                Math.clamp(pos.getY(), session.min.getY(), session.max.getY()),
                Math.clamp(pos.getZ(), session.min.getZ(), session.max.getZ()));
        session.front = DesignSessions.front(session.min, session.max, at, player.blockPosition());
        session.frontAt = at;
        tell(player, session, KEY + "front");
    }

    /** Forgets the marked box. */
    public static String clearMarks(ServerPlayer player) {
        DesignSessions.of(player).clearMarks();
        VersionCompat.overlayMessage(player, Component.translatable(CLEARED));
        return CLEARED;
    }

    private static void tell(ServerPlayer player, DesignSessions.Session session, String key) {
        DesignView.Marks marks = marks(session);
        if (marks != null) {
            VersionCompat.overlayMessage(player, Component.translatable(key, marks.width(), marks.height(),
                    marks.depth()));
        }
    }

    @Nullable
    private static DesignView.Marks marks(DesignSessions.Session session) {
        return session.min == null || session.max == null ? null
                : new DesignView.Marks(session.max.getX() - session.min.getX() + 1,
                        session.max.getY() - session.min.getY() + 1, session.max.getZ() - session.min.getZ() + 1,
                        session.front);
    }

    private static DesignSessions.Session session(ServerPlayer player, Colony colony) {
        DesignSessions.Session session = DesignSessions.of(player);
        if (!colony.colonyId().equals(session.colony)) {
            session.clearMarks();
            session.clearDraft();
            session.after = 0L;
            session.chosen = 0L;
            session.level = 1;
            session.colony = colony.colonyId();
        }
        return session;
    }

    /** The colony the player stands in, when they may open its designs; otherwise it tells them why not. */
    @Nullable
    public static Colony toOpen(ServerPlayer player) {
        return colonyFor(player, player.blockPosition());
    }

    // --- the drawing -----------------------------------------------------------------

    /** Draws what stands in the marked box. */
    public static String read(ServerPlayer player, Colony colony) {
        if (!manages(player, colony)) {
            return NOT_ALLOWED;
        }
        if (!enabled()) {
            return OFF;
        }
        DesignSessions.Session session = session(player, colony);
        ServerLevel level = VersionCompat.level(player);
        if (session.min == null || session.max == null || !level.dimension().equals(session.dimension)) {
            return NO_MARKS;
        }
        if (session.front < 0) {
            return NO_FRONT;
        }
        if (!inClaim(level, colony, session.min, session.max)) {
            return OUTSIDE;
        }
        PlanResult drawn = PlanBlocks.capture(level, session.min, session.max, session.front,
                new PlanLimits(DesignCheck.largest(), DesignCheck.highest(), PlanLimits.LARGEST.blocks()),
                DesignCheck::allowed);
        if (drawn.plan() == null) {
            return problem(drawn.problem());
        }
        return draft(session, List.of(drawn.plan()), drawn.leftOut());
    }

    /** Takes a share code as the drawing. */
    public static String paste(ServerPlayer player, Colony colony, String code) {
        if (!manages(player, colony)) {
            return NOT_ALLOWED;
        }
        if (!enabled()) {
            return OFF;
        }
        PlanResult decoded = PlanCode.decode(code, PlanLimits.LARGEST);
        if (decoded.plan() == null) {
            return problem(decoded.problem());
        }
        DesignSessions.Session session = session(player, colony);
        fillIn(server(player), session, decoded.plan());
        return draft(session, List.of(decoded.plan()), 0);
    }

    /** Takes a design from the server's folder as the drawing. */
    public static String load(ServerPlayer player, Colony colony, String file) {
        if (!manages(player, colony)) {
            return NOT_ALLOWED;
        }
        if (!enabled()) {
            return OFF;
        }
        List<Plan> levels = DesignFiles.load(server(player), file, PlanLimits.LARGEST);
        if (levels.isEmpty()) {
            return NO_FILE;
        }
        DesignSessions.Session session = session(player, colony);
        fillIn(server(player), session, levels.get(0));
        return draft(session, levels, 0);
    }

    private static String problem(@Nullable PlanProblem problem) {
        return (problem == null ? PlanProblem.NOT_A_CODE : problem).langKey();
    }

    private static String draft(DesignSessions.Session session, List<Plan> levels, int leftOut) {
        List<Plan> read = new ArrayList<>();
        for (Plan plan : levels) {
            read.add(facingSouth(plan));
        }
        session.read = List.copyOf(read);
        session.leftOut = leftOut;
        session.report = null;
        session.chosen = 0L;
        session.level = 1;
        return READ;
    }

    /** What a shared design says about itself. A stranger wrote it, so only what this server knows is taken. */
    private static void fillIn(MinecraftServer server, DesignSessions.Session session, Plan plan) {
        session.after = 0L;
        session.name = Plan.cleanName(plan.name());
        Design.Purpose purpose = Design.Purpose.byId(plan.extra().get(PURPOSE));
        if (purpose == null) {
            return;
        }
        session.purpose = purpose;
        session.trade = null;
        String trade = plan.extra().get(TRADE);
        Identifier id = purpose != Design.Purpose.WORK || trade == null ? null : Identifier.tryParse(trade);
        if (id != null && DesignCheck.trades(server).contains(id)) {
            session.trade = id;
        }
    }

    /** The same drawing with its front to the south, and nothing but blocks. */
    static Plan facingSouth(Plan plan) {
        int turns = (4 - plan.front()) % 4;
        Plan bare = plan.withName("").withExtra(Map.of());
        if (turns == 0 || !PlanBlocks.missing(plan).isEmpty()) {
            return bare;
        }
        List<@Nullable BlockState> states = PlanBlocks.states(plan);
        Map<Integer, String> texts = new HashMap<>();
        Plan.Builder turned = new Plan.Builder();
        for (Plan.Cell cell : plan.cells()) {
            BlockState state = states.get(cell.block());
            if (state == null) {
                return bare;
            }
            int x = cell.x();
            int z = cell.z();
            int width = plan.sizeX();
            int depth = plan.sizeZ();
            for (int i = 0; i < turns; i++) {
                int was = x;
                x = depth - 1 - z;
                z = was;
                int swap = width;
                width = depth;
                depth = swap;
            }
            turned.add(x, cell.y(), z, texts.computeIfAbsent(cell.block(),
                    block -> PlanBlocks.text(PlanBlocks.turned(state, turns))));
        }
        PlanResult made = turned.build(0, PlanLimits.LARGEST);
        return made.plan() == null ? bare : made.plan();
    }

    private static boolean inClaim(ServerLevel level, Colony colony, BlockPos min, BlockPos max) {
        ColonyState state = ColonyState.get(level.getServer());
        for (int x = min.getX();; x = Math.min(x + 8, max.getX())) {
            for (int z = min.getZ();; z = Math.min(z + 8, max.getZ())) {
                Colony there = state.colonyAt(level.dimension(), new BlockPos(x, min.getY(), z));
                if (there == null || !there.colonyId().equals(colony.colonyId())) {
                    return false;
                }
                if (z >= max.getZ()) {
                    break;
                }
            }
            if (x >= max.getX()) {
                return true;
            }
        }
    }

    /** What the next design is called, what it is for and whether it becomes the next level of another one. */
    public static String setup(ServerPlayer player, Colony colony, String name, @Nullable Design.Purpose purpose,
            @Nullable Identifier trade, long after) {
        if (!manages(player, colony)) {
            return NOT_ALLOWED;
        }
        DesignSessions.Session session = session(player, colony);
        session.name = Plan.cleanName(name);
        if (purpose != null) {
            session.purpose = purpose;
        }
        session.trade = session.purpose == Design.Purpose.WORK && trade != null
                && DesignCheck.trades(server(player)).contains(trade) ? trade : null;
        session.after = ColonyDesigns.get(server(player)).of(colony.colonyId(), after) == null ? 0L : after;
        session.report = null;
        return "";
    }

    @Nullable
    private static Design after(MinecraftServer server, Colony colony, DesignSessions.Session session) {
        return session.after == 0L ? null : ColonyDesigns.get(server).of(colony.colonyId(), session.after);
    }

    private static Report report(MinecraftServer server, Colony colony, DesignSessions.Session session) {
        Report known = session.report;
        if (known != null) {
            return known;
        }
        Design onto = after(server, colony, session);
        Design.Purpose purpose = onto == null ? session.purpose : onto.purpose();
        Identifier trade = onto == null ? session.trade : onto.trade().orElse(null);
        Plan before = onto == null ? null : onto.plan(onto.levels().size());
        List<Plan> levels = new ArrayList<>();
        List<DesignView.Problem> problems = new ArrayList<>();
        int level = onto == null ? 0 : onto.levels().size();
        for (Plan plan : session.read) {
            level++;
            Plan fitted = plan;
            if (before != null) {
                DesignLevels.Fitted onBefore = DesignLevels.fit(before, plan);
                if (onBefore.plan() == null) {
                    problems.add(new DesignView.Problem(level, onBefore.problem() == null
                            ? DesignProblem.LEVEL_DIFFERENT : onBefore.problem(), 0));
                    levels.add(plan);
                    break;
                }
                fitted = onBefore.plan();
            }
            levels.add(fitted);
            int at = level;
            DesignCheck.check(server, fitted, before, purpose, trade)
                    .forEach((problem, count) -> problems.add(new DesignView.Problem(at, problem, count)));
            before = fitted;
        }
        Report made = new Report(List.copyOf(levels), List.copyOf(problems));
        session.report = made;
        return made;
    }

    // --- the catalogue ---------------------------------------------------------------

    /** Adds the drawing to the colony's catalogue, as a new design or as the next level of one. */
    public static String add(ServerPlayer player, Colony colony) {
        if (!manages(player, colony)) {
            return NOT_ALLOWED;
        }
        if (!enabled()) {
            return OFF;
        }
        MinecraftServer server = server(player);
        DesignSessions.Session session = session(player, colony);
        if (session.read.isEmpty()) {
            return NO_DRAFT;
        }
        ColonyDesigns store = ColonyDesigns.get(server);
        Design onto = after(server, colony, session);
        if (session.after != 0L && onto == null) {
            session.after = 0L;
            session.report = null;
            return NO_DESIGN;
        }
        if (onto == null) {
            if (session.name.isBlank()) {
                return NO_NAME;
            }
            if (session.purpose == Design.Purpose.WORK && session.trade == null) {
                return NO_TRADE;
            }
            if (store.of(colony.colonyId()).size() >= NeroColoniesConfig.DESIGNS_PER_COLONY.get()) {
                return TOO_MANY;
            }
        }
        if ((onto == null ? 0 : onto.levels().size()) + session.read.size() > Design.MAX_LEVELS) {
            return TOO_MANY_LEVELS;
        }
        session.report = null; // settings and datapacks may have changed since it was read
        Report report = report(server, colony, session);
        if (!report.problems().isEmpty()) {
            return NOT_READY;
        }
        Design design = onto;
        for (Plan plan : report.levels()) {
            byte[] packed = PlanCode.pack(plan);
            design = design == null ? new Design(store.nextNumber(), colony.colonyId(), session.name, session.purpose,
                    session.purpose == Design.Purpose.WORK ? Optional.ofNullable(session.trade) : Optional.empty(),
                    List.of(packed), false) : design.withLevel(packed);
        }
        store.put(design);
        ColonyDefinitions.designsChanged(server);
        session.clearDraft();
        session.clearMarks();
        session.name = "";
        session.after = 0L;
        session.chosen = design.number();
        session.level = design.levels().size();
        return ADDED;
    }

    /** Shows the materials of a design's level, or of the drawing for number 0. */
    public static String choose(ServerPlayer player, Colony colony, long number, int level) {
        if (!manages(player, colony)) {
            return NOT_ALLOWED;
        }
        DesignSessions.Session session = session(player, colony);
        Design design = ColonyDesigns.get(server(player)).of(colony.colonyId(), number);
        int levels = design == null ? Math.max(1, session.read.size()) : design.levels().size();
        session.chosen = design == null ? 0L : number;
        session.level = Math.max(1, Math.min(level, levels));
        return "";
    }

    /** Whether a building, a build or a plan of the colony uses {@code blueprint}; of a whole design for level 0. */
    private static boolean inUse(MinecraftServer server, Design design, int level) {
        ColonyConstruction.Plan plan = ColonyConstruction.get(server).peek(design.colony());
        if (plan == null) {
            return false;
        }
        return plan.structures().stream().anyMatch(built -> uses(built.blueprint(), design, level))
                || plan.builds().stream().anyMatch(build -> uses(build.active(), design, level))
                || plan.queue().stream().anyMatch(planned -> uses(planned.blueprint(), design, level));
    }

    private static boolean uses(@Nullable Identifier blueprint, Design design, int level) {
        return level == 0 ? DesignBlueprints.number(blueprint) == design.number() : design.id(level).equals(blueprint);
    }

    /**
     * Takes a design out of the catalogue. Buildings of it stay as they are and keep working, and a build that has
     * begun is finished; the design itself goes when the last of them has gone.
     */
    public static String delete(ServerPlayer player, Colony colony, long number) {
        if (!manages(player, colony)) {
            return NOT_ALLOWED;
        }
        MinecraftServer server = server(player);
        ColonyDesigns store = ColonyDesigns.get(server);
        Design design = store.of(colony.colonyId(), number);
        if (design == null) {
            return NO_DESIGN;
        }
        ColonyConstruction construction = ColonyConstruction.get(server);
        ColonyConstruction.Plan plan = construction.peek(colony.colonyId());
        if (plan != null) {
            for (int i = plan.queue().size() - 1; i >= 0; i--) {
                if (uses(plan.queue().get(i).blueprint(), design, 0) && plan.cancelPlanned(i)) {
                    construction.touch();
                }
            }
        }
        boolean used = inUse(server, design, 0);
        if (used) {
            store.put(design.retire());
        } else {
            store.remove(number);
        }
        ColonyDefinitions.designsChanged(server);
        return used ? RETIRED : DELETED;
    }

    /** Takes away a design's highest level, as long as nothing is built to it. */
    public static String removeTopLevel(ServerPlayer player, Colony colony, long number) {
        if (!manages(player, colony)) {
            return NOT_ALLOWED;
        }
        MinecraftServer server = server(player);
        ColonyDesigns store = ColonyDesigns.get(server);
        Design design = store.of(colony.colonyId(), number);
        if (design == null) {
            return NO_DESIGN;
        }
        if (design.levels().size() < 2) {
            return LAST_LEVEL;
        }
        if (inUse(server, design, design.levels().size())) {
            return IN_USE;
        }
        store.put(design.withoutTopLevel());
        ColonyDefinitions.designsChanged(server);
        choose(player, colony, number, design.levels().size() - 1);
        return LEVEL_REMOVED;
    }

    // --- sharing ---------------------------------------------------------------------

    private static Plan shared(Design design, Plan plan) {
        Map<String, String> extra = new HashMap<>();
        extra.put(PURPOSE, design.purpose().id());
        design.trade().ifPresent(trade -> extra.put(TRADE, trade.toString()));
        return plan.withName(design.name()).withExtra(extra);
    }

    /** The share code of one level; null when there is none, or when it is too long to paste. */
    @Nullable
    public static String code(ServerPlayer player, Colony colony, long number, int level) {
        Design design = manages(player, colony) ? ColonyDesigns.get(server(player)).of(colony.colonyId(), number)
                : null;
        Plan plan = design == null ? null : design.plan(level);
        return plan == null ? null : PlanCode.encode(shared(design, plan));
    }

    /** Writes every level of a design into the server's folder. */
    public static String save(ServerPlayer player, Colony colony, long number) {
        if (!manages(player, colony)) {
            return NOT_ALLOWED;
        }
        Design design = ColonyDesigns.get(server(player)).of(colony.colonyId(), number);
        if (design == null) {
            return NO_DESIGN;
        }
        List<byte[]> levels = new ArrayList<>();
        for (int level = 1; level <= design.levels().size(); level++) {
            Plan plan = design.plan(level);
            if (plan == null) {
                return NOT_SAVED;
            }
            levels.add(PlanCode.pack(shared(design, plan)));
        }
        return DesignFiles.save(server(player), design.name(), levels) == null ? NOT_SAVED : SAVED;
    }

    // --- what the screen shows ---------------------------------------------------------

    public static DesignView view(ServerPlayer player, Colony colony) {
        MinecraftServer server = server(player);
        DesignSessions.Session session = session(player, colony);
        ColonyConstruction.Plan built = ColonyConstruction.get(server).peek(colony.colonyId());
        List<DesignView.Row> rows = new ArrayList<>();
        Map<Identifier, Blueprint> blueprints = ColonyDefinitions.blueprintsForServer(server);
        for (Design design : ColonyDesigns.get(server).of(colony.colonyId())) {
            List<DesignView.Size> sizes = new ArrayList<>();
            for (int level = 1; level <= design.levels().size(); level++) {
                Blueprint blueprint = blueprints.get(design.id(level));
                sizes.add(blueprint == null ? new DesignView.Size(0, 0, 0, 0) : new DesignView.Size(
                        blueprint.width(), blueprint.height(), blueprint.depth(), DesignCosts.blocks(blueprint)));
            }
            int standing = built == null ? 0 : (int) built.structures().stream()
                    .filter(structure -> uses(structure.blueprint(), design, 0)).count();
            rows.add(new DesignView.Row(design.number(), design.name(), design.purpose(),
                    design.trade().map(Identifier::toString).orElse(""), sizes, standing));
        }
        DesignView.Draft draft = null;
        if (!session.read.isEmpty()) {
            Report report = report(server, colony, session);
            draft = new DesignView.Draft(report.levels().stream().map(plan -> new DesignView.Size(plan.sizeX(),
                    plan.sizeY(), plan.sizeZ(), plan.cells().size())).toList(), session.leftOut, report.problems());
        }
        return new DesignView(colony.name(), manages(player, colony), enabled(),
                NeroColoniesConfig.DESIGNS_PER_COLONY.get(), DesignCheck.largest(), DesignCheck.highest(), rows,
                marks(session), new DesignView.Setup(session.name, session.purpose,
                        session.trade == null ? "" : session.trade.toString(), session.after),
                draft, session.chosen, session.level, bill(server, colony, session, blueprints),
                DesignCheck.trades(server), DesignFiles.list(server));
    }

    private static List<DesignView.Material> bill(MinecraftServer server, Colony colony,
            DesignSessions.Session session, Map<Identifier, Blueprint> blueprints) {
        Design design = session.chosen == 0L ? null
                : ColonyDesigns.get(server).of(colony.colonyId(), session.chosen);
        Map<Item, Integer> items;
        if (design != null) {
            int level = Math.min(session.level, design.levels().size());
            Blueprint blueprint = blueprints.get(design.id(level));
            items = blueprint == null ? Map.of() : DesignCosts.forLevel(blueprint,
                    level < 2 ? null : blueprints.get(design.id(level - 1)));
        } else if (session.read.isEmpty()) {
            return List.of();
        } else {
            List<Plan> levels = report(server, colony, session).levels();
            int level = Math.min(session.level, levels.size());
            Design onto = after(server, colony, session);
            Plan before = level > 1 ? levels.get(level - 2) : onto == null ? null : onto.plan(onto.levels().size());
            Blueprint blueprint = sketch(levels.get(level - 1));
            items = blueprint == null ? Map.of()
                    : DesignCosts.forLevel(blueprint, before == null ? null : sketch(before));
        }
        List<DesignView.Material> out = new ArrayList<>();
        items.entrySet().stream().sorted(Map.Entry.<Item, Integer>comparingByValue().reversed())
                .forEach(entry -> out.add(new DesignView.Material(BuiltInRegistries.ITEM.getKey(entry.getKey()),
                        entry.getValue(), (int) Math.min(Integer.MAX_VALUE, ColonyStorage.count(server,
                                colony.colonyId(), new DesignCosts.Cost(entry.getKey(), 1).target())))));
        return out;
    }

    /** A drawing as a blueprint, only to count what it takes. */
    @Nullable
    private static Blueprint sketch(Plan plan) {
        return DesignBlueprints.blueprint(Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID,
                DesignBlueprints.PATH + "0/1"), "", Design.Purpose.SOCIAL, null, null, 1, null, plan);
    }

    // --- lifecycle -------------------------------------------------------------------

    /** Drops a colony's designs; part of giving up the colony. */
    public static void forget(MinecraftServer server, UUID colony) {
        if (ColonyDesigns.get(server).forget(colony)) {
            ColonyDefinitions.designsChanged(server);
        }
    }

    /** Lets go of deleted designs that no building uses any more. */
    public static void sweep(MinecraftServer server) {
        ColonyDesigns store = ColonyDesigns.get(server);
        boolean any = false;
        for (Design design : store.all()) {
            if (design.retired() && !inUse(server, design, 0)) {
                store.remove(design.number());
                any = true;
            }
        }
        if (any) {
            ColonyDefinitions.designsChanged(server);
        }
    }
}
