package dev.dynasty.mod.gametest;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.rpg.company.Troop;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Those who follow the player: forty-four kinds of soldier and twelve companions, in the flesh. */
public final class CompanyGameTests {
    /** Everybody who can be hired or asked along can be put into the world, armed and in good health. */
    @GameTest(maxTicks = 200)
    public void everybodyWhoFollowsStandsArmed(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<String> roles = new ArrayList<>(Campaign.rules().troops().values().stream().map(Troop::role).toList());
        roles.addAll(Campaign.rules().companions().keySet());
        List<HumanoidNpc> people = new ArrayList<>();
        Vec3 at = CombatGameTests.place(level);
        for (int i = 0; i < roles.size(); i++) {
            HumanoidNpc n = CombatGameTests.person(level, roles.get(i), at.add(i % 6 * 2 - 5, 0, i / 6 * 2 - 5));
            n.setNoAi(true);
            people.add(n);
        }
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(people.size() == 56, people.size() + " kinds of people");
            for (int i = 0; i < people.size(); i++) {
                HumanoidNpc n = people.get(i);
                helper.assertTrue(n.isAlive() && n.role().id().equals(roles.get(i)), roles.get(i) + " is not there");
                helper.assertTrue(!n.getMainHandItem().isEmpty(), roles.get(i) + " has nothing in hand");
                helper.assertTrue(n.getHealth() == n.getMaxHealth() && n.getMaxHealth() >= 10, roles.get(i) + " has " + n.getHealth() + " of " + n.getMaxHealth() + " health");
                n.discard();
            }
            helper.succeed();
        });
    }
}
