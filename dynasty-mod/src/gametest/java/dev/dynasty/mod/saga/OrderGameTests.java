package dev.dynasty.mod.saga;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.gametest.Swordsman;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.stage.Cast;
import dev.dynasty.mod.stage.Duellist;
import dev.dynasty.rpg.character.Attribute;
import dev.dynasty.rpg.character.Creation;
import dev.dynasty.rpg.company.Troop;
import dev.dynasty.rpg.story.Deed;
import dev.dynasty.rpg.story.Dialogue;
import dev.dynasty.rpg.story.Quest;
import dev.dynasty.strategy.worldgen.SettlementSite;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;

/** The college that lends out its mages, and what the stories say. */
public final class OrderGameTests {
    /** Names of places in stories have an underscore in them; nothing else does. */
    private static final Pattern PLACE = Pattern.compile("\\{([a-z0-9]+_[a-z0-9_]+)}");

    /** Whoever is a friend of the college can take its mages along; nobody else is offered them. */
    @GameTest(maxTicks = 400, environment = "dynasty-gametest:alone")
    public void theCollegeLendsOutItsMages(GameTestHelper helper) {
        Campaign c = CampaignManager.campaign();
        Swordsman body = new Swordsman(c.level(), new Vec3(0, 0, 0), null, null, 91);
        try {
            Hero hero = begin(body);
            SettlementSite home = c.sim().map().site(c.homeland().home());
            BlockPos green = Footing.ground(c.level(), home.x(), home.z());
            body.player.teleportTo(green.getX() + 0.5, green.getY(), green.getZ() + 0.5);
            List.of("coin 60000", "renown 400").forEach(d -> hero.perform(Deed.parse(d)));
            List<Troop> mages = Campaign.rules().order("lantern");
            helper.assertTrue(!mages.isEmpty() && Campaign.rules().troops("dynasty:ostrane").stream().noneMatch(mages::contains), "the college has " + mages);
            Troop first = mages.getFirst();
            int before = hero.saga().company().people().size();
            Counters.hire(hero);
            Counters.recruit(hero, first.id());
            helper.assertTrue(hero.saga().company().people().size() == before, "a village hires out a mage of the college");
            Counters.enrol(hero, "lantern");
            Counters.recruit(hero, first.id());
            helper.assertTrue(hero.saga().company().people().size() == before + 1 && hero.saga().company().people().getLast().kind().equals(first.id()),
                    "no mage has come: " + hero.saga().company().people());
        } finally {
            body.leave();
        }
        helper.succeed();
    }

    /** Whoever has been challenged fights the one who challenged them, and nobody else joins in on either side. */
    @GameTest(maxTicks = 400, environment = "dynasty-gametest:alone")
    public void aDuelIsBetweenTwo(GameTestHelper helper) {
        Campaign c = CampaignManager.campaign();
        Swordsman body = new Swordsman(c.level(), new Vec3(0, 0, 0), null, null, 93);
        try {
            begin(body);
            SettlementSite home = c.sim().map().site(c.homeland().home());
            Vec3 green = Vec3.atBottomCenterOf(Footing.ground(c.level(), home.x(), home.z()));
            body.player.teleportTo(green.x, green.y, green.z);
            HumanoidNpc ysolt = Cast.stand(c, "ysolt", "Ysolt", green.add(4, 0, 0), 0);
            HumanoidNpc knight = Cast.stand(c, "ostrane_knight", "Second", green.add(2, 0, 0), 0);
            Duellist why = new Duellist("ysolt", null, "test_beaten", h -> true);
            ysolt.give(why, null);
            helper.assertFalse(ysolt.isEnemy(body.player), "she begins before anybody has asked her to");
            why.provoked(ysolt, body.player);
            helper.assertTrue(ysolt.isEnemy(body.player), "she does not fight");
            helper.assertFalse(knight.isEnemy(ysolt) || ysolt.isEnemy(knight), "somebody else joins in");
        } finally {
            body.leave();
        }
        helper.succeed();
    }

    /** Nobody ever reads a name in braces: every place that a quest or a conversation speaks of has a name when it is shown. */
    @GameTest(maxTicks = 400, environment = "dynasty-gametest:alone")
    public void everyPlaceIsCalledByItsName(GameTestHelper helper) {
        Swordsman body = new Swordsman(CampaignManager.campaign().level(), new Vec3(0, 0, 0), null, null, 92);
        List<String> wrong = new ArrayList<>();
        try {
            Map<String, String> names = begin(body).names();
            for (Quest q : Campaign.rules().quests().values()) {
                for (Quest.Stage s : q.stages()) {
                    check(q.id() + "/" + s.id(), s.text(), names, wrong);
                    s.goals().forEach(g -> check(q.id() + "/" + s.id(), g.text(), names, wrong));
                }
            }
            for (Dialogue d : Campaign.rules().dialogues().values()) {
                for (Dialogue.Node n : d.nodes().values()) {
                    check(d.id() + "/" + n.id(), n.text(), names, wrong);
                    n.choices().forEach(a -> check(d.id() + "/" + n.id(), a.text(), names, wrong));
                }
            }
        } finally {
            body.leave();
        }
        helper.assertTrue(wrong.isEmpty(), String.join("; ", wrong));
        helper.succeed();
    }

    private static void check(String where, String text, Map<String, String> names, List<String> wrong) {
        Matcher m = PLACE.matcher(Line.fill("k", text, names).text());
        while (m.find()) {
            wrong.add(where + " shows " + m.group());
        }
        Matcher all = PLACE.matcher(text);
        while (all.find()) {
            // The land of the tests is small, and some peoples do not live there; their places are known, but nowhere.
            if (!names.containsKey(all.group(1))) {
                wrong.add(where + " has no name for " + all.group());
            }
        }
    }

    private static Hero begin(Swordsman body) {
        Hero hero = Heroes.of(body.player);
        hero.begin(new Creation("Aldric", "dynasty:ostrane", "squire", 0, Map.of(Attribute.MIGHT, 3, Attribute.WILL, 3)));
        return hero;
    }
}
