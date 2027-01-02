package za.co.neroland.nerocolonies.colony.school;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.Population;
import za.co.neroland.nerocolonies.colony.Professions;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;

/**
 * What the School Board's screen, the commands and the app show of a colony's School (since 2.0.0). Never a player
 * and never a place. A Neran's name is the key of a generated one; for a Neran somebody named it is empty, and the
 * screen reads the name off the Neran itself.
 *
 * @param name    the colony's name
 * @param manage  whether the viewer may say what somebody learns
 * @param enabled whether the setting is on
 * @param level   the level of the best School, 0 without one
 * @param teacher whether a Teacher works there
 * @param seats   chairs in the classroom
 * @param trades  what can be learned
 * @param people  everybody, the longest here first; those away on an expedition last
 */
public record SchoolView(String name, boolean manage, boolean enabled, int level, boolean teacher, int seats,
        List<Trade> trades, List<Person> people) {

    public static final int MAX_TRADES = 128;
    public static final int MAX_PEOPLE = 256;

    /** What somebody is doing about it just now. */
    public enum State {
        NONE, CLASS, VISIT, WATCH, TEACH, AWAY;

        public String key() {
            return "gui.nerocolonies.school.state." + name().toLowerCase(Locale.ROOT);
        }
    }

    /** A trade with a workplace here. {@code free}: how many more could work in it. */
    public record Trade(Identifier id, String name, Identifier icon, int free) {
    }

    /**
     * One Neran.
     *
     * @param entity  its entity number, -1 while it is away
     * @param name    the key of its generated name, or empty
     * @param trade   the key of its trade's name, or empty
     * @param icon    an item for its trade
     * @param master  whether it is a master of that trade
     * @param talent  the key of the trade it has a talent for, or as a child leans towards; or empty
     * @param wish    the key of the trade it is to learn, or empty
     * @param mentor  the key of the name of who it learns beside, or empty
     * @param percent how far it is: to the next level or to mastery; for a learner, its lessons
     */
    public record Person(int entity, String name, boolean child, String trade, Identifier icon, int level,
            boolean master, String talent, String wish, String mentor, int percent, State state) {
    }

    private static final Identifier BOOK = Identifier.withDefaultNamespace("book");

    /** The colony's School as it is now. */
    public static SchoolView of(ServerLevel level, Colony colony, boolean manage) {
        Map<Identifier, ProfessionDefinition> known = ColonyDefinitions.professionsForServer(level.getServer());
        List<ColonistEntity> roster = new ArrayList<>(Population.colonistsOf(level, colony));
        roster.sort(Comparator.comparingLong(ColonistEntity::arrivedAt)
                .thenComparing(ColonistEntity::getStringUUID));
        ColonySchool store = ColonySchool.get(level.getServer());

        Map<Identifier, Integer> working = new HashMap<>();
        Map<UUID, ColonistEntity> here = new HashMap<>();
        for (ColonistEntity neran : roster) {
            here.put(neran.getUUID(), neran);
            if (neran.professionId() != null) {
                working.merge(neran.professionId(), 1, Integer::sum);
            }
        }
        List<Trade> trades = new ArrayList<>();
        Professions.places(level, colony).forEach((id, places) -> {
            ProfessionDefinition trade = known.get(id);
            if (trade != null && places > 0) {
                trades.add(new Trade(id, trade.nameKey(), icon(trade),
                        Math.max(0, places - working.getOrDefault(id, 0))));
            }
        });
        trades.sort(Comparator.comparing(trade -> trade.id().toString()));

        List<Person> people = new ArrayList<>();
        for (ColonistEntity neran : roster) {
            people.add(person(colony, neran, store.peek(colony.colonyId(), neran.getUUID()), known, here));
        }
        ColonySchool.Account account = store.peek(colony.colonyId());
        if (account != null) {
            Set<UUID> away = za.co.neroland.nerocolonies.colony.trade.Expeditions.awayIds(
                    level.getServer(), colony.colonyId());
            for (Pupil row : account.pupils()) {
                if (away.contains(row.neran) && !here.containsKey(row.neran)) {
                    people.add(new Person(-1, row.name, row.child, key(known, row.trade), icon(known.get(row.trade)),
                            row.level, row.master(row.trade), key(known, row.talent), key(known, row.wish), "", 0,
                            State.AWAY));
                }
            }
        }
        SchoolSites.Room room = SchoolCycle.room(colony);
        return new SchoolView(colony.name(), manage, NeroColoniesConfig.SCHOOL.get(),
                SchoolSites.level(level, colony),
                roster.stream().anyMatch(n -> !n.isChildNeran() && SchoolCycle.TEACHER.equals(n.professionId())),
                room == null ? 0 : room.seats().size(), List.copyOf(trades), List.copyOf(people));
    }

    private static Person person(Colony colony, ColonistEntity neran, @Nullable Pupil row,
            Map<Identifier, ProfessionDefinition> known, Map<UUID, ColonistEntity> here) {
        ProfessionDefinition trade = neran.profession();
        boolean master = row != null && row.master(neran.professionId());
        UUID mentorId = SchoolCycle.mentor(colony.colonyId(), neran.getUUID());
        ColonistEntity mentor = mentorId == null ? null : here.get(mentorId);
        Identifier talent = row == null ? null : row.child ? SchoolRules.talent(row.lean) : row.talent;
        State state = State.NONE;
        SchoolCycle.Call call = SchoolCycle.call(neran);
        if (call != null) {
            state = switch (call.errand()) {
                case LESSON -> State.CLASS;
                case VISIT -> State.VISIT;
                case WATCH -> State.WATCH;
            };
        } else if (neran.status() == za.co.neroland.nerocolonies.entity.NeranStatus.TEACHING) {
            state = State.TEACH;
        }
        return new Person(neran.getId(), Pupil.generated(neran.nameToKeep()), neran.isChildNeran(),
                trade == null ? "" : trade.nameKey(), icon(trade), neran.professionLevel(), master,
                key(known, talent), key(known, row == null ? null : row.wish),
                mentor == null ? "" : Pupil.generated(mentor.nameToKeep()), percent(neran, row, trade, master),
                state);
    }

    private static int percent(ColonistEntity neran, @Nullable Pupil row, @Nullable ProfessionDefinition trade,
            boolean master) {
        if (neran.isChildNeran()) {
            return 0;
        }
        if (row != null && row.wish != null) {
            return SchoolRules.percent(0, row.known.getOrDefault(row.wish, 0), SchoolRules.LESSON_XP_MOST);
        }
        if (trade == null) {
            return 0;
        }
        if (master) {
            return 100;
        }
        int level = neran.professionLevel();
        int from = trade.xpPerLevel() * level * (level - 1) / 2;
        int goal = level >= trade.maxLevel() ? SchoolCycle.masterXp(trade) : trade.xpPerLevel() * level * (level + 1) / 2;
        return SchoolRules.percent(from, neran.professionXp(), goal);
    }

    private static String key(Map<Identifier, ProfessionDefinition> known, @Nullable Identifier id) {
        ProfessionDefinition trade = id == null ? null : known.get(id);
        return trade == null ? "" : trade.nameKey();
    }

    private static Identifier icon(@Nullable ProfessionDefinition trade) {
        Item tool = trade == null ? null : trade.toolItem();
        if (tool != null && tool != Items.AIR) {
            return BuiltInRegistries.ITEM.getKey(tool);
        }
        return trade == null || trade.stations().isEmpty() ? BOOK : trade.stations().get(0); // a station's item has its id
    }

    /** What the board of a gallery colony shows: nobody in particular. */
    public static SchoolView exhibit(String name) {
        String trade = "profession.nerocolonies.";
        String who = "neran.nerocolonies.name.";
        Identifier hammer = Identifier.withDefaultNamespace("iron_pickaxe");
        Identifier hoe = Identifier.withDefaultNamespace("iron_hoe");
        Identifier smith = Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "toolsmith");
        return new SchoolView(name, false, true, 3, true, 12, List.of(new Trade(smith, trade + "toolsmith", hammer, 1)),
                List.of(new Person(-1, who + 3, false, trade + "toolsmith", hammer, 5, true, trade + "toolsmith", "",
                                "", 100, State.NONE),
                        new Person(-1, who + 8, false, trade + "toolsmith", hammer, 2, false, "", "", who + 3, 45,
                                State.WATCH),
                        new Person(-1, who + 12, false, trade + "teacher", BOOK, 3, false, "", "", "", 20,
                                State.TEACH),
                        new Person(-1, who + 15, false, trade + "farmer", hoe, 3, false, "", trade + "toolsmith", "",
                                40, State.CLASS),
                        new Person(-1, who + 20, true, "", BOOK, 1, false, trade + "farmer", "", "", 0,
                                State.CLASS),
                        new Person(-1, who + 21, true, "", BOOK, 1, false, "", "", "", 0, State.VISIT)));
    }
}
