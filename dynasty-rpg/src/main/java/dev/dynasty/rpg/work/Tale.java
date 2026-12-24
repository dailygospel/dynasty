package dev.dynasty.rpg.work;

import java.util.List;

/**
 * What a notice is about, apart from what has to be done. Texts have names in braces, such as {@code {who}} and {@code {to}}.
 *
 * @param id name, unique among tales of its kind
 * @param kind work it goes with
 * @param title headline of the notice
 * @param text why somebody pays for it
 * @param goods goods it can be about, by path; empty if any will do
 * @param band outlaws who get in the way, for work that does not need any by itself
 * @param thing item that is to be found; empty if there is none
 * @param name what people call it; empty if there is none
 * @param units how many of it
 */
public record Tale(String id, Contract.Kind kind, String title, String text, List<String> goods, int band, String thing, String name, int units) {
    /** Copies the list. */
    public Tale {
        goods = List.copyOf(goods);
    }

    /** @return name of its texts in the language file */
    public String key() {
        return "dynasty.work.tale." + kind.key() + "." + id;
    }
}
