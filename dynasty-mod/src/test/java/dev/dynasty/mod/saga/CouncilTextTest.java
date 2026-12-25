package dev.dynasty.mod.saga;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.dynasty.content.GameContent;
import dev.dynasty.core.event.SimpleEventBus;
import dev.dynasty.strategy.diplomacy.Proposal;
import dev.dynasty.strategy.diplomacy.Treaty;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.strategy.war.Cause;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/** Nobody is refused at court without being told why, in words. */
class CouncilTextTest {
    private static final int DAY = 24;

    @Test
    void everyReasonACrownEverHasIsPutIntoWords() throws IOException {
        TreeSet<String> wanted = new TreeSet<>();
        for (long seed = 1; seed <= 4; seed++) {
            Simulation sim = Simulation.create(CampaignSettings.standard(seed), GameContent.loadBundled(), new SimpleEventBus());
            for (int look = 0; look < 60; look++) {
                sim.advance(15 * DAY);
                for (Kingdom a : sim.state().standingKingdoms()) {
                    for (Kingdom b : sim.state().standingKingdoms()) {
                        for (Proposal p : a.id().equals(b.id()) ? new Proposal[0] : Proposal.values()) {
                            sim.counselled(a.id(), b.id(), p).reasons().forEach(r -> wanted.add(Council.because(true, p, r).text()));
                        }
                    }
                }
            }
        }
        assertTrue(wanted.size() > 25, "saw only " + wanted);
        for (Proposal p : Proposal.values()) {
            wanted.addAll(List.of("dynasty.crowns.offer." + p.key(), "dynasty.crowns.offer." + p.key() + ".text", "dynasty.crowns.done." + p.key()));
        }
        for (Cause c : Cause.values()) {
            wanted.add("dynasty.cause." + c.key());
        }
        for (Treaty.Kind k : Treaty.Kind.values()) {
            wanted.add("dynasty.war.sealed." + k.key());
        }
        try (InputStream in = CouncilTextTest.class.getResourceAsStream("/assets/dynasty/lang/en_us.json")) {
            JsonObject words = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            assertEquals(List.of(), wanted.stream().filter(k -> !words.has(k)).toList());
        }
    }
}
