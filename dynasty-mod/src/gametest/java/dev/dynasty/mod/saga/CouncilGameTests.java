package dev.dynasty.mod.saga;

import dev.dynasty.mod.gametest.Swordsman;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.rpg.character.Attribute;
import dev.dynasty.rpg.character.Creation;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.id.KingdomId;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;

/** Somebody who has sworn an oath is heard at court; nobody else is. */
public final class CouncilGameTests {
    @GameTest(maxTicks = 400)
    public void aVassalIsHeardAtCourt(GameTestHelper helper) {
        Swordsman body = new Swordsman(helper.getLevel(), new Vec3(0, 0, 0), null, null, 77);
        try {
            speakUp(helper, body);
        } finally {
            // Horses without an owner vanish when the only player is far away, and another test calls some.
            body.leave();
        }
        helper.succeed();
    }

    private static void speakUp(GameTestHelper helper, Swordsman body) {
        Hero hero = Heroes.of(body.player);
        hero.begin(new Creation("Aldric", "dynasty:ostrane", "squire", 0, Map.of(Attribute.MIGHT, 3, Attribute.WILL, 3)));
        StateView s = hero.campaign().sim().state();
        Topics.Crowns all = Council.page(hero);
        // Other tests let the realms live on, and there are days on which nobody will hear of anything.
        for (int day = 0; day < 90 && all.crowns().stream().noneMatch(c -> c.offers().stream().anyMatch(o -> o.no().isEmpty())); day++) {
            hero.campaign().sim().advance(24);
            all = Council.page(hero);
        }
        helper.assertTrue(!all.sworn() && all.crowns().size() == s.standingKingdoms().size() && all.crowns().getFirst().id() == all.mine(), "the page shows " + all);
        // Whatever could be done, a stranger does not get it done.
        Topics.Crown other = null;
        Topics.Offer open = null;
        for (Topics.Crown c : all.crowns()) {
            for (Topics.Offer o : c.offers()) {
                helper.assertTrue(!o.because().isEmpty(), "nobody says why about " + o);
                if (open == null && o.no().isEmpty()) {
                    other = c;
                    open = o;
                }
            }
        }
        helper.assertTrue(open != null, "nothing can be proposed to anybody: " + all);
        int before = s.treaties().size() + s.wars().size();
        Council.speak(hero, open.kind(), other.id());
        helper.assertTrue(s.treaties().size() + s.wars().size() == before, "a stranger was heard");
        hero.saga().standing().enlist(all.mine(), 0);
        Court.swear(hero, s.kingdoms().get(new KingdomId(all.mine())).ruler());
        hero.saga().standing().influence(60);
        int had = hero.saga().standing().influence();
        Council.speak(hero, open.kind(), other.id());
        helper.assertTrue(hero.saga().standing().influence() == had - open.cost(), open.kind() + " cost " + (had - hero.saga().standing().influence()));
        String done = open.kind();
        int them = other.id();
        helper.assertTrue(Council.page(hero).crowns().stream().filter(c -> c.id() == them).noneMatch(c -> c.offers().stream().anyMatch(o -> o.kind().equals(done))), done + " can be proposed again");
    }
}
