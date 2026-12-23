package dev.dynasty.combat.battle;

import dev.dynasty.combat.CombatContent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/**
 * Finds the health at which soldiers of every people are a match for their Ostrane counterparts, and writes it into
 * {@code roles.json}. Horse archers have no match: riders with swords never catch them. To be run after any change to weapons, tempers or the rules of battle.
 */
public final class ParityLab {
    private static final int EACH = 30;
    private static final List<List<String>> PEERS = List.of(
            List.of("levy", "vaelmark_bondi", "sarith_guardsman", "druhmar_clansman", "celestine_auxiliary", "grael_marcher"),
            List.of("footman", "vaelmark_huscarl", "sarith_ghulam", "druhmar_warrior", "celestine_legionary", "grael_reaver"),
            List.of("ostrane_knight", "vaelmark_oathsworn", "sarith_immortal", "druhmar_grovewarden", "celestine_praetorian", "grael_blackguard"),
            List.of("ostrane_bowman", "vaelmark_hunter", "sarith_archer", "druhmar_forester", "celestine_sagittary", "grael_jaeger"),
            List.of("ostrane_longbowman", "vaelmark_wolfbow", "sarith_sunbow", "druhmar_greenbow", "celestine_starbow", "grael_marksman"),
            List.of("ostrane_outrider", "vaelmark_outrider", "ostrane_outrider", "druhmar_ridgerider", "celestine_equite", "grael_pricker"),
            List.of("ostrane_lancer", "vaelmark_thane", "sarith_faris", "druhmar_stagward", "celestine_cataphract", "grael_lancer"));
    private static final int[] TIERS = {1, 2, 3, 2, 3, 2, 3};

    private ParityLab() {
    }

    /**
     * @param args {@code roles.json}, battles for each comparison, and {@code write} to change the file
     * @throws IOException if the file cannot be read or written
     */
    public static void main(String[] args) throws IOException {
        Path file = Path.of(args[0]);
        int battles = Integer.parseInt(args[1]);
        CombatContent content = CombatContent.loadBundled();
        Map<String, Integer> found = Collections.synchronizedMap(new TreeMap<>());
        IntStream.range(0, 7 * 5).parallel().forEach(k -> {
            List<String> peers = PEERS.get(k / 5);
            String mine = peers.get(1 + k % 5);
            if (mine.equals(peers.getFirst())) {
                return;
            }
            int tier = TIERS[k / 5];
            double now = content.roles().get(mine).health();
            double low = now * 0.6;
            double high = now * 1.7;
            double at = now;
            StringBuilder said = new StringBuilder();
            for (int step = 0; step < 7; step++) {
                double share = share(content, mine, peers.getFirst(), tier, at, battles, step);
                said.append(String.format(" %.0f:%.2f", at, share));
                if (Math.abs(share - 0.5) < 0.09) {
                    break;
                }
                if (share > 0.5) {
                    high = at;
                } else {
                    low = at;
                }
                // Odds are steep: a small step first, and halves of what is left when that was not enough.
                double guess = at * (1 + (0.5 - share) * 0.22);
                at = step < 3 && guess > low && guess < high ? guess : (low + high) / 2;
            }
            found.put(mine, (int) Math.round(at));
            System.out.println(mine + said);
        });
        if (args.length > 2) {
            String text = Files.readString(file);
            for (Map.Entry<String, Integer> e : found.entrySet()) {
                Matcher m = Pattern.compile("(\"" + e.getKey() + "\": \\{.*?\"health\": )\\d+", Pattern.DOTALL).matcher(text);
                if (!m.find()) {
                    throw new IllegalStateException(e.getKey());
                }
                text = text.substring(0, m.start()) + m.group(1) + e.getValue() + text.substring(m.end());
            }
            Files.writeString(file, text);
        }
    }

    private static double share(CombatContent content, String mine, String other, int tier, double health, int battles, int step) {
        List<Recruit> a = Collections.nCopies(EACH, new Recruit(mine, tier));
        List<Recruit> b = Collections.nCopies(EACH, new Recruit(other, tier));
        CombatContent mended = content.with(content.roles().get(mine).withHealth(health));
        double won = 0;
        for (int i = 0; i < battles; i++) {
            // Both ends of the field in turn.
            boolean first = i % 2 == 0;
            Meadow m = new Meadow(mended, first ? a : b, first ? b : a, new int[] {8, 8}, new double[] {0.5, 0.5}, 77_000L + step * 1000L + i);
            int w = m.fight();
            won += w < 0 ? 0.5 : (w == 0) == first ? 1 : 0;
        }
        return won / battles;
    }
}
