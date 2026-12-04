package za.co.neroland.nerocolonies.entity.ai.profession;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyDefence;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.ColonyStores;
import za.co.neroland.nerocolonies.colony.ColonyWorkSites;
import za.co.neroland.nerocolonies.colony.PenRules;
import za.co.neroland.nerocolonies.colony.Population;
import za.co.neroland.nerocolonies.colony.WorkSiteWork;
import za.co.neroland.nerocolonies.colony.WorkSites;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.NeranStatus;

/**
 * The Beastkeeper's <b>animal pen</b>: a work site of kind {@code pen} that belongs to its building (see
 * {@code colony/WorkSites} and {@code colony/WorkSiteWork}). The Beastkeeper fences it (one closed gate in
 * the ring), then, once the ring is whole, does four kinds of real work, in this order:
 *
 * <ol>
 *   <li><b>Gathering</b> what lies in the pen (eggs, wool, drops) into colony storage, unless a Rancher
 *       works at the same building (gathering is then the Rancher's, see {@link RanchWork}).</li>
 *   <li><b>Culling</b> (with {@code penCulling} on): when a kind is over the pen's cap, one grown animal of
 *       it is killed by the Beastkeeper, never a young one, a named one, or the last two grown ones. Its
 *       drops are gathered on the next calls.</li>
 *   <li><b>Breeding</b> two grown animals of a kind inside the pen on food from storage, while the kind is
 *       under the cap (young included).</li>
 *   <li><b>Herding</b>: one animal at a time, a kind in {@code nerocolonies:penned} that is outside the
 *       pen but inside the claim and within the trade's range of the pen, is driven to the gate and in. The
 *       Beastkeeper walks behind it and the animal is steered by its own navigation: nothing is ever
 *       teleported. The colony's own gate is opened only while the herded animal is within
 *       {@value PenRules#GATE_REACH} blocks of it, and shut as soon as it is not, and whenever the herd ends
 *       or is given up.</li>
 * </ol>
 *
 * <p>Only animals the colony may handle are touched ({@link PenRules.Animal#handled()}): a penned kind,
 * nobody's pet (an untamed, ownerless tamable animal is fine; a tame or owned one never is), not a guardian,
 * not on a lead, not named and not ridden. The pen never tames an animal or sets an owner: breeding puts a
 * pair in love with no player cause ({@code setInLove(null)}). A handled animal standing inside a whole pen
 * is marked persistent (vanilla {@code Mob#setPersistenceRequired}) so it does not despawn out of the pen;
 * that is a flag on the animal and nothing else. A Farmer breeds in the colony's
 * nearest pen too, when there is one; without a pen both trades breed as before (see {@link BreedWork}).
 * Every piece of work here counts as productive work. Shearing and milking are the Rancher's.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped. The herd in progress is session memory only.
 */
public final class PenWork {

