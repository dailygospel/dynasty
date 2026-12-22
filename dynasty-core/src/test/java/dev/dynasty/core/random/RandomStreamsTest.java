package dev.dynasty.core.random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

class RandomStreamsTest {
    @Test
    void sameSeedAndNameGiveSameSequence() {
        var a = new RandomStreams(42).stream("worldgen/regions");
        var b = new RandomStreams(42).stream("worldgen/regions");
        for (int i = 0; i < 100; i++) {
            assertEquals(a.nextLong(), b.nextLong());
        }
    }

    @Test
    void differentNamesAndSeedsDiffer() {
        var s = new RandomStreams(42);
        assertNotEquals(s.streamSeed("a"), s.streamSeed("b"));
        assertNotEquals(s.streamSeed("a"), new RandomStreams(43).streamSeed("a"));
    }

    /**
     * Golden values: the derivation is part of the world-generation contract. If this test fails, every existing
     * campaign seed now generates a different world. Change it only together with a save-format version bump.
     */
    @Test
    void derivationIsFrozen() {
        var s = new RandomStreams(12345L);
        assertEquals(GOLDEN_A, s.streamSeed("worldgen/regions"));
        assertEquals(GOLDEN_B, s.streamSeed("history"));
    }

    static final long GOLDEN_A = 5789924295829110833L;
    static final long GOLDEN_B = 6941871824941904481L;
}
