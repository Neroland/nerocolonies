package za.co.neroland.nerocolonies.content;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

import net.minecraft.resources.Identifier;

import org.jetbrains.annotations.Nullable;

/**
 * The rules for <b>mod buildings</b> (since 0.18.0): colony buildings another mod ships as blueprint JSON in its
 * own jar, at {@code data/<modid>/nerocolonies/blueprints/*.json}. Pure: no registry, no server, no loader, so
 * every rule here is unit-tested and the same rules can check a sibling mod's files from a test.
 *
 * <h2>What counts as a mod building</h2>
 *
 * <p>Nothing in the blueprint says so: it is derived from the id. A blueprint is a mod building when its
 * namespace is not {@code nerocolonies}, not {@code minecraft}, and is the id of a loaded mod. A blueprint in a
 * plain datapack namespace (one no mod has) keeps the long-standing blueprint behaviour exactly.
 *
 * <h2>The purity rule</h2>
 *
 * <p>A mod building is made of its own mod's blocks, Neroland Core's and NeroColonies' own, so that removing
 * the mod takes its blocks and its blueprint away together and leaves nothing of a third mod's half-placed.
 * NeroColonies' blocks are allowed (0.19.0) because a colony's function comes from them: a building houses
 * Nerans only through habitat blocks and gives work only through the work stations, and NeroColonies is
 * always present when its blueprints load. For a mod building with namespace {@code <ns>}:
 *
 * <ul>
 *   <li>every palette block is {@code <ns>:*}, {@code nerolandcore:*}, {@code nerocolonies:*} or air
 *       ({@code minecraft:air}, {@code minecraft:cave_air}, {@code minecraft:void_air});</li>
 *   <li>every material item is {@code <ns>:*}, {@code nerolandcore:*} or {@code nerocolonies:*};</li>
 *   <li>every material tag is {@code #<ns>:*}, {@code #nerolandcore:*} or {@code #neroland:*} (the
 *       ecosystem's own tag namespaces). Common tags such as {@code #c:*} are refused: they are filled by
 *       vanilla and third-party items, and the bill must be paid in the mod's and Core's own goods;</li>
 *   <li>it lists at least one material: a mod building is built only from what is in colony storage, and an
 *       empty bill would build for nothing;</li>
 *   <li>its {@code upgrade_to}, if any, is in its own namespace;</li>
 *   <li>it is not one of the Starter Works ({@code "stage": "founding"}): a colony must never need a mod
 *       that can be removed in order to get started.</li>
 * </ul>
 *
 * <p>A blueprint that breaks any of these is dropped by the content load with a reason naming the first
 * offending id. Ids are content, never player data.
 *
 * <h2>Levels another mod ships</h2>
 *
 * <p>A NeroColonies blueprint may name a mod building as its {@code upgrade_to} (0.19.0: the planetary level-I
 * buildings upgrade into Nerospace's levels II and III). When that mod is not installed the target simply does
 * not exist and the building has no upgrade; {@link #absentOptionalTarget} tells the content load that this is
 * expected, so it is noted quietly rather than warned about on every reload.
 */
public final class ModBuildingRules {

    /** NeroColonies' own namespace: never a mod building. */
    public static final String OWN = "nerocolonies";

    /** Vanilla's namespace: never a mod building. */
    public static final String VANILLA = "minecraft";

    /** Neroland Core's namespace: its blocks and items may be used by any mod building. */
    public static final String CORE = "nerolandcore";

    /** The ecosystem's shared tag namespace (Core ships its tags here too). */
    public static final String ECOSYSTEM_TAGS = "neroland";

    /** The air blocks a mod building's palette may name (clear cells). */
    public static final Set<String> AIR = Set.of("minecraft:air", "minecraft:cave_air", "minecraft:void_air");

    private ModBuildingRules() {
    }

    /**
     * Whether a namespace is a mod building namespace: not NeroColonies', not vanilla's, and a loaded mod.
     *
     * @param modLoaded answers whether a mod with this id is loaded (the platform seam in game; a test passes
     *                  its own)
     */
    public static boolean isModNamespace(@Nullable String namespace, Predicate<String> modLoaded) {
        if (namespace == null || namespace.isEmpty() || OWN.equals(namespace) || VANILLA.equals(namespace)) {
            return false;
        }
        return modLoaded.test(namespace);
    }

    /** Whether the blueprint with this id is a mod building. */
    public static boolean isModBuilding(@Nullable Identifier id, Predicate<String> modLoaded) {
        return id != null && isModNamespace(id.getNamespace(), modLoaded);
    }

