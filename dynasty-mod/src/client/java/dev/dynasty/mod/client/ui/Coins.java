package dev.dynasty.mod.client.ui;

import net.minecraft.network.chat.Component;

/** Money in words: a crown is a hundred pence. */
public final class Coins {
    private Coins() {
    }

    /**
     * @param pence an amount
     * @return crowns and pence, in the player's language
     */
    public static Component of(long pence) {
        long crowns = pence / 100;
        long rest = pence % 100;
        return crowns == 0 ? Component.translatable("dynasty.money.pence", rest)
                : rest == 0 ? Component.translatable("dynasty.money.crowns", crowns, rest) : Component.translatable("dynasty.money.both", crowns, rest);
    }
}
