package dev.dynasty.combat;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Armour as a player puts it on: a suit for the body and a helmet, each of some kind and grade. A plain set protects as well as
 * the same kind protects a soldier; but a player also feels its weight.
 */
public final class Gear {
    /** What the player can wear, lightest first. */
    public static final List<String> KINDS = List.of("padded", "leather", "mail", "plate");
    private static final double SUIT = 0.8;
    private static final double HELMET = 1 - SUIT;

    /**
     * One piece.
     *
     * @param armour what soldiers wear of its kind
     * @param burden share of extra stamina that a full set of it costs
     * @param grade how well it is made
     */
    public record Piece(Armour armour, double burden, Grade grade) {
        /** Checks the burden. */
        public Piece {
            if (!(burden >= 0 && burden < 1)) {
                throw new IllegalArgumentException(armour.id() + ": burden is " + burden);
            }
        }
    }

    private Gear() {
    }

    /**
     * @param bare what somebody has on who wears no armour
     * @param suit on the body
     * @param helmet on the head
     * @return both together
     */
    public static Armour worn(Armour bare, Optional<Piece> suit, Optional<Piece> helmet) {
        Map<DamageType, Double> stops = new EnumMap<>(DamageType.class);
        for (DamageType t : DamageType.values()) {
            double r = SUIT * stops(bare, suit, t) + HELMET * stops(bare, helmet, t);
            if (r != 0) {
                stops.put(t, Math.min(Armour.MOST, r));
            }
        }
        return new Armour("worn", stops, SUIT * poise(bare, suit) + HELMET * poise(bare, helmet));
    }

    private static double stops(Armour bare, Optional<Piece> piece, DamageType type) {
        return piece.map(p -> p.grade.stops(p.armour.resistance(type))).orElse(bare.resistance(type));
    }

    private static double poise(Armour bare, Optional<Piece> piece) {
        return piece.map(p -> p.armour.poise() + p.grade.poise()).orElse(bare.poise());
    }

    /**
     * @param suit on the body
     * @param helmet on the head
     * @return multiplier for the stamina that blows and dashes cost
     */
    public static double effort(Optional<Piece> suit, Optional<Piece> helmet) {
        return 1 + SUIT * suit.map(Piece::burden).orElse(0.0) + HELMET * helmet.map(Piece::burden).orElse(0.0);
    }
}
