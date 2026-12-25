package dev.dynasty.mod.saga;

import dev.dynasty.rpg.work.Contract;
import java.util.List;

/** Speaks for a player who has no hands to press a key with. */
public final class Answers {
    private Answers() {
    }

    /** Whether somebody is talking to the player just now. */
    public static boolean asked(Hero h) {
        return h.talk() != null;
    }

    /** Gives one of the answers to whatever has just been said. */
    public static void give(Hero h, int index) {
        h.talk().answer(index);
    }

    /** Ends whatever conversation there is. */
    public static void hush(Hero h) {
        h.hush();
    }

    /** What the board of a settlement offers just now. */
    public static List<Contract> board(Hero h, dev.dynasty.strategy.id.SettlementId at) {
        return dev.dynasty.rpg.work.Board.offers(h.campaign().sim(), at, h.campaign().goods(), h.campaign().told(), dev.dynasty.mod.campaign.Campaign.rules().tales(), h.saga().rank());
    }

    /** What the journal says is to be done next. */
    public static String step(Hero h, Contract w) {
        return Counters.step(h, w).key();
    }

    /** Whether some work is still open. */
    public static boolean has(Hero h, Contract w) {
        return h.saga().contracts().contains(w);
    }

    /** The short way to a crown, with a castle behind it. */
    public static void enthrone(Hero h) {
        var c = h.campaign();
        Court.swear(h, c.sim().state().clans().get(c.settlement(c.homeland().castle()).owner()).head());
        Court.seat(h, "castle");
        Throne.crown(h);
    }

    /** Lays an enchantment on what the player holds or wears. */
    public static boolean lay(Hero h, String id, dev.dynasty.strategy.id.SettlementId town) {
        return Crafts.lay(h, id, town);
    }

    /** What the magister's table shows. */
    public static List<dev.dynasty.mod.net.Topics.Row> enchantments(Hero h, dev.dynasty.strategy.id.SettlementId town) {
        return Crafts.enchantments(h, town);
    }

    /** Does a piece of work at an anvil or a table. */
    public static boolean toil(Hero h, String id, dev.dynasty.rpg.character.Skill skill, dev.dynasty.strategy.id.SettlementId town) {
        return Crafts.toil(h, id, skill, town);
    }
}
