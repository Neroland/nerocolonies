package za.co.neroland.nerocolonies.entity.ai.profession;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Shearable;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.ColonyWorkSites;
import za.co.neroland.nerocolonies.colony.PenRules;
import za.co.neroland.nerocolonies.colony.WorkSiteWork;
import za.co.neroland.nerocolonies.colony.WorkSites;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;

/**
 * The <b>Rancher</b>: works at the Beastkeeper's building, in the same animal pen, and never kills
 * anything. Each call it does one of these, in order:
 *
 * <ol>
 *   <li>carries on walking a load to a Storage Crate or Colony Depot ({@link GoodsWork});</li>
 *   <li>gathers what lies in the pen (wool, eggs, feathers) into its pocket, or straight into storage with
 *       goods on foot off. While a Rancher works at a building, its Beastkeepers leave gathering to it;</li>
 *   <li>shears one grown sheep that is ready (the wool falls in the pen and is gathered next);</li>
 *   <li>milks one grown cow, at most once per {@value PenRules#MILK_COOLDOWN} ticks, when colony storage
 *       holds an empty bucket: the bucket comes out of storage and a milk bucket goes back in.</li>
 * </ol>
 *
 * <p>Only animals the colony may handle are tended ({@link PenRules#mayTend}). The Rancher works over the
 * fence and never goes into the pen. Gathering, shearing and milking count as productive work. With no
 * whole pen at its building (pens off, not fenced yet) it stands at its post and the trade's modest
 * rolled output applies.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped. The last milking time is session memory only.
 */
final class RanchWork {

    private RanchWork() {
    }

    static boolean work(ServerLevel level, ColonistEntity neran, Colony colony, ProfessionDefinition profession,
            BlockPos anchor) {
        Boolean trip = GoodsWork.carryOn(level, neran, colony, false);
        if (trip != null) {
            return trip;
        }
        ColonyWorkSites.Site site = pen(level, colony, anchor);
        if (site == null) {
            return GoodsWork.idle(level, neran, colony, anchor, profession.workRadius());
        }
        long now = level.getGameTime();
        ItemEntity drop = firstDrop(level, colony, site);
        if (drop != null) {
            if (!PenWork.overFence(neran, site, drop)) {
                return false;
            }
            WorkSupport.strike(neran, drop.blockPosition());
            gather(level, colony, neran, site);
            neran.workMemory().markProductive(now);
            return true;
        }
        List<Animal> sheep = new ArrayList<>();
        List<Animal> cows = new ArrayList<>();
        for (Animal animal : level.getEntitiesOfClass(Animal.class, PenWork.activeBox(site),
                a -> a.isAlive() && PenWork.insidePen(site, a.blockPosition()))) {
            if (!PenRules.mayTend(PenWork.facts(animal), animal.isBaby())) {
                continue;
            }
            if (isKind(animal, "sheep") && animal instanceof Shearable shearable
                    && shearable.readyForShearing()) {
                sheep.add(animal);
            } else if (isKind(animal, "cow")) {
                cows.add(animal);
            }
        }
        if (!sheep.isEmpty()) {
            Animal target = sheep.get(0);
            if (!PenWork.overFence(neran, site, target)) {
                return false;
            }
            WorkSupport.strike(neran, target.blockPosition());
            shear(level, (Shearable) target);
            neran.workMemory().markProductive(now);
            return true;
        }
        WorkMemory memory = neran.workMemory();
        if (!cows.isEmpty() && PenRules.milkDue(memory.lastMilk, now)
                && WorkSupport.stored(level.getServer(), colony, "bucket") > 0) {
            Animal cow = cows.get(0);
            if (!PenWork.overFence(neran, site, cow)) {
                return false;
            }
            if (!ColonyStorage.consume(level.getServer(), colony.colonyId(), List.of(WorkSupport.target("bucket", 1)))) {
                return false;
            }
            WorkSupport.strike(neran, cow.blockPosition());
            WorkSupport.store(level, colony, new ItemStack(Items.MILK_BUCKET), neran.blockPosition());
            memory.lastMilk = now;
            memory.markProductive(now);
            return true;
        }
        Boolean idle = GoodsWork.carryOn(level, neran, colony, true);
        if (idle != null) {
            return idle;
        }
        return WorkSupport.atPost(neran, WorkSiteWork.penCentre(site), site.activeSide() / 2 + 4)
                || WorkSupport.atPost(neran, anchor, profession.workRadius());
    }

    /** The building's pen, if it has one and its ring is whole; the Rancher never sites or fences one. */
    @Nullable
    private static ColonyWorkSites.Site pen(ServerLevel level, Colony colony, BlockPos anchor) {
        if (!WorkSiteWork.pensEnabled(level, colony)) {
            return null;
        }
        WorkSiteWork.Owner owner = WorkSiteWork.ownerOf(level, colony, anchor);
        if (owner == null) {
            return null;
        }
        ColonyWorkSites.Site site = WorkSiteWork.siteFor(level, colony, WorkSites.PEN, owner);
        if (site == null || !level.isLoaded(WorkSiteWork.penCentre(site))
                || !WorkSiteWork.ringWhole(level, colony, site)) {
            return null;
        }
        return site;
    }

    @Nullable
    private static ItemEntity firstDrop(ServerLevel level, Colony colony, ColonyWorkSites.Site site) {
        List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, PenWork.activeBox(site),
                e -> e.isAlive() && PenWork.insidePen(site, e.blockPosition()) && colony.contains(e.blockPosition()));
        return drops.isEmpty() ? null : drops.get(0);
    }

    /** Everything lying in the pen goes into the pocket (goods on foot), else straight to storage. */
    private static void gather(ServerLevel level, Colony colony, ColonistEntity neran, ColonyWorkSites.Site site) {
        if (!GoodsWork.onFoot(level, colony)) {
            PenWork.gatherDrops(level, colony, site);
            return;
        }
        for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class, PenWork.activeBox(site),
                e -> e.isAlive() && PenWork.insidePen(site, e.blockPosition()) && colony.contains(e.blockPosition()))) {
            ItemStack stack = drop.getItem().copy();
            drop.discard();
            GoodsWork.pocket(level, colony, neran, List.of(stack), drop.blockPosition());
        }
    }

    /** Shears a sheep; the wool drops in the pen as with a player's shears. */
    private static void shear(ServerLevel level, Shearable sheep) {
        //? if >=1.21.2 {
        sheep.shear(level, SoundSource.NEUTRAL, new ItemStack(Items.SHEARS));
        //?} else {
        /*sheep.shear(SoundSource.NEUTRAL);
        *///?}
    }

    /** Whether the animal is the vanilla kind with this id path (version-independent). */
    private static boolean isKind(Animal animal, String path) {
        var id = BuiltInRegistries.ENTITY_TYPE.getKey(animal.getType());
        return "minecraft".equals(id.getNamespace()) && path.equals(id.getPath());
    }
}
