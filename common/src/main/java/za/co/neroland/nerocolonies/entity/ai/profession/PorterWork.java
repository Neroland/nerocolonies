package za.co.neroland.nerocolonies.entity.ai.profession;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.Population;
import za.co.neroland.nerocolonies.colony.streets.Streets;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;

/**
 * The <b>Porter</b>, from the Hauler's Depot: keeps the claim tidy and the gatherers gathering. Each call it
 * does one of these, in order:
 *
 * <ol>
 *   <li>carries on walking its load to the nearest Storage Crate or Colony Depot ({@link GoodsWork});</li>
 *   <li>loads the Trade Dock for the colony's trade lanes, a stack at a time ({@link DockWork});</li>
 *   <li>takes over the load of a Miner, Farmer or Forester of its colony that carries
 *       {@value CarryRules#RELIEVE_LOAD} or more items on foot and is not already walking them in
 *       ({@link CarryRules#relieve}): it walks to the gatherer and the stacks move into its own pocket
 *       exactly (what does not fit stays with the gatherer), never the gatherer's own tool;</li>
 *   <li>picks up one loose item lying in the claim within its work radius, when
 *       {@link CarryRules#mayPickUp} allows it: lain at least {@value CarryRules#PICKUP_AGE} ticks, not in an
 *       animal pen, not in the gallery sandbox, and no player within {@value CarryRules#PLAYER_CLEARANCE}
 *       blocks of it (counted by a box query around the item, never a nearest-player lookup);</li>
 *   <li>with nothing else to do, walks what it carries to storage, or stands at its post.</li>
 * </ol>
 *
 * <p>In a colony with wide streets it pushes a handcart (since 2.0.0) and carries up to
 * {@value CarryRules#CART_LOAD} items, or {@value CarryRules#CART_STACKS} stacks for the Trade Dock, in one trip.
 * The cart is a picture: the goods are in the Porter's own pocket.
 *
 * <p>Goods only ever move: a picked-up stack goes into the pocket, overflow straight to storage. Picking up
 * and taking over count as productive work. With {@code porterEnabled} off it stands at its post. With goods
 * on foot off (or no box standing) a picked-up item goes straight into storage and no load is taken over.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped is read or kept: a player's presence near an item
 * is a yes/no for that one call.
 */
final class PorterWork {

