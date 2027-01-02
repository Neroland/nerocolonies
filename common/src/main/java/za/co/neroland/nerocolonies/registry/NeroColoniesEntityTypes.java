package za.co.neroland.nerocolonies.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

import za.co.neroland.nerolandcore.entity.EntityRegistrationSupport;
import za.co.neroland.nerolandcore.registry.RegistrationProvider;
import za.co.neroland.nerolandcore.registry.RegistrationProvider.RegistryEntry;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.TradeCartEntity;

/**
 * NeroColonies' entity types, and the one piece of mob setup that has no vanilla cross-loader home:
 * default attributes.
 *
 * <p>The type itself rides Core's {@link RegistrationProvider} like every other registry entry;
 * attributes ride Core's {@link EntityRegistrationSupport} seam, which buffers them and lets Core's
 * per-loader plumbing flush them into NeoForge's and Forge's attribute-creation events or Fabric's
 * immediate registration. Downstream code sees one API and needs <b>zero loader wiring</b>.
 *
 * <p><b>Two-phase init, and it matters.</b> {@link #init()} registers the type;
 * {@link #registerEntitySupport()} declares its attributes. They are separate calls because Fabric
 * applies both eagerly, so the attributes must not be declared until the type they name exists.
 * {@code NeroColoniesCommon.init()} sequences them (steps 4 and 7).
 *
 * <p><b>No spawn placement is registered, deliberately.</b> A colonist has no natural spawn: the
 * only way one exists is a colony with housing, food and life support choosing to grow (see
 * {@code colony/Population}). Registering a placement for a mob that never spawns naturally would
 * be a lie in the registry.
 */
public final class NeroColoniesEntityTypes {

    public static final RegistrationProvider<EntityType<?>> ENTITY_TYPES =
            RegistrationProvider.get(Registries.ENTITY_TYPE, NeroColoniesCommon.MOD_ID);

