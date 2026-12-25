package dev.dynasty.mod.saga;

import dev.dynasty.rpg.story.Deed;
import dev.dynasty.rpg.story.Dialogue;
import dev.dynasty.rpg.work.Contract;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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

    /** The next answer on the shortest way to a deed, after a {@code !} if it is the last one; {@code here} if what has just been said does it, {@code none} if there is no way without luck. */
    public static String way(Hero h, String deed) {
        Talk talk = h.talk();
        if (talk == null) {
            return "none";
        }
        Deed want = Deed.parse(deed);
        Dialogue.Node from = talk.node();
        if (from.deeds().contains(want)) {
            return "here";
        }
        Map<String, Dialogue.Choice> first = new HashMap<>();
        first.put(from.id(), null);
        List<Dialogue.Node> open = new ArrayList<>(List.of(from));
        while (!open.isEmpty()) {
            Dialogue.Node node = open.removeFirst();
            for (Dialogue.Choice c : node.choices()) {
                if (c.gamble().isPresent() || !Dialogue.all(c.when(), talk) || !Dialogue.all(c.needs(), talk)) {
                    continue;
                }
                Dialogue.Choice start = node == from ? c : first.get(node.id());
                Dialogue.Node to = talk.dialogue().nodes().get(c.to());
                if (c.deeds().contains(want) || to != null && to.deeds().contains(want)) {
                    // Names are filled in by the time anybody reads it, so only what stands between them is looked for.
                    return (node == from ? "!" : ">") + Arrays.stream(start.text().split("\\{[a-z_]+}")).max(Comparator.comparingInt(String::length)).orElseThrow();
                }
                if (to != null && !first.containsKey(to.id())) {
                    first.put(to.id(), start);
                    open.add(to);
                }
            }
        }
        return "none";
    }

    /** As if a story had never begun and these things had never happened. */
    public static void forget(Hero h, String quest, String... flags) {
        try {
            var f = dev.dynasty.rpg.story.QuestLog.class.getDeclaredField("entries");
            f.setAccessible(true);
            ((Map<?, ?>) f.get(h.saga().quests())).remove(quest);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        List.of(flags).forEach(h.saga().flags()::remove);
        // One piece bears the splinters of one crown.
        var bags = h.player().getInventory();
        for (int i = 0; i < bags.getContainerSize(); i++) {
            if (dev.dynasty.mod.combat.Make.of(bags.getItem(i)) == dev.dynasty.combat.Grade.CROWNFORGED) {
                bags.setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
            }
        }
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