    /** The kinds of animal a pen keeps. Datapack-overridable. */
    public static final TagKey<EntityType<?>> PENNED = TagKey.create(Registries.ENTITY_TYPE,
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "penned"));

    /** A herd taking longer than this (ticks) is given up. */
    static final long HERD_TIMEOUT = 1200L;

    /** How far (blocks) the Neran may work into the pen from outside its fence. */
    private static final double OVER_FENCE_SQR = 64.0D;

    /** A Farmer breeds in a pen whose centre is within this many blocks of its workplace. */
    private static final int FARMER_PEN_RANGE = 48;

    /** Damage dealt by a cull: more than any penned animal's health. */
    private static final float CULL_DAMAGE = 1000.0F;

    private PenWork() {
    }

    // --- the Beastkeeper --------------------------------------------------------

    /**
     * The Beastkeeper's pen work.
     *
     * @return the work result, or null when it has no pen (pens off, no building, no ground yet), so the
     *         caller breeds the old way
     */
    @Nullable
    static Boolean beastkeeper(ServerLevel level, ColonistEntity neran, Colony colony, ProfessionDefinition profession,
            BlockPos anchor) {
        if (!WorkSiteWork.pensEnabled(level, colony)) {
            release(level, neran, colony);
            return null;
        }
        WorkSiteWork.Owner owner = WorkSiteWork.ownerOf(level, colony, anchor);
        if (owner == null) {
            release(level, neran, colony);
            return null;
        }
        WorkMemory memory = neran.workMemory();
        ColonyWorkSites.Site site = WorkSiteWork.siteFor(level, colony, WorkSites.PEN, owner);
        if (site == null) {
            site = WorkSiteWork.search(level, colony, WorkSites.PEN, owner, memory.siteSearch,
                    candidate -> WorkSiteWork.goodPen(level, colony, candidate));
            if (site == null) {
                return null;
            }
        }
        WorkSiteWork.refresh(level, colony, site, owner);
        BlockPos gate = WorkSiteWork.penGate(level, colony, site, owner);
        if (gate == null || !WorkSiteWork.ringWhole(level, colony, site)) {
            release(level, neran, colony);
            if (SiteDressing.dress(level, neran, colony, site, owner)) {
                return true;
            }
            return null; // not a pen yet (nothing in store to fence it with): breed the old way meanwhile
        }
        if (memory.herded != null) {
            return herd(level, neran, colony, site, gate);
        }
        WorkSiteWork.setGateOpen(level, colony, gate, false); // nobody is being herded: shut
        long now = level.getGameTime();
        int cap = WorkSites.penCap(site.level());
        if (!rancherAt(level, colony, anchor) && gatherDrops(level, colony, site)) {
            memory.markProductive(now);
            return true;
        }
        Map<EntityType<?>, List<Animal>> inside = penned(level, site);
        if (NeroColoniesConfig.PEN_CULLING.get()) {
            Animal surplus = surplus(inside, cap);
            if (surplus != null) {
                return cull(level, neran, site, surplus);
            }
        }
        Boolean bred = breedIn(level, neran, colony, site, inside, cap);
        if (bred != null) {
            return bred;
        }
        Animal stray = stray(level, colony, site, inside, cap, profession.workRadius());
        if (stray != null) {
            memory.herded = stray.getUUID();
            memory.herdStartedAt = now;
            memory.penGate = gate.immutable();
            return herd(level, neran, colony, site, gate);
        }
        // Nothing to do: dress the pen if it still wants lights, else stand by it.
        if (SiteDressing.dress(level, neran, colony, site, owner)) {
            return true;
        }
        BlockPos centre = WorkSiteWork.penCentre(site);
        return WorkSupport.atPost(neran, centre, site.activeSide() / 2 + 4)
                || WorkSupport.atPost(neran, anchor, profession.workRadius());
    }

    // --- herding -----------------------------------------------------------------

    private static boolean herd(ServerLevel level, ColonistEntity neran, Colony colony, ColonyWorkSites.Site site,
            BlockPos gate) {
        WorkMemory memory = neran.workMemory();
        long now = level.getGameTime();
        Entity entity = memory.herded == null ? null : level.getEntity(memory.herded);
        if (!(entity instanceof Animal animal) || !animal.isAlive() || !handled(animal)
                || now < memory.herdStartedAt || now - memory.herdStartedAt > HERD_TIMEOUT
                || !colony.contains(animal.blockPosition())) {
            release(level, neran, colony); // gone, no longer ours to handle, or it took too long
            return false;
        }
        if (insidePen(site, animal.blockPosition())) {
            animal.setPersistenceRequired(); // penned now: never despawned out of the pen
            release(level, neran, colony); // in: the gate shuts behind it
            memory.markProductive(now);
            return true;
        }
        neran.setStatus(NeranStatus.HERDING);
        double toGate = animal.blockPosition().distSqr(gate);
        boolean open = PenRules.gateOpen(true, toGate);
        if (open) {
            WorkSiteWork.setGateOpen(level, colony, gate, true);
        } else if (!WorkSupport.occupied(level, gate)) {
            WorkSiteWork.setGateOpen(level, colony, gate, false);
        }
        // The Neran walks behind the animal (on the far side from the gate) and the animal is driven on.
        int[] out = outward(site, gate);
        BlockPos front = gate.offset(out[0], 0, out[1]);
        double dx = animal.getX() - (front.getX() + 0.5D);
        double dz = animal.getZ() - (front.getZ() + 0.5D);
        double length = Math.max(0.5D, Math.sqrt(dx * dx + dz * dz));
        BlockPos behind = BlockPos.containing(animal.getX() + dx / length * 2.0D, animal.getY(),
                animal.getZ() + dz / length * 2.0D);
        if (!colony.contains(behind)) {
            behind = animal.blockPosition();
        }
        boolean close = WorkSupport.reach(neran, behind, 9.0D);
        if (close || neran.distanceToSqr(animal) <= 25.0D) {
            BlockPos goal = open ? WorkSiteWork.penCentre(site).above() : front;
            animal.getNavigation().moveTo(goal.getX() + 0.5D, goal.getY(), goal.getZ() + 0.5D, 1.0D);
        }
        return false;
    }

    /**
     * Ends any herd this Neran has under way and shuts the pen gate it was using. Called when the herd ends,
     * when the work goal stops, and when the Neran dies or leaves, so a gate is never left open.
     */
    public static void release(ServerLevel level, ColonistEntity neran, @Nullable Colony colony) {
        WorkMemory memory = neran.workMemory();
        BlockPos gate = memory.penGate;
        memory.herded = null;
        memory.herdStartedAt = 0L;
        memory.penGate = null;
        if (gate != null && colony != null && level.dimension().equals(colony.dimension()) && level.isLoaded(gate)) {
            WorkSiteWork.setGateOpen(level, colony, gate, false);
        }
        if (neran.status() == NeranStatus.HERDING) {
            neran.setStatus(NeranStatus.WORKING);
        }
    }

    /** The nearest handled animal of a kind under the cap, outside the pen, in the claim and in range, or null. */
    @Nullable
    private static Animal stray(ServerLevel level, Colony colony, ColonyWorkSites.Site site,
            Map<EntityType<?>, List<Animal>> inside, int cap, int workRadius) {
        BlockPos centre = WorkSiteWork.penCentre(site);
        int range = workRadius + site.activeSide() / 2 + 1;
        Animal best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Animal animal : level.getEntitiesOfClass(Animal.class, new AABB(centre).inflate(range, 6, range),
                Animal::isAlive)) {
            BlockPos pos = animal.blockPosition();
            List<Animal> kind = inside.get(animal.getType());
            boolean inRange = Math.abs(pos.getX() - centre.getX()) <= range
                    && Math.abs(pos.getZ() - centre.getZ()) <= range;
            if (!PenRules.mayHerd(facts(animal), colony.contains(pos), insidePen(site, pos), inRange,
                    kind == null ? 0 : kind.size(), cap)) {
                continue;
            }
            double distance = pos.distSqr(centre);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = animal;
            }
        }
        return best;
    }

    /** The outward step from a pen's gate column (one of the four directions). */
    private static int[] outward(ColonyWorkSites.Site site, BlockPos gate) {
        BlockPos corner = WorkSiteWork.activeCorner(site);
        int side = site.activeSide();
        int gx = gate.getX() - corner.getX();
        int gz = gate.getZ() - corner.getZ();
        if (gx < 0) {
            return new int[] {-1, 0};
        }
        if (gx >= side) {
            return new int[] {1, 0};
        }
        return gz < 0 ? new int[] {0, -1} : new int[] {0, 1};
    }

    // --- inside the pen ------------------------------------------------------------

    /** The handled animals standing inside the pen's active area, by kind. */
    private static Map<EntityType<?>, List<Animal>> penned(ServerLevel level, ColonyWorkSites.Site site) {
        Map<EntityType<?>, List<Animal>> out = new HashMap<>();
        for (Animal animal : level.getEntitiesOfClass(Animal.class, activeBox(site),
                a -> a.isAlive() && insidePen(site, a.blockPosition()) && handled(a))) {
            if (!animal.isPersistenceRequired()) {
                animal.setPersistenceRequired(); // kept in the pen: never despawned out of it
            }
            out.computeIfAbsent(animal.getType(), key -> new ArrayList<>()).add(animal);
        }
        return out;
    }

    /** One grown animal of a kind that is over the cap and may lose one, or null. */
    @Nullable
    private static Animal surplus(Map<EntityType<?>, List<Animal>> inside, int cap) {
        for (List<Animal> kind : inside.values()) {
            int young = 0;
            List<Animal> adults = new ArrayList<>();
            for (Animal animal : kind) {
                if (animal.isBaby()) {
                    young++;
                } else {
                    adults.add(animal);
                }
            }
            if (!PenRules.cullDue(adults.size(), young, cap)) {
                continue;
            }
            for (Animal animal : adults) {
                if (PenRules.mayCull(facts(animal), animal.isBaby())) {
                    return animal;
                }
            }
        }
        return null;
    }

    private static boolean cull(ServerLevel level, ColonistEntity neran, ColonyWorkSites.Site site, Animal animal) {
        if (!overFence(neran, site, animal)) {
            return false;
        }
        WorkSupport.strike(neran, animal.blockPosition());
        //? if >=1.21.2 {
        animal.hurtServer(level, neran.damageSources().mobAttack(neran), CULL_DAMAGE);
        //?} else {
        /*animal.hurt(neran.damageSources().mobAttack(neran), CULL_DAMAGE);
        *///?}
        neran.workMemory().markProductive(level.getGameTime());
        return true;
    }

    /**
     * Breeds a pair inside the pen when a kind is under the cap and storage has its food.
     *
     * @return the work result (true when fed, false while walking), or null when no pair is ready
     */
    @Nullable
    private static Boolean breedIn(ServerLevel level, ColonistEntity neran, Colony colony, ColonyWorkSites.Site site,
            Map<EntityType<?>, List<Animal>> inside, int cap) {
        for (List<Animal> kind : inside.values()) {
            if (!PenRules.mayBreed(kind.size(), cap)) {
                continue;
            }
            List<Animal> ready = new ArrayList<>();
            for (Animal animal : kind) {
                if (!animal.isBaby() && animal.getAge() == 0 && animal.canFallInLove()) {
                    ready.add(animal);
                }
            }
            if (ready.size() < 2) {
                continue;
            }
            Identifier food = storedFood(level, colony, ready.get(0));
            if (food == null) {
                continue;
            }
            if (!overFence(neran, site, ready.get(0))) {
                return false;
            }
            if (!ColonyStorage.consume(level.getServer(), colony.colonyId(),
                    List.of(new ItemTarget(Optional.of(food), Optional.empty(), 2)))) {
                return null;
            }
            WorkSupport.strike(neran, ready.get(0).blockPosition());
            ready.get(0).setInLove(null);
            ready.get(1).setInLove(null);
            neran.workMemory().markProductive(level.getGameTime());
            return true;
        }
        return null;
    }

    /** Puts every item lying in the pen into colony storage. Returns whether anything was taken. */
    static boolean gatherDrops(ServerLevel level, Colony colony, ColonyWorkSites.Site site) {
        boolean took = false;
        for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class, activeBox(site),
                e -> e.isAlive() && insidePen(site, e.blockPosition()) && colony.contains(e.blockPosition()))) {
            ItemStack stack = drop.getItem();
            int left = ColonyStorage.insert(level.getServer(), colony.colonyId(), stack.copy(),
                    WorkSupport.slots(level, colony));
            if (left <= 0) {
                drop.discard();
                took = true;
            } else if (left < stack.getCount()) {
                drop.setItem(stack.copyWithCount(left));
                took = true;
            }
        }
        return took;
    }

    // --- the Farmer ------------------------------------------------------------------

    /**
     * A Farmer's breeding round: in the colony's nearest whole pen within {@value #FARMER_PEN_RANGE} blocks of
     * its workplace when there is one.
     *
     * @return the work result, or null when there is no such pen (the Farmer breeds the old way)
     */
    @Nullable
    static Boolean farmer(ServerLevel level, ColonistEntity neran, Colony colony, BlockPos anchor) {
        if (!WorkSiteWork.pensEnabled(level, colony)) {
            return null;
        }
        List<ColonyWorkSites.Site> sites = ColonyWorkSites.get(level.getServer()).peek(colony.colonyId());
        if (sites == null) {
            return null;
        }
        ColonyWorkSites.Site best = null;
        double bestDistance = (double) FARMER_PEN_RANGE * FARMER_PEN_RANGE;
        for (ColonyWorkSites.Site site : sites) {
            if (!WorkSites.PEN.equals(site.kind())) {
                continue;
            }
            double distance = WorkSiteWork.penCentre(site).distSqr(anchor);
            if (distance <= bestDistance && level.isLoaded(WorkSiteWork.penCentre(site))
                    && WorkSiteWork.ringWhole(level, colony, site)) {
                bestDistance = distance;
                best = site;
            }
        }
        if (best == null) {
            return null;
        }
        Boolean bred = breedIn(level, neran, colony, best, penned(level, best), WorkSites.penCap(best.level()));
        return bred == null ? Boolean.FALSE : bred;
    }

    // --- shared ------------------------------------------------------------------------

    /** The facts about an animal that decide whether the colony may handle it. */
    static PenRules.Animal facts(Animal animal) {
        return new PenRules.Animal(pennedKind(animal), claimedPet(animal),
                ColonyDefence.isGuardian(animal), animal.isLeashed(), animal.hasCustomName(), animal.isVehicle());
    }

    /** Whether the animal's kind is in {@code nerocolonies:penned}. */
    static boolean pennedKind(Animal animal) {
        return BuiltInRegistries.ENTITY_TYPE.wrapAsHolder(animal.getType()).is(PENNED);
    }

    /** Whether the animal is somebody's pet: a tamable animal that is tame or has an owner ({@link PenRules#claimedPet}). */
    static boolean claimedPet(Animal animal) {
        if (!(animal instanceof TamableAnimal tamable)) {
            return false;
        }
        //? if >=1.21.5 {
        boolean owned = tamable.getOwnerReference() != null;
        //?} else {
        /*boolean owned = tamable.getOwnerUUID() != null;
        *///?}
        return PenRules.claimedPet(true, tamable.isTame(), owned);
    }

    private static boolean handled(Animal animal) {
        return facts(animal).handled();
    }

    /** Whether a position lies inside the pen: its active area, at about the pen's ground height. */
    static boolean insidePen(ColonyWorkSites.Site site, BlockPos pos) {
        int y = site.reserve().origin().getY();
        return WorkSiteWork.insideActive(site, pos.getX(), pos.getZ()) && pos.getY() >= y - 1 && pos.getY() <= y + 3;
    }

    /** The box over the pen's active area. */
    static AABB activeBox(ColonyWorkSites.Site site) {
        BlockPos corner = WorkSiteWork.activeCorner(site);
        int side = site.activeSide();
        return new AABB(corner.getX(), corner.getY() - 1, corner.getZ(), corner.getX() + side, corner.getY() + 4,
                corner.getZ() + side);
    }

    /**
     * Walks the Neran to the outside of the fence nearest {@code animal} (an animal or an item lying in the
     * pen); true once it stands there with it within reach over the fence. The Neran never goes into the pen.
     */
    static boolean overFence(ColonistEntity neran, ColonyWorkSites.Site site, Entity animal) {
        BlockPos corner = WorkSiteWork.activeCorner(site);
        int side = site.activeSide();
        int ax = Math.max(0, Math.min(side - 1, animal.blockPosition().getX() - corner.getX()));
        int az = Math.max(0, Math.min(side - 1, animal.blockPosition().getZ() - corner.getZ()));
        int west = ax;
        int east = side - 1 - ax;
        int north = az;
        int south = side - 1 - az;
        int least = Math.min(Math.min(west, east), Math.min(north, south));
        int sx = ax;
        int sz = az;
        if (least == west) {
            sx = -2;
        } else if (least == east) {
            sx = side + 1;
        } else if (least == north) {
            sz = -2;
        } else {
            sz = side + 1;
        }
        BlockPos stand = new BlockPos(corner.getX() + sx, site.reserve().origin().getY() + 1, corner.getZ() + sz);
        if (!WorkSupport.reach(neran, stand, 4.0D)) {
            return false;
        }
        neran.getLookControl().setLookAt(animal);
        return neran.distanceToSqr(animal) <= OVER_FENCE_SQR;
    }

    /** The Rancher's behaviour id: a Rancher working at a building takes over gathering in its pen. */
    static final Identifier RANCHER = Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "rancher");

    /** Whether a Neran of this colony with the Rancher's behaviour is assigned to the building at {@code anchor}. */
    static boolean rancherAt(ServerLevel level, Colony colony, BlockPos anchor) {
        for (ColonistEntity other : Population.colonistsOf(level, colony)) {
            ProfessionDefinition trade = other.profession();
            if (trade != null && RANCHER.equals(trade.behaviour()) && anchor.equals(other.jobStationPos())) {
                return true;
            }
        }
        return false;
    }

    /** Whether {@code pos} lies inside any of the colony's animal pens (a Porter leaves those items alone). */
    static boolean inAnyPen(ServerLevel level, Colony colony, BlockPos pos) {
        List<ColonyWorkSites.Site> sites = ColonyWorkSites.get(level.getServer()).peek(colony.colonyId());
        if (sites == null) {
            return false;
        }
        for (ColonyWorkSites.Site site : sites) {
            if (WorkSites.PEN.equals(site.kind()) && insidePen(site, pos)) {
                return true;
            }
        }
        return false;
    }

    /** An item in colony storage this animal breeds on, with at least two in stock. */
    @Nullable
    private static Identifier storedFood(ServerLevel level, Colony colony, Animal animal) {
        ColonyStores.Store store = ColonyStores.get(level.getServer()).peek(colony.colonyId());
        if (store == null) {
            return null;
        }
        Map<Identifier, Integer> counts = new HashMap<>();
        for (ItemStack stack : store.storage()) {
            if (!stack.isEmpty() && animal.isFood(stack)) {
                Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
                if (counts.merge(id, stack.getCount(), Integer::sum) >= 2) {
                    return id;
                }
            }
        }
        return null;
    }
}
