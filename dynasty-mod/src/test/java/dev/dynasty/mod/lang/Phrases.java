package dev.dynasty.mod.lang;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.dynasty.content.GameContent;
import dev.dynasty.mod.net.Line;
import dev.dynasty.rpg.RpgContent;
import dev.dynasty.rpg.story.Dialogue;
import dev.dynasty.rpg.story.Scenes;
import dev.dynasty.strategy.realm.ChronicleKind;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Everything the game can say, by translation key. The short things stand in the language file; stories, conversations and
 * notices stand in the files that make them happen, where whoever writes them can read them in order. A translation needs both.
 */
final class Phrases {
    private static final Pattern GAP = Pattern.compile("\\{([a-z0-9_]+)}");

    private final Map<String, String> all = new LinkedHashMap<>();

    private Phrases() {
    }

    /** @return the English language file */
    static Map<String, String> file() {
        try (Reader in = new InputStreamReader(Phrases.class.getResourceAsStream("/assets/dynasty/lang/en_us.json"), StandardCharsets.UTF_8)) {
            Map<String, String> out = new LinkedHashMap<>();
            JsonObject o = JsonParser.parseReader(in).getAsJsonObject();
            o.entrySet().forEach(e -> out.put(e.getKey(), e.getValue().getAsString()));
            return out;
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** @return what is not in the language file */
    static Map<String, String> told() {
        Phrases p = new Phrases();
        RpgContent rules = RpgContent.loadBundled();
        rules.quests().values().forEach(q -> {
            String key = "dynasty.quest." + q.id();
            p.add(key, q.title());
            q.stages().forEach(s -> {
                p.add(key + "." + s.id(), s.text());
                for (int i = 0; i < s.goals().size(); i++) {
                    p.add(key + "." + s.id() + ".goal." + i, s.goals().get(i).text());
                }
            });
        });
        rules.dialogues().values().forEach(p::talk);
        rules.leads().values().forEach(l -> {
            p.add("dynasty.lead." + l.id(), l.text());
            p.add("dynasty.lead." + l.id() + ".how", l.how());
        });
        rules.scenes().fights().values().forEach(p::fight);
        rules.tales().all().values().forEach(of -> of.forEach(t -> {
            p.add(t.key(), t.title());
            p.add(t.key() + ".text", t.text());
            if (!t.name().isEmpty()) {
                p.add(t.key() + ".name", t.name());
            }
        }));
        rules.smithing().storied().forEach((id, s) -> p.pair("dynasty.storied." + id, s.title(), s.text()));
        rules.backgrounds().values().forEach(b -> p.pair("dynasty.background." + b.id(), b.title(), b.text()));
        rules.perks().values().forEach(k -> p.pair("dynasty.perk." + k.id().replace('/', '.'), k.title(), k.text()));
        rules.spells().values().forEach(s -> p.pair("dynasty.spell." + s.id(), s.title(), s.text()));
        rules.enchantments().values().forEach(e -> p.pair("dynasty.enchantment." + e.id(), e.title(), e.text()));
        Map<String, String> chronicle = GameContent.loadBundled().text();
        for (ChronicleKind k : ChronicleKind.values()) {
            p.add("dynasty.chronicle." + k.key(), chronicle.get(k.key()));
        }
        return p.all;
    }

    private void talk(Dialogue d) {
        d.nodes().values().forEach(n -> {
            String key = "dynasty.talk." + d.id() + "." + n.id();
            add(key, n.text());
            for (int i = 0; i < n.choices().size(); i++) {
                add(key + "." + i, n.choices().get(i).text());
            }
        });
    }

    private void fight(Scenes.Fight f) {
        String key = "dynasty.fight." + f.id() + ".";
        word(key + "ready", f.ready());
        word(key + "lost", f.lost());
        for (int i = 0; i < f.waves().size(); i++) {
            word(key + "wave." + (i + 1), f.waves().get(i).word());
        }
    }

    private void word(String key, Scenes.Word w) {
        if (w != null) {
            pair(key, w.title(), w.text());
        }
    }

    private void pair(String key, String title, String text) {
        add(key, title);
        add(key + ".text", text);
    }

    /** Gaps get the numbers they have when the line is told. */
    private void add(String key, String text) {
        Map<String, String> names = new LinkedHashMap<>();
        Matcher m = GAP.matcher(text);
        while (m.find()) {
            names.put(m.group(1), "");
        }
        String before = all.put(key, Line.fill(key, text, names).text());
        if (before != null) {
            throw new IllegalStateException(key + " is the name of two texts");
        }
    }
}
