package za.co.neroland.nerocolonies.content;

import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import za.co.neroland.nerocolonies.NeroColoniesCommon;

/**
 * An ore a Deep Mine can be told to look for (since 2.0.0), loaded from
 * {@code data/<namespace>/nerocolonies/mine_ores/<name>.json}:
 *
 * <pre>{@code { "icon": "minecraft:raw_iron", "blocks": ["#minecraft:iron_ores"], "name": "my.language.key" } }</pre>
 *
 * <p>{@code blocks} are block ids and, with a {@code #}, block tags. {@code name} may be left out: the icon's own
 * name is used then. An ore of which this game has no block is never offered.
 */
public record MineOre(Identifier id, Identifier icon, List<String> blocks, Optional<String> name) {

    private static final Identifier UNNAMED =
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "unnamed");

    /** Decodes everything but the id, which comes from the file path. */
    public static final Codec<MineOre> CODEC = RecordCodecBuilder.create(in -> in.group(
            Identifier.CODEC.fieldOf("icon").forGetter(MineOre::icon),
            Codec.STRING.listOf().fieldOf("blocks").forGetter(MineOre::blocks),
            Codec.STRING.optionalFieldOf("name").forGetter(MineOre::name)
    ).apply(in, (icon, blocks, name) -> new MineOre(UNNAMED, icon, blocks, name)));

    public MineOre {
        blocks = blocks.stream().filter(text -> idOf(text) != null).toList();
    }

    public MineOre withId(Identifier newId) {
        return new MineOre(newId, this.icon, this.blocks, this.name);
    }

    private static Identifier idOf(String text) {
        return Identifier.tryParse(text.startsWith("#") ? text.substring(1) : text);
    }

    private static TagKey<Block> tag(String text) {
        return TagKey.create(Registries.BLOCK, idOf(text));
    }

    /** Whether this game has the icon and at least one of the blocks. */
    public boolean present() {
        return BuiltInRegistries.ITEM.containsKey(this.icon) && this.blocks.stream().anyMatch(text ->
                text.startsWith("#") ? BuiltInRegistries.BLOCK.getTagOrEmpty(tag(text)).iterator().hasNext()
                        : BuiltInRegistries.BLOCK.containsKey(idOf(text)));
    }

    public boolean matches(BlockState state) {
        for (String text : this.blocks) {
            if (text.startsWith("#") ? state.is(tag(text))
                    : BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(idOf(text))) {
                return true;
            }
        }
        return false;
    }

    public ItemStack iconStack() {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(this.icon));
    }

    public Component title() {
        return this.name.<Component>map(Component::translatable).orElseGet(() -> iconStack().getHoverName());
    }
}
