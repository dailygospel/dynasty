package dev.dynasty.mod.client.prefs;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class StopwatchTest {
    @Test
    void tellsTheSlowestHundredthFromTheRest() {
        long[] nanos = new long[200];
        Arrays.fill(nanos, 10_000_000);
        nanos[17] = 40_000_000;
        nanos[90] = 60_000_000;
        Stopwatch.Result r = Stopwatch.Result.of(nanos);
        assertEquals(200 / 2.08, r.average(), 1e-6);
        assertEquals(20, r.low(), 1e-6);
        assertEquals(60, r.worst(), 1e-6);
    }

    @Test
    void aSinglePictureIsItsOwnSlowest() {
        Stopwatch.Result r = Stopwatch.Result.of(new long[] {20_000_000});
        assertEquals(50, r.average(), 1e-6);
        assertEquals(50, r.low(), 1e-6);
    }
}
