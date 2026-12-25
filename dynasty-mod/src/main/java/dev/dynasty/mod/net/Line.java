package dev.dynasty.mod.net;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * A line of text on its way to the player: a translation key, the English it stands for and what goes into the gaps.
 *
 * @param key translation key
 * @param text English text with {@code %1$s} gaps; empty if the language file has it
 * @param args what fills the gaps
 */
public record Line(String key, String text, List<String> args) {
    /** Nothing. */
    public static final Line NONE = new Line("", "", List.of());

    private static final String NESTED = "\u0001";
    private static final Pattern GAP = Pattern.compile("\\{([a-z0-9_]+)}");

    /**
     * @param key key in the language file
     * @param args what fills its gaps
     * @return the line
     */
    public static Line of(String key, Object... args) {
        return new Line(key, "", java.util.Arrays.stream(args).map(Object::toString).toList());
    }

    /**
     * @param text a name or something else nobody translates
     * @return the line
     */
    public static Line plain(String text) {
        return new Line("", text, List.of());
    }

    /**
     * @param key translation key
     * @param text English text with names in braces, like {@code {village}}
     * @param names what the names stand for
     * @return the line
     */
    public static Line fill(String key, String text, Map<String, String> names) {
        List<String> found = new ArrayList<>();
        List<String> args = new ArrayList<>();
        Matcher m = GAP.matcher(text.replace("%", "%%"));
        String out = m.replaceAll(r -> {
            String name = r.group(1);
            if (!names.containsKey(name)) {
                return Matcher.quoteReplacement(r.group());
            }
            if (!found.contains(name)) {
                found.add(name);
                args.add(names.get(name));
            }
            return Matcher.quoteReplacement("%" + (found.indexOf(name) + 1) + "$s");
        });
        return new Line(key, out, args);
    }

    /** @return this line as something that can fill the gap of another */
    public String nested() {
        return NESTED + Topics.GSON.toJson(this);
    }

    /** @return the text as Minecraft shows it, in the player's language */
    public MutableComponent show() {
        if (key.isEmpty()) {
            return Component.literal(text);
        }
        Object[] gaps = args.stream().map(Line::gap).toArray();
        return text.isEmpty() ? Component.translatable(key, gaps) : Component.translatableWithFallback(key, text, gaps);
    }

    /** Names of things in the language file are written {@code @key}. */
    private static Object gap(String arg) {
        return arg.startsWith(NESTED) ? Topics.GSON.fromJson(arg.substring(1), Line.class).show()
                : arg.startsWith("@") ? Component.translatable(arg.substring(1)) : arg;
    }
}
