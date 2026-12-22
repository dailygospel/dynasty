package dev.dynasty.strategy.realm;

import dev.dynasty.content.GameContent;
import dev.dynasty.core.event.DynastyEvent;
import java.util.List;

/**
 * Something the world remembers. Recorded in the chronicle and, during play, posted on the strategic event bus.
 *
 * @param day day it happened; negative before the campaign began
 * @param kind kind
 * @param args names as they were at the time, in the order the kind documents
 */
public record ChronicleEntry(long day, ChronicleKind kind, List<String> args) implements DynastyEvent {
    /** Checks the argument count. */
    public ChronicleEntry {
        args = List.copyOf(args);
        if (args.size() != kind.arguments()) {
            throw new IllegalArgumentException(kind + " takes " + kind.arguments() + " arguments, got " + args);
        }
    }

    /**
     * @param content content with sentence templates
     * @return the entry as a sentence
     */
    public String describe(GameContent content) {
        String s = content.text().get(kind.key());
        for (int i = 0; i < args.size(); i++) {
            s = s.replace("{" + i + "}", args.get(i));
        }
        return s;
    }
}
