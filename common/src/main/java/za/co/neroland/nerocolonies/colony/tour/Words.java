package za.co.neroland.nerocolonies.colony.tour;

import java.util.List;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * A sentence for the reader's own language (since 2.0.0): a translation key and what goes into it.
 *
 * @param args numbers and plain words; one that starts with {@code @} is a translation key itself
 */
public record Words(String key, List<String> args) {

    public static final Words NONE = new Words("", List.of());

    public Words {
        args = List.copyOf(args);
    }

    public static Words of(String key, Object... args) {
        return new Words(key, java.util.Arrays.stream(args).map(String::valueOf).toList());
    }

    /** A translation key as something that goes into a sentence. */
    public static String name(String key) {
        return "@" + key;
    }

    public boolean isEmpty() {
        return this.key.isEmpty();
    }

    public MutableComponent text() {
        Object[] filled = new Object[this.args.size()];
        for (int i = 0; i < filled.length; i++) {
            String arg = this.args.get(i);
            filled[i] = arg.startsWith("@") ? Component.translatable(arg.substring(1))
                    : arg.startsWith("#") ? tagName(arg) : arg;
        }
        return Component.translatable(this.key, filled);
    }

    /** The name of a {@code #tag}, spelled out from its own id; anything else comes back as it is. */
    public static Component tagName(String label) {
        if (label.length() > 1 && label.charAt(0) == '#') {
            String path = label.substring(label.indexOf(':') + 1);
            if (path.startsWith("#")) {
                path = path.substring(1);
            }
            String[] parts = path.split("/");
            StringBuilder words = new StringBuilder();
            for (int i = parts.length - 1; i >= 0; i--) {
                if (parts[i].isEmpty()) {
                    continue;
                }
                if (words.length() > 0) {
                    words.append(' ');
                }
                words.append(parts[i].replace('_', ' '));
            }
            if (words.length() > 0) {
                return Component.translatable("gui.nerocolonies.needs.any", words.toString());
            }
        }
        return Component.literal(label);
    }
}
