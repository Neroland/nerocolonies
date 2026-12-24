package za.co.neroland.nerocolonies.registry;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.registry.RegistrationProvider;
import za.co.neroland.nerolandcore.registry.RegistrationProvider.RegistryEntry;

import za.co.neroland.nerocolonies.NeroColoniesCommon;

/**
 * NeroColonies' own creative tab, registered cross-loader through Neroland Core's
 * {@link RegistrationProvider} over the vanilla {@code CREATIVE_MODE_TAB} registry.
 *
 * <p>NeroColonies does <b>not</b> contribute to Core's shared {@code Neroland} tab: every item the
 * mod registers is listed here and nowhere else, in the order {@link NeroColoniesItems} registers
 * them. The icon is the Colony Beacon, the block a colony starts from.
 *
 * <p>The tab is a plain vanilla tab filled by {@code displayItems}, which behaves the same on
 * Fabric, Forge and NeoForge (the per-loader tab-injection events do not). Its contents are read
 * lazily when the tab is displayed, so registering the tab before the items have resolved is safe.
 */
public final class NeroColoniesCreativeTab {

    public static final RegistrationProvider<CreativeModeTab> TABS =
            RegistrationProvider.get(Registries.CREATIVE_MODE_TAB, NeroColoniesCommon.MOD_ID);

    // NOTE: vanilla CreativeModeTab.builder takes (Row, column); the no-arg overload and
    // withTabsBefore/After are NeoForge-only extensions, so they are avoided here (common = raw
    // vanilla). Every loader repositions modded tabs itself, so the slot is only a hint.
    public static final RegistryEntry<CreativeModeTab> NEROCOLONIES = TABS.register(
            NeroColoniesCommon.MOD_ID,
            key -> CreativeModeTab.builder(CreativeModeTab.Row.TOP, 0)
                    .title(Component.translatable("itemGroup." + NeroColoniesCommon.MOD_ID))
                    .icon(() -> {
                        ItemLike icon = resolve(NeroColoniesItems.COLONY_BEACON);
                        return icon != null ? new ItemStack(icon) : ItemStack.EMPTY;
                    })
                    .displayItems((params, output) -> NeroColoniesItems.creativeContents()
                            .forEach(entry -> accept(output::accept, entry)))
                    .build());

    private NeroColoniesCreativeTab() {
    }

    /** Logs the "unbound entry skipped" warning once per session, not once per item. */
    private static final AtomicBoolean UNBOUND_LOGGED = new AtomicBoolean();

    /**
     * Resolves a tab entry, or returns {@code null} when its registry object is not bound. On Forge a client that
     * joins a server without NeroColonies has every NeroColonies id removed by registry sync, so
     * {@code RegistryObject.get()} throws when the tab is built. Skip the entry instead of crashing the creative
     * inventory.
     */
    private static @Nullable ItemLike resolve(Supplier<? extends ItemLike> supplier) {
        try {
            return supplier.get();
        } catch (RuntimeException e) {
            if (UNBOUND_LOGGED.compareAndSet(false, true)) {
                NeroColoniesCommon.LOGGER.warn("[NeroColonies] Skipping creative-tab entries that are not registered in"
                        + " this session (is the server running without NeroColonies?)");
            }
            return null;
        }
    }

    /** Adds one entry, or skips it when it is not bound. */
    private static void accept(Consumer<ItemLike> output, Supplier<? extends ItemLike> entry) {
        ItemLike item = resolve(entry);
        if (item != null) {
            output.accept(item);
        }
    }

    /** Force class-load so the static tab registration runs. */
    public static void init() {
    }
}