    /** Whether a palette block id is allowed in a mod building of {@code owner}. */
    public static boolean blockAllowed(String owner, Identifier block) {
        String ns = block.getNamespace();
        return ns.equals(owner) || CORE.equals(ns) || OWN.equals(ns) || AIR.contains(block.toString());
    }

    /** Whether a material item id is allowed in a mod building of {@code owner}. */
    public static boolean itemAllowed(String owner, Identifier item) {
        String ns = item.getNamespace();
        return ns.equals(owner) || CORE.equals(ns) || OWN.equals(ns);
    }

    /**
     * Whether an {@code upgrade_to} that resolves to no blueprint is an expected absence: the target lies in
     * another namespace than its owner's, and that namespace is either not a loaded mod or ships no blueprints
     * at all (an older version, or the content was removed by a datapack). Such a building simply has no
     * upgrade, and the content load says so quietly. A missing target inside the owner's own namespace, or in
     * a loaded mod that does ship blueprints, is still a mistake worth a warning.
     *
     * @param owner                  the blueprint that names the upgrade
     * @param target                 the {@code upgrade_to} that did not resolve
     * @param modLoaded              answers whether a mod with this id is loaded
     * @param namespacesWithBlueprints the namespaces at least one loaded blueprint has
     */
    public static boolean absentOptionalTarget(Identifier owner, Identifier target, Predicate<String> modLoaded,
            Set<String> namespacesWithBlueprints) {
        String ns = target.getNamespace();
        if (ns.equals(owner.getNamespace())) {
            return false;
        }
        return !modLoaded.test(ns) || !namespacesWithBlueprints.contains(ns);
    }

    /** Whether a material tag id is allowed in a mod building of {@code owner}. */
    public static boolean tagAllowed(String owner, Identifier tag) {
        String ns = tag.getNamespace();
        return ns.equals(owner) || CORE.equals(ns) || ECOSYSTEM_TAGS.equals(ns);
    }

    /**
     * The block id a palette entry names ({@code "ns:block[prop=value]"} or a bare {@code "block"}, which is
     * vanilla), or {@code null} when it names none that parses.
     */
    @Nullable
    public static Identifier paletteBlock(@Nullable String text) {
        BlockStateText.Parts parts = BlockStateText.split(text);
        if (parts == null) {
            return null;
        }
        // Identifiers are lower case; an upper-case id is not one, whatever the game would make of it.
        String id = parts.blockId();
        return id.toLowerCase(Locale.ROOT).equals(id) ? Identifier.tryParse(id) : null;
    }

    /**
     * Why {@code blueprint} breaks the purity rule for a mod building, naming the first offending id, or
     * {@code null} when it keeps it. The checks run in a fixed order (stage, materials present, palette by key,
     * materials in order, upgrade) so the reason is the same on every server. The blueprint's own namespace
     * is the owner.
     */
    @Nullable
    public static String violation(Blueprint blueprint) {
        String owner = blueprint.id().getNamespace();
        if (blueprint.starter()) {
            return "is a mod building and may not be one of the Starter Works (stage founding): "
                    + "a colony must never need a removable mod to get started";
        }
        if (blueprint.materials().isEmpty()) {
            return "is a mod building and lists no materials: it is built only from colony storage";
        }
        List<Character> keys = new ArrayList<>(blueprint.palette().keySet());
        keys.sort(Character::compare);
        for (Character key : keys) {
            String text = blueprint.palette().get(key);
            Identifier block = paletteBlock(text);
            if (block == null) {
                return "is a mod building and its palette entry '" + key + "' names no block";
            }
            if (!blockAllowed(owner, block)) {
                return "is a mod building and places " + block + ", which is not " + owner + ", " + CORE
                        + " or " + OWN + " (mod buildings use only their own, Neroland Core and NeroColonies blocks)";
            }
        }
        for (ItemTarget material : blueprint.materials()) {
            if (material.item().isPresent() && !itemAllowed(owner, material.item().get())) {
                return "is a mod building and lists material " + material.label() + ", which is not "
                        + owner + ", " + CORE + " or " + OWN;
            }
            if (material.tag().isPresent() && !tagAllowed(owner, material.tag().get())) {
                return "is a mod building and lists material tag " + material.label()
                        + ", which is not in " + owner + ", " + CORE + " or " + ECOSYSTEM_TAGS;
            }
        }
        Identifier next = blueprint.upgradeTo().orElse(null);
        if (next != null && !next.getNamespace().equals(owner)) {
            return "is a mod building and upgrades to " + next + ", outside its own namespace";
        }
        return null;
    }

    /** {@link #violation} as a yes/no. */
    public static boolean pure(Blueprint blueprint) {
        return violation(blueprint) == null;
    }
}
