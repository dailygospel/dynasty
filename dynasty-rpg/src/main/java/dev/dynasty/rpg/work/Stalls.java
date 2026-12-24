package dev.dynasty.rpg.work;

import dev.dynasty.combat.mounted.Breed;
import dev.dynasty.rpg.company.Mount;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.SplittableRandom;

/** The horses behind an inn. Whoever comes back after some days finds others. */
public final class Stalls {
    /** Fewest horses that are for sale. */
    public static final int FEWEST = 3;
    /** Most horses that are for sale. */
    public static final int MOST = 5;
    /** Days until other horses stand there. */
    public static final int STAY = 4;

    /**
     * A horse for sale.
     *
     * @param horse horse
     * @param price pence
     */
    public record Offer(Mount horse, long price) {
    }

    private Stalls() {
    }

    /**
     * There is always one of the cheapest kind that costs no more than usual, and always one of another kind. The dearer a kind, the
     * rarer it is. No two horses share a name or a coat.
     *
     * @param random dice, thrown the same way for the same inn and days
     * @param kinds what kinds are sold here, and what a plain one costs
     * @param names names for horses, at least as many as stalls
     * @param coats how many coats there are, at least as many as stalls
     * @return horses, the cheapest first
     */
    public static List<Offer> offers(SplittableRandom random, List<Ware> kinds, List<String> names, int coats) {
        Ware plain = kinds.stream().min(Comparator.comparingLong(Ware::price)).orElseThrow();
        List<Ware> others = kinds.stream().filter(w -> w != plain).toList();
        List<String> called = new ArrayList<>(names);
        List<Integer> coloured = new ArrayList<>();
        for (int i = 0; i < coats; i++) {
            coloured.add(i);
        }
        int many = FEWEST + random.nextInt(MOST - FEWEST + 1);
        List<Offer> out = new ArrayList<>();
        for (int i = 0; i < many; i++) {
            Ware kind = i == 0 ? plain : draw(random, i == 1 ? others : kinds);
            Breed breed = Breed.any(random);
            if (i == 0 && breed.worth() > 0) {
                breed = breed.opposite();
            }
            Mount m = new Mount(kind.horse(), coloured.remove(random.nextInt(coloured.size())), 0, called.remove(random.nextInt(called.size())), breed);
            out.add(new Offer(m, worth(m, kinds)));
        }
        out.sort(Comparator.comparingLong(Offer::price));
        return List.copyOf(out);
    }

    private static Ware draw(SplittableRandom random, List<Ware> kinds) {
        double left = random.nextDouble() * kinds.stream().mapToDouble(w -> 1.0 / w.price()).sum();
        for (Ware w : kinds) {
            left -= 1.0 / w.price();
            if (left < 0) {
                return w;
            }
        }
        return kinds.getLast();
    }

    /**
     * @param horse a horse
     * @param kinds what kinds are sold, and what a plain one costs
     * @return pence it is worth, in whole tens; 0 for a kind nobody sells
     */
    public static long worth(Mount horse, List<Ware> kinds) {
        return kinds.stream().filter(w -> w.horse().equals(horse.kind())).findFirst().map(w -> Math.round(w.price() * (1 + horse.breed().worth() / 100) / 10) * 10).orElse(0L);
    }
}
