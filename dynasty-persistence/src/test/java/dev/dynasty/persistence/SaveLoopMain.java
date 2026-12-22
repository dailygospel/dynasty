package dev.dynasty.persistence;

import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** Child-process entry point for {@link KillDuringSaveTest}: saves forever with an increasing counter. */
public final class SaveLoopMain {
    private SaveLoopMain() {
    }

    /**
     * @param args {@code <storeRoot>}
     * @throws Exception on failure
     */
    public static void main(String[] args) throws Exception {
        var store = new CampaignStore(Path.of(args[0]), 3);
        String filler = "x".repeat(200_000);
        for (int i = 1; ; i++) {
            Map<String, SectionData> s = new HashMap<>();
            for (String id : new String[] {"kingdoms", "lords", "settlements", "parties", "economy"}) {
                JsonObject o = new JsonObject();
                o.addProperty("counter", i);
                o.addProperty("filler", filler + i);
                s.put(id, new SectionData(1, o));
            }
            store.save("kill-test", s);
            if (i == 1) {
                System.out.println("READY");
                System.out.flush();
            }
        }
    }
}
