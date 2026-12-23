package dev.dynasty.mod.campaign;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.JsonPrimitive;
import dev.dynasty.terrain.LandModel;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class LayoutCodecTest {
    /** Towns in worlds that were begun before this was written down must not move. */
    @Test
    void oldCampaignsKeepTheFirstPlans() {
        assertEquals(Optional.of(1), LayoutCodec.INSTANCE.whenMissing());
    }

    @Test
    void newCampaignsRememberTheirs() {
        assertEquals(LandModel.LAYOUT, LayoutCodec.INSTANCE.decode(LayoutCodec.INSTANCE.encode(LandModel.LAYOUT)));
    }

    @Test
    void plansFromALaterVersionAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> LayoutCodec.INSTANCE.decode(new JsonPrimitive(LandModel.LAYOUT + 1)));
    }
}
