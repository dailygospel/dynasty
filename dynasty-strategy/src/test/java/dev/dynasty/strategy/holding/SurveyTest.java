package dev.dynasty.strategy.holding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.strategy.Worlds;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SurveyTest {
    private static final BuildingType SMITHY = HoldingRules.loadBundled(Worlds.CONTENT).buildings().get("smithy");
    private static final Box PLOT = new Box(0, 0, 0, 7, 5, 7);

    /** A little world made of single cells: {@code #} is firm, anything else but a space is a fitting. */
    private static final class Plot implements Survey.Sight {
        private final Map<String, String> cells = new HashMap<>();

        void put(int x, int y, int z, String what) {
            cells.put(x + "," + y + "," + z, what);
        }

        @Override
        public Survey.Cell cell(int x, int y, int z) {
            String c = cells.getOrDefault(x + "," + y + "," + z, "");
            return c.isEmpty() ? Survey.Cell.OPEN : c.equals("#") ? Survey.Cell.FIRM : Survey.Cell.OTHER;
        }

        @Override
        public String fitting(int x, int y, int z) {
            String c = cells.getOrDefault(x + "," + y + "," + z, "");
            return c.equals("#") ? "" : c;
        }
    }

    /** Four walls, a floor and a roof at the given height, with room for a smith. */
    private static Plot hut(int roof) {
        Plot p = new Plot();
        for (int x = 0; x <= 7; x++) {
            for (int z = 0; z <= 7; z++) {
                p.put(x, 0, z, "#");
                p.put(x, roof, z, "#");
                for (int y = 1; y < roof; y++) {
                    if (x == 0 || z == 0 || x == 7 || z == 7) {
                        p.put(x, y, z, "#");
                    }
                }
            }
        }
        p.put(1, 1, 1, "anvil");
        p.put(2, 1, 1, "furnace");
        return p;
    }

    @Test
    void aSmithyNeedsAnAnvilAFurnaceAndARoof() {
        Plot p = hut(4);
        Survey s = Survey.of(PLOT, p);
        assertEquals(34, s.found().get(Survey.ROOF), "all the floor but where the anvil and the furnace stand");
        assertEquals(5, s.found().get(Survey.HEIGHT));
        assertTrue(s.missing(SMITHY).isEmpty());

        p.put(1, 1, 1, "");
        assertEquals(Map.of("anvil", 1), Survey.of(PLOT, p).missing(SMITHY));
        p.put(1, 1, 1, "anvil");
        for (int x = 1; x < 7; x++) {
            p.put(x, 4, 1, "");
            p.put(x, 4, 2, "");
        }
        assertEquals(Map.of("roof", 6), Survey.of(PLOT, p).missing(SMITHY));
    }

    @Test
    void aCeilingTooLowIsNoRoom() {
        assertEquals(0, Survey.of(PLOT, hut(2)).found().get(Survey.ROOF));
    }

    @Test
    void anEmptyPlotIsNothing() {
        Survey s = Survey.of(PLOT, new Plot());
        assertEquals(0, s.found().get(Survey.HEIGHT));
        assertFalse(s.missing(SMITHY).isEmpty());
    }

    @Test
    void boxesMeetWhenTheyShareABlock() {
        Box a = Box.between(5, 9, 5, 0, 0, 0);
        assertEquals(new Box(0, 0, 0, 5, 9, 5), a);
        assertTrue(a.meets(new Box(5, 9, 5, 8, 12, 8)));
        assertFalse(a.meets(new Box(6, 0, 0, 8, 9, 8)));
        assertTrue(a.has(0, 0, 0) && !a.has(6, 0, 0));
    }
}
