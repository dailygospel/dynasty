package dev.dynasty.mod.net;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Names in sentences. */
class LineTest {
    @Test
    void everyKindOfNameIsFilledIn() {
        Line l = Line.fill("k", "Hold {ost_ford}, then {gra_fire_2}, 5% of {who} and {ost_ford}.", Map.of("ost_ford", "Westerbridge", "gra_fire_2", "Karn", "who", "Maud"));
        assertEquals("Hold %1$s, then %2$s, 5%% of %3$s and %1$s.", l.text());
        assertEquals(List.of("Westerbridge", "Karn", "Maud"), l.args());
    }

    @Test
    void whatNobodyKnowsStaysVisible() {
        assertEquals("Near {nowhere}", Line.fill("k", "Near {nowhere}", Map.of()).text());
    }
}
