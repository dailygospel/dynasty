package dev.dynasty.combat.battle;

import dev.dynasty.combat.CombatContent;
import java.util.ArrayList;
import java.util.List;

/** Fights a few battles and says how they went; for looking at the rules while changing them. */
public final class BattleLab {
    private BattleLab() {
    }

    static List<Recruit> host(String spec) {
        List<Recruit> out = new ArrayList<>();
        for (String part : spec.split(",")) {
            String[] p = part.split(":");
            for (int i = 0; i < Integer.parseInt(p[2]); i++) {
                out.add(new Recruit(p[0], Integer.parseInt(p[1])));
            }
        }
        return out;
    }

    /** @param args host, host, battles, and optionally whether to print a map every five seconds */
    public static void main(String[] args) {
        CombatContent content = CombatContent.loadBundled();
        int n = Integer.parseInt(args[2]);
        boolean map = args.length > 3;
        int[] wins = new int[3];
        double ticks = 0;
        double[] lost = new double[2];
        long t0 = System.nanoTime();
        for (int i = 0; i < n; i++) {
            Meadow m = new Meadow(content, host(args[0]), host(args[1]), new int[] {8, 8}, new double[] {0.5, 0.5}, 1000 + i);
            if (map) {
                while (m.field().winner() < 0 && m.ticks() < Meadow.LIMIT) {
                    if (m.ticks() % 100 == 0) {
                        draw(m);
                    }
                    m.tick();
                }
            }
            int w = m.fight();
            wins[w < 0 ? 2 : w]++;
            ticks += m.ticks();
            lost[0] += m.fallen(0);
            lost[1] += m.fallen(1);
        }
        System.out.printf("%s v %s: %d-%d, %d undecided, %.0f s, fallen %.1f of %d and %.1f of %d; %.0f ms each%n", args[0], args[1], wins[0], wins[1], wins[2], ticks / 20 / n,
                lost[0] / n, host(args[0]).size(), lost[1] / n, host(args[1]).size(), (System.nanoTime() - t0) / 1e6 / n);
    }

    private static void draw(Meadow m) {
        int w = 100;
        int h = 50;
        char[][] c = new char[h][w];
        for (char[] r : c) {
            java.util.Arrays.fill(r, ' ');
        }
        for (Soldier s : m.field().everybody()) {
            int px = (int) ((s.x() + 50) / 100 * w);
            int py = (int) ((s.z() + 78) / 156 * h);
            if (s.up() && px >= 0 && px < w && py >= 0 && py < h) {
                char k = s.arm() == Arm.HORSE ? 'h' : s.arm() == Arm.BOW ? 'b' : 'f';
                c[py][px] = s.broken() ? (s.side() == 0 ? '.' : ',') : s.side() == 0 ? Character.toUpperCase(k) : k;
            }
        }
        System.out.printf("--- %d s: %d and %d steady%n", m.ticks() / 20, m.field().force(0).steady(), m.field().force(1).steady());
        for (int i = 0; i < 2; i++) {
            StringBuilder b = new StringBuilder("  " + i + " " + m.field().force(i).captain());
            for (Group g : m.field().force(i).groups()) {
                b.append(String.format("  %s %d %s %s at %.0f %.0f to %.0f %.0f", g.name(), g.steady(), g.order(), g.formation(), g.x, g.z, g.goalX, g.goalZ));
            }
            System.out.println(b);
        }
        for (char[] r : c) {
            String line = new String(r).stripTrailing();
            System.out.println("|" + line);
        }
    }
}
