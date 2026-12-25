package dev.dynasty.mod.campaign;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CampaignManagerTest {
    @Test
    void theRealmsKeepUpWithTheSun() {
        assertEquals(0, CampaignManager.behind(100, 100));
        assertEquals(1, CampaignManager.behind(101, 100));
        assertEquals(24, CampaignManager.behind(124, 100));
    }

    /** Older versions lost a day whenever somebody went to bed again within an hour of getting up. */
    @Test
    void lostDaysAreMadeUpForOneAtATime() {
        long tick = 100;
        int ticks = 0;
        while (CampaignManager.behind(100 + 24 * 3 + 5, tick) > 0) {
            tick += CampaignManager.behind(100 + 24 * 3 + 5, tick);
            ticks++;
        }
        assertEquals(100 + 24 * 3 + 5, tick);
        assertEquals(4, ticks);
    }

    @Test
    void whoeverTurnsTheSunBackDoesNotStopTheRealms() {
        assertEquals(0, CampaignManager.behind(100, 148));
        assertEquals(1, CampaignManager.behind(101, 148));
    }
}
