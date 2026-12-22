package dev.dynasty.core.time;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.LongRange;
import org.junit.jupiter.api.Test;

class CampaignDateTest {
    @Test
    void tickZeroIsFirstHourOfSpring() {
        assertEquals(new CampaignDate(1, Season.SPRING, 1, 0), CampaignDate.fromTick(0));
    }

    @Test
    void boundaries() {
        assertEquals(new CampaignDate(1, Season.SPRING, 2, 0), CampaignDate.fromTick(24));
        assertEquals(new CampaignDate(1, Season.SUMMER, 1, 0), CampaignDate.fromTick(28L * 24));
        assertEquals(new CampaignDate(1, Season.WINTER, 28, 23), CampaignDate.fromTick(CampaignDate.TICKS_PER_YEAR - 1));
        assertEquals(new CampaignDate(2, Season.SPRING, 1, 0), CampaignDate.fromTick(CampaignDate.TICKS_PER_YEAR));
    }

    @Test
    void rejectsInvalid() {
        assertThrows(IllegalArgumentException.class, () -> CampaignDate.fromTick(-1));
        assertThrows(IllegalArgumentException.class, () -> new CampaignDate(1, Season.SPRING, 29, 0));
    }

    @Property
    void roundTrips(@ForAll @LongRange(min = 0, max = 1_000_000_000L) long tick) {
        assertEquals(tick, CampaignDate.fromTick(tick).toTick());
    }

    @Test
    void clockOnlyAdvances() {
        MutableGameClock c = new MutableGameClock(23);
        assertEquals(24, c.advance());
        assertEquals(new CampaignDate(1, Season.SPRING, 2, 0), c.date());
    }
}
