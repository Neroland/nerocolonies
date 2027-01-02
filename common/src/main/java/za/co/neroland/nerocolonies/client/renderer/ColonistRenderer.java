package za.co.neroland.nerocolonies.client.renderer;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
//? if >=1.21.2 {
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
//?}
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Mob;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.NeranStatus;
import za.co.neroland.nerocolonies.entity.VisitorEntity;
import za.co.neroland.nerocolonies.entity.ai.profession.WorkLedger;

/**
 * The Neran's renderer.
 *
 * <p>Three things reach the client about an individual Neran, all through vanilla channels: the tool
 * in its hand (ordinary equipment sync, drawn by the vanilla held-item layer), whether it is a child
 * (vanilla's baby scale), and a one-byte status that is shown as a small symbol in front of its name
 * when a player is close. Everything else a player needs to know belongs to the <em>colony</em> and
 * is shown in the beacon's GUI, which keeps the client dumb and the mod server-authoritative.
 */
//? if >=1.21.2 {
public class ColonistRenderer extends MobRenderer<Mob, ArmedEntityRenderState, ColonistModel> {
//?} else {
/*public class ColonistRenderer extends MobRenderer<Mob, ColonistModel> {
*///?}

    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            NeroColoniesCommon.MOD_ID, "textures/entity/colonist.png");

    private static final float SHADOW_RADIUS = 0.5F;

    /** A status symbol is shown within this many blocks (squared), without looking at the Neran. */
    private static final double STATUS_RANGE_SQ = 12.0D * 12.0D;

    @SuppressWarnings("this-escape") // idiomatic Minecraft constructor wiring
    public ColonistRenderer(EntityRendererProvider.Context context, ColonistModel model) {
        super(context, model, SHADOW_RADIUS);
        //? if >=1.21.4 {
        this.addLayer(new ItemInHandLayer<>(this));
        //?} else if >=1.21.2 {
        /*this.addLayer(new ItemInHandLayer<>(this, context.getItemRenderer()));
        *///?} else {
        /*this.addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
        *///?}
        this.addLayer(new HandcartLayer(this));
        this.addLayer(new TourPennantLayer(this));
    }

    //? if >=1.21.11 {
    @Override
    public ArmedEntityRenderState createRenderState() {
        return new NeranState();
    }

    @Override
    public void extractRenderState(Mob entity, ArmedEntityRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        ArmedEntityRenderState.extractArmedEntityRenderState(entity, state, this.itemModelResolver, partialTicks);
        NeranState.read(entity, state);
    }
    //?} else if >=1.21.4 {
    /*@Override
    public ArmedEntityRenderState createRenderState() {
        return new NeranState();
    }

    @Override
    public void extractRenderState(Mob entity, ArmedEntityRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        ArmedEntityRenderState.extractArmedEntityRenderState(entity, state, this.itemModelResolver);
        NeranState.read(entity, state);
    }
    *///?} else if >=1.21.2 {
    /*// 1.21.3: the living render state (ArmedEntityRenderState above) already carries the hand items.
    @Override
    public ArmedEntityRenderState createRenderState() {
        return new NeranState();
    }

    @Override
    public void extractRenderState(Mob entity, ArmedEntityRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        NeranState.read(entity, state);
    }
    *///?} else {
    /*// 1.21.1 has no render states and no getNameTag hook: the status range is checked against the camera
    // here, and the status symbol is added where the name tag is drawn.
    @Override
    protected boolean shouldShowName(Mob entity) {
        if (entity instanceof ColonistEntity neran && neran.status() != NeranStatus.NONE
                && this.entityRenderDispatcher.distanceToSqr(entity) <= STATUS_RANGE_SQ) {
            return true;
        }
        return super.shouldShowName(entity);
    }

    @Override
    protected void renderNameTag(Mob entity, Component name, com.mojang.blaze3d.vertex.PoseStack poseStack,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light, float partialTick) {
        Component shown = name;
        if (entity instanceof ColonistEntity neran) {
            shown = nameTag(neran, name);
        } else if (entity instanceof VisitorEntity visitor) {
            shown = nameTag(visitor, name);
        }
        super.renderNameTag(entity, shown, poseStack, buffers, light, partialTick);
    }

    @Override
    public Identifier getTextureLocation(Mob entity) {
        Identifier coat = coat(entity);
        return coat == null ? TEXTURE : coat;
    }
    *///?}

    //? if >=1.21.2 {
    @Override
    protected boolean shouldShowName(Mob entity, double distanceToCameraSq) {
        if (entity instanceof ColonistEntity neran && neran.status() != NeranStatus.NONE
                && distanceToCameraSq <= STATUS_RANGE_SQ) {
            return true;
        }
        return super.shouldShowName(entity, distanceToCameraSq);
    }

    @Override
    @Nullable
    protected Component getNameTag(Mob entity) {
        Component name = super.getNameTag(entity);
        if (entity instanceof ColonistEntity neran) {
            return nameTag(neran, name);
        } else if (entity instanceof VisitorEntity visitor) {
            return nameTag(visitor, name);
        }
        return name;
    }

    @Override
    public Identifier getTextureLocation(ArmedEntityRenderState state) {
        return state instanceof NeranState neran && neran.coat != null ? neran.coat : TEXTURE;
    }
    //?}

    private static final Identifier[] COATS = java.util.Arrays.stream(
            za.co.neroland.nerocolonies.colony.visitors.VisitorKind.values()).map(kind -> Identifier.fromNamespaceAndPath(
                    NeroColoniesCommon.MOD_ID, "textures/entity/visitor_" + kind.id() + ".png")).toArray(Identifier[]::new);

    /** The coat of a visitor (since 2.0.0), or {@code null} for everybody else. */
    @Nullable
    static Identifier coat(Mob entity) {
        return entity instanceof VisitorEntity visitor ? COATS[visitor.kind().ordinal()] : null;
    }

    /** A visitor's name and what it is doing. */
    @Nullable
    private static Component nameTag(VisitorEntity visitor, @Nullable Component name) {
        Component doing = visitor.doingText();
        return name == null || doing == null ? name
                : Component.empty().append(name).append(Component.literal(" · ")).append(doing);
    }

    /** The status symbol, the name, and the current task when there is one. */
    private static Component nameTag(ColonistEntity neran, @Nullable Component name) {
        String symbol = neran.status().symbol();
        Component shown = name;
        if (!symbol.isEmpty()) {
            shown = name == null ? Component.literal(symbol) : Component.literal(symbol + " ").append(name);
        }
        WorkLedger.Task task = neran.task();
        if (task != WorkLedger.Task.NONE && task != WorkLedger.Task.IDLE && shown != null
                && neran.status() != NeranStatus.SHELTERING) {
            shown = Component.empty().append(shown).append(Component.literal(" · "))
                    .append(Component.translatable(task.key()));
        }
        String debug = neran.debugLine();
        if (debug != null && !debug.isEmpty() && shown != null) {
            shown = Component.empty().append(shown).append(Component.literal(" · ")).append(Component.literal(debug));
        }
        return shown;
    }
}