    /** The gatherer trades whose loads a Porter takes over. */
    private static final List<Identifier> GATHERERS = List.of(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "miner"),
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "farmer"),
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "forester"));

    private static final Identifier PORTER = Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "porter");

    private PorterWork() {
    }

    /** Whether this Neran is a Porter with a handcart: its colony has wide streets and handcarts are on. */
    static boolean cart(ServerLevel level, ColonistEntity neran, @Nullable Colony colony) {
        ProfessionDefinition trade = neran.profession();
        return colony != null && trade != null && PORTER.equals(trade.behaviour())
                && Streets.handcarts(level.getServer(), colony.colonyId());
    }

    static boolean work(ServerLevel level, ColonistEntity neran, Colony colony, ProfessionDefinition profession,
            BlockPos anchor) {
        if (!NeroColoniesConfig.PORTER_ENABLED.get()) {
            return GoodsWork.idle(level, neran, colony, anchor, profession.workRadius());
        }
        Boolean trip = GoodsWork.carryOn(level, neran, colony, false);
        if (trip != null) {
            return trip;
        }
        Boolean dock = DockWork.carryOn(level, neran, colony);
        if (dock != null) {
            return dock;
        }
        long now = level.getGameTime();
        if (GoodsWork.onFoot(level, colony)) {
            ColonistEntity loaded = loadedGatherer(level, neran, colony);
            if (loaded != null) {
                if (!WorkSupport.reach(neran, loaded.blockPosition())) {
                    return false;
                }
                if (takeOver(level, neran, colony, loaded)) {
                    neran.workMemory().markProductive(now);
                    return true;
                }
            }
        }
        ItemEntity loose = looseItem(level, colony, anchor, profession.workRadius());
        if (loose != null) {
            if (!WorkSupport.reach(neran, loose.blockPosition())) {
                return false;
            }
            ItemStack stack = loose.getItem().copy();
            BlockPos at = loose.blockPosition();
            loose.discard();
            WorkSupport.strike(neran, at);
            if (GoodsWork.onFoot(level, colony)) {
                GoodsWork.pocket(level, colony, neran, List.of(stack), at);
            } else {
                WorkSupport.store(level, colony, stack, at);
            }
            neran.workMemory().markProductive(now);
            return true;
        }
        return GoodsWork.idle(level, neran, colony, anchor, profession.workRadius());
    }

    /** The nearest Miner, Farmer or Forester of this colony whose load a Porter should take over, or null. */
    @Nullable
    private static ColonistEntity loadedGatherer(ServerLevel level, ColonistEntity porter, Colony colony) {
        ColonistEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (ColonistEntity other : Population.colonistsOf(level, colony)) {
            if (other == porter || other.level() != level) {
                continue;
            }
            ProfessionDefinition trade = other.profession();
            if (trade == null || !GATHERERS.contains(trade.behaviour())) {
                continue;
            }
            WorkMemory memory = other.workMemory();
            boolean goodsOnly = memory.carry == WorkMemory.Carry.GOODS;
            if (!CarryRules.relieve(GoodsWork.carried(other), goodsOnly, memory.goodsTrip)
                    || !colony.contains(other.blockPosition())) {
                continue;
            }
            double distance = other.distanceToSqr(porter);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = other;
            }
        }
        return best;
    }

    /**
     * Moves the gatherer's carried stacks (not its tool) into the Porter's pocket, exactly: what does not fit
     * stays where it was.
     *
     * @return whether anything moved
     */
    private static boolean takeOver(ServerLevel level, ColonistEntity porter, Colony colony, ColonistEntity gatherer) {
        boolean moved = false;
        for (int i = 0; i < gatherer.inventory().getContainerSize(); i++) {
            ItemStack stack = gatherer.inventory().getItem(i);
            if (stack.isEmpty() || WorkSupport.isOwnTool(gatherer, stack)) {
                continue;
            }
            ItemStack rest = porter.inventory().addItem(stack.copy());
            if (rest.getCount() != stack.getCount()) {
                moved = true;
                gatherer.inventory().setItem(i, rest);
            }
        }
        if (!moved) {
            return false;
        }
        WorkMemory theirs = gatherer.workMemory();
        if (!WorkSupport.carrying(gatherer)) {
            theirs.carry = WorkMemory.Carry.NONE;
            theirs.goodsTrip = false;
            theirs.goodsStall = 0;
            theirs.goodsLast = null;
        }
        WorkSupport.showCarried(gatherer);
        porter.workMemory().carry = WorkMemory.Carry.GOODS;
        WorkSupport.showCarried(porter);
        WorkSupport.strike(porter, gatherer.blockPosition());
        return true;
    }

    /** One loose item near the Porter's post that it may pick up, nearest the post first, or null. */
    @Nullable
    private static ItemEntity looseItem(ServerLevel level, Colony colony, BlockPos anchor, int radius) {
        boolean sandbox = ColonyLife.isSandbox(level.getServer(), colony.colonyId());
        ItemEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(anchor).inflate(radius, 8, radius),
                ItemEntity::isAlive)) {
            BlockPos pos = item.blockPosition();
            double distance = pos.distSqr(anchor);
            if (distance >= bestDistance) {
                continue;
            }
            boolean inClaim = WorkSupport.inClaim(level, colony, pos);
            if (!CarryRules.mayPickUp(item.tickCount, inClaim, sandbox, inClaim && PenWork.inAnyPen(level, colony, pos),
                    playerNear(level, item))) {
                continue;
            }
            bestDistance = distance;
            best = item;
        }
        return best;
    }

    private static boolean playerNear(ServerLevel level, ItemEntity item) {
        double r = CarryRules.PLAYER_CLEARANCE;
        return !level.getEntitiesOfClass(Player.class, item.getBoundingBox().inflate(r, r, r),
                player -> player.isAlive() && !player.isSpectator()).isEmpty();
    }
}
