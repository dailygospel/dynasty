package dev.dynasty.strategy.war;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.content.TroopKind;
import dev.dynasty.core.id.DynastyId;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class ResolverTest {
    private static final List<String> PEOPLES = List.of("ostrane", "vaelmark", "sarith", "druhmar", "celestine", "grael");
    private final Resolver resolver = new Resolver(Strengths.loadBundled());

    private static Resolver.Side side(String people, int skill, Object... men) {
        Map<TroopKind, Integer> m = new EnumMap<>(TroopKind.class);
        for (int i = 0; i < men.length; i += 2) {
            m.put((TroopKind) men[i], (Integer) men[i + 1]);
        }
        return new Resolver.Side(new Roster(m), DynastyId.of(people), skill);
    }

    private static Resolver.Side host(String people, int size) {
        return side(people, 8, TroopKind.LEVY, size * 4 / 10, TroopKind.FOOTMAN, size * 3 / 10, TroopKind.BOWMAN, size * 2 / 10, TroopKind.LANCER, size / 10);
    }

    @Test
    void whoeverComesAloneHoldsTheField() {
        Resolver.Side nobody = side("grael", 20);
        SplittableRandom dice = new SplittableRandom(1);
        assertTrue(resolver.fight(host("ostrane", 10), nobody, dice).firstWon());
        assertFalse(resolver.fight(nobody, host("ostrane", 10), dice).firstWon());
        assertEquals(0, resolver.fight(host("ostrane", 10), nobody, dice).firstFallen().size());
    }

    @Test
    void whatIsAnEvenFightForOneIsOneForTheOther() {
        for (String a : PEOPLES) {
            assertEquals(0.5, resolver.odds(host(a, 80), host(a, 80)), 1e-9, a);
            for (String b : PEOPLES) {
                assertEquals(1, resolver.odds(host(a, 90), host(b, 70)) + resolver.odds(host(b, 70), host(a, 90)), 1e-9, a + " " + b);
            }
        }
    }

    @Test
    void battlesEndAsOftenOneWayAsTheOddsSay() {
        SplittableRandom dice = new SplittableRandom(5);
        for (int size : new int[] {60, 75, 90}) {
            Resolver.Side a = host("vaelmark", size);
            Resolver.Side b = host("celestine", 75);
            int won = 0;
            for (int i = 0; i < 6000; i++) {
                won += resolver.fight(a, b, dice).firstWon() ? 1 : 0;
            }
            assertEquals(resolver.odds(a, b), won / 6000.0, 0.025, size + " against 75");
        }
    }

    @Test
    void moreSoldiersAndABetterCaptainAreNoDrawback() {
        Resolver.Side enemy = host("grael", 80);
        for (String people : PEOPLES) {
            for (TroopKind k : List.of(TroopKind.LEVY, TroopKind.FOOTMAN, TroopKind.GUARDSMAN, TroopKind.BOWMAN, TroopKind.MARKSMAN, TroopKind.RIDER, TroopKind.LANCER)) {
                double before = 0;
                for (int n = 0; n <= 40; n += 10) {
                    double now = resolver.edge(side(people, 8, TroopKind.FOOTMAN, 41, k, k == TroopKind.FOOTMAN ? 41 + n : n), enemy);
                    assertTrue(n == 0 || now > before, n + " " + people + " " + k);
                    before = now;
                }
            }
            assertTrue(resolver.edge(side(people, 16, TroopKind.FOOTMAN, 60), enemy) > resolver.edge(side(people, 2, TroopKind.FOOTMAN, 60), enemy), people);
        }
    }

    @Test
    void nobodyFallsTwiceAndTheBeatenLoseMore() {
        SplittableRandom dice = new SplittableRandom(9);
        for (int i = 0; i < 2000; i++) {
            Resolver.Side a = host(PEOPLES.get(dice.nextInt(6)), 10 + dice.nextInt(200));
            Resolver.Side b = host(PEOPLES.get(dice.nextInt(6)), 10 + dice.nextInt(200));
            Resolver.Result r = resolver.fight(a, b, dice);
            a.troops().men().forEach((k, n) -> assertTrue(r.firstFallen().of(k) <= n));
            b.troops().men().forEach((k, n) -> assertTrue(r.secondFallen().of(k) <= n));
            assertTrue(r.firstDead().size() <= r.firstFallen().size() && r.secondDead().size() <= r.secondFallen().size());
            double mine = r.firstFallen().size() / (double) a.troops().size();
            double theirs = r.secondFallen().size() / (double) b.troops().size();
            assertTrue(r.firstWon() ? mine <= theirs + 0.05 : theirs <= mine + 0.05, mine + " against " + theirs);
        }
    }

    @Test
    void theSameDiceFightTheSameBattle() {
        assertEquals(resolver.fight(host("sarith", 90), host("druhmar", 90), new SplittableRandom(3)), resolver.fight(host("sarith", 90), host("druhmar", 90), new SplittableRandom(3)));
    }
}
