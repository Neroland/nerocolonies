package za.co.neroland.nerocolonies.colony.duty;

import java.util.List;
import java.util.Optional;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.entity.ColonistEntity;

/**
 * Repairs (since 1.15.0): mends damaged robots that stand near the workshop, one piece of material each. What
 * counts as one is the entity type tag {@code nerocolonies:repairable}. Whose robot it is is never asked.
 */
public final class RobotDuty {

    public static final TagKey<EntityType<?>> REPAIRABLE = TagKey.create(Registries.ENTITY_TYPE,
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "repairable"));

    private static final ItemTarget IRON = new ItemTarget(Optional.empty(),
            Optional.of(Identifier.fromNamespaceAndPath("c", "ingots/iron")), 1);

    private static final double REACH = 12.0D;
    private static final float MENDED = 10.0F;

    /** How many are mended at once. */
    private static final int AT_ONCE = 4;

    private RobotDuty() {
    }

    static Duties.Outcome run(ServerLevel level, Colony colony, Duties.Post post, @Nullable ColonistEntity neran) {
        if (!level.isLoaded(post.placed().centre())) {
            return Duties.Outcome.done("no_robots");
        }
        List<LivingEntity> robots = level.getEntitiesOfClass(LivingEntity.class,
                new AABB(post.placed().centre()).inflate(REACH), entity -> entity.isAlive()
                        && entity.getType().builtInRegistryHolder().is(REPAIRABLE)
                        && entity.getHealth() < entity.getMaxHealth());
        if (robots.isEmpty()) {
            return Duties.Outcome.done("no_robots");
        }
        MinecraftServer server = level.getServer();
        ItemTarget material = post.duty().material().orElse(IRON);
        int mended = 0;
        for (LivingEntity robot : robots.subList(0, Math.min(AT_ONCE, robots.size()))) {
            if (!ColonyStorage.consume(server, colony.colonyId(), List.of(material))) {
                break;
            }
            robot.heal(MENDED);
            mended++;
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, robot.getX(), robot.getY() + robot.getBbHeight() / 2.0D,
                    robot.getZ(), 12, 0.4D, 0.4D, 0.4D, 0.1D);
            level.playSound(null, robot.blockPosition(), SoundEvents.IRON_GOLEM_REPAIR, SoundSource.NEUTRAL, 0.8F,
                    1.0F);
        }
        return mended > 0 ? Duties.Outcome.done("repaired") : Duties.Outcome.lacks("no_material", material,
                material.count(), ColonyStorage.count(server, colony.colonyId(), material));
    }
}
