package dev.dynasty.mod.saga;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.gametest.Swordsman;
import dev.dynasty.rpg.character.Attribute;
import dev.dynasty.rpg.character.Creation;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.phys.Vec3;

/** The sun and the realms agree on how many days have gone by. */
public final class NightGameTests {
    private static final long DAY = 24000;

    /** Nobody loses a day, whatever the hour at which they lie down and however long they stay in bed. */
    @GameTest(maxTicks = 400, environment = "dynasty-gametest:nights")
    public void theRealmsLiveThroughEveryNight(GameTestHelper helper) {
        Campaign c = CampaignManager.campaign();
        Swordsman body = new Swordsman(c.level(), new Vec3(0, 0, 0), "arming_sword", "round_shield", 11);
        try {
            Hero hero = Heroes.of(body.player);
            hero.begin(new Creation("Aldric", "dynasty:ostrane", "squire", 0, Map.of(Attribute.MIGHT, 3, Attribute.WILL, 3)));
            var clock = c.level().registryAccess().get(WorldClocks.OVERWORLD).orElseThrow();
            for (int hour : new int[] {0, 1, 8, 17, 23}) {
                for (int nights : new int[] {1, 2, 5}) {
                    long now = (c.level().getOverworldClockTime() / DAY + 1) * DAY + hour * 1000 + 300;
                    c.server().clockManager().setTotalTicks(clock, now);
                    long lived = c.sim().clock().tick();
                    Deeds.sleep(hero, nights);
                    long slept = c.level().getOverworldClockTime() / 1000 - now / 1000;
                    lived = c.sim().clock().tick() - lived;
                    // The hours that are left over the realms see for themselves when the next tick comes.
                    helper.assertTrue(slept - lived >= 0 && slept - lived < 24 && slept > 24L * (nights - 1),
                            "somebody who lies down at hour " + hour + " for " + nights + " nights sleeps " + slept + " hours, and the realms live through " + lived);
                }
            }
        } finally {
            body.leave();
        }
        // The sun was turned on by hand between the nights, and the realms make up for that a day at a time. Until they have, work
        // that somebody takes from a notice board is overdue before they get there.
        helper.succeedWhen(() -> {
            long sun = c.level().getOverworldClockTime() / 1000 + 6;
            helper.assertTrue(c.sim().clock().tick() >= sun, "the realms are " + (sun - c.sim().clock().tick()) + " hours behind");
        });
    }
}