    /**
     * The colonist — player-sized, because it is a person, and in {@link MobCategory#MISC} because
     * it is not part of any natural spawn budget and must never be culled by mob-cap pressure.
     */
    public static final RegistryEntry<EntityType<ColonistEntity>> COLONIST = ENTITY_TYPES.register(
            "colonist",
            key -> EntityType.Builder.of(ColonistEntity::new, MobCategory.MISC)
                    //? if >=1.21.2 {
                    .sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10).build(key));
                    //?} else {
                    /*.sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10).build(key.location().toString()));
                    *///?}

    /**
     * A caravan or an expedition party on the road: a picture that a trade moves along, so it cannot
     * be summoned, and only one left standing on show is saved.
     */
    public static final RegistryEntry<EntityType<TradeCartEntity>> TRADE_CART = ENTITY_TYPES.register(
            "trade_cart",
            key -> EntityType.Builder.<TradeCartEntity>of(TradeCartEntity::new, MobCategory.MISC)
                    .sized(1.0F, 1.2F).clientTrackingRange(8).updateInterval(1).noSummon().fireImmune()
                    //? if >=1.21.2 {
                    .build(key));
                    //?} else {
                    /*.build(key.location().toString()));
                    *///?}

    /** The tram car (since 2.0.0). It carries riders, never goods, and is made anew for its line. */
    public static final RegistryEntry<EntityType<za.co.neroland.nerocolonies.entity.TramEntity>> TRAM = ENTITY_TYPES.register(
            "tram",
            key -> EntityType.Builder.<za.co.neroland.nerocolonies.entity.TramEntity>of(za.co.neroland.nerocolonies.entity.TramEntity::new, MobCategory.MISC)
                    .sized(2.4F, 2.3F).clientTrackingRange(8).updateInterval(1).noSummon().fireImmune()
                    //? if >=1.21.2 {
                    .build(key));
                    //?} else {
                    /*.build(key.location().toString()));
                    *///?}

    /** The tag over a tagged machine (since 2.0.0): a picture, only saved when it stands on show. */
    public static final RegistryEntry<EntityType<za.co.neroland.nerocolonies.entity.MachineTagEntity>> MACHINE_TAG = ENTITY_TYPES.register(
            "machine_tag",
            key -> EntityType.Builder.<za.co.neroland.nerocolonies.entity.MachineTagEntity>of(za.co.neroland.nerocolonies.entity.MachineTagEntity::new, MobCategory.MISC)
                    .sized(0.6F, 0.8F).clientTrackingRange(4).updateInterval(20).noSummon().fireImmune()
                    //? if >=1.21.2 {
                    .build(key));
                    //?} else {
                    /*.build(key.location().toString()));
                    *///?}

    /** The pin over what a guide shows (since 2.0.0): a picture for one guest, never saved. */
    public static final RegistryEntry<EntityType<za.co.neroland.nerocolonies.entity.TourMarkerEntity>> TOUR_MARKER = ENTITY_TYPES.register(
            "tour_marker",
            key -> EntityType.Builder.<za.co.neroland.nerocolonies.entity.TourMarkerEntity>of(za.co.neroland.nerocolonies.entity.TourMarkerEntity::new, MobCategory.MISC)
                    .sized(0.8F, 1.6F).clientTrackingRange(10).updateInterval(20).noSummon().fireImmune()
                    //? if >=1.21.2 {
                    .build(key));
                    //?} else {
                    /*.build(key.location().toString()));
                    *///?}

    /** The lift of a Deep Mine (since 2.0.0). */
    public static final RegistryEntry<EntityType<za.co.neroland.nerocolonies.entity.MineLiftEntity>> MINE_LIFT =
            ENTITY_TYPES.register("mine_lift", key -> EntityType.Builder
                    .<za.co.neroland.nerocolonies.entity.MineLiftEntity>of(za.co.neroland.nerocolonies.entity.MineLiftEntity::new, MobCategory.MISC)
                    .sized(2.25F, 2.6F).clientTrackingRange(10).updateInterval(1).noSummon().fireImmune()
                    //? if >=1.21.2 {
                    .build(key));
                    //?} else {
                    /*.build(key.location().toString()));
                    *///?}

    /** An ore cart in a Deep Mine (since 2.0.0): a picture, only saved when it stands on show. */
    public static final RegistryEntry<EntityType<za.co.neroland.nerocolonies.entity.OreCartEntity>> ORE_CART =
            ENTITY_TYPES.register("ore_cart", key -> EntityType.Builder
                    .<za.co.neroland.nerocolonies.entity.OreCartEntity>of(za.co.neroland.nerocolonies.entity.OreCartEntity::new, MobCategory.MISC)
                    .sized(0.9F, 0.9F).clientTrackingRange(4).updateInterval(1).noSummon().fireImmune()
                    //? if >=1.21.2 {
                    .build(key));
                    //?} else {
                    /*.build(key.location().toString()));
                    *///?}

    /** A visitor at the Inn (since 2.0.0): the picture of a guest, only saved when it stands on show. */
    public static final RegistryEntry<EntityType<za.co.neroland.nerocolonies.entity.VisitorEntity>> VISITOR =
            ENTITY_TYPES.register("visitor", key -> EntityType.Builder
                    .of(za.co.neroland.nerocolonies.entity.VisitorEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10).noSummon()
                    //? if >=1.21.2 {
                    .build(key));
                    //?} else {
                    /*.build(key.location().toString()));
                    *///?}

    private NeroColoniesEntityTypes() {
    }

    /** Empty by design — exists so Fabric class-loads this holder from common init. */
    public static void init() {
    }

    /**
     * Declares default attributes through Core's entity seam. Must run <b>after</b> {@link #init()}
     * — on Fabric both are applied the moment they are declared.
     */
    public static void registerEntitySupport() {
        EntityRegistrationSupport.get(NeroColoniesCommon.MOD_ID)
                .registerAttributes(COLONIST, ColonistEntity::createAttributes);
        EntityRegistrationSupport.get(NeroColoniesCommon.MOD_ID)
                .registerAttributes(VISITOR, za.co.neroland.nerocolonies.entity.VisitorEntity::createAttributes);
    }
}
