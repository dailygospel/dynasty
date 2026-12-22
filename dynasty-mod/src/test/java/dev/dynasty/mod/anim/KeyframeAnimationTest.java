package dev.dynasty.mod.anim;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;

class KeyframeAnimationTest {
    static final String JSON = """
            {"format_version":"1.8.0","animations":{
              "swing":{"animation_length":1.0,"bones":{
                 "arm_r":{"rotation":{"0.0":[0,0,0],"0.5":{"post":[-90,10,0]},"1.0":[0,0,0]}},
                 "head":{"rotation":[5,0,0]}},
                 "timeline":{"0.25":"active_start","0.4":"active_end"}},
              "breathe":{"loop":true,"animation_length":2.0,"bones":{"chest":{"position":{"0.0":[0,0,0],"1.0":[0,1,0],"2.0":[0,0,0]}}}}
            }}""";

    @Test
    void parsesAndInterpolates() {
        Map<String, KeyframeAnimation> all = KeyframeAnimation.parseFile(new StringReader(JSON));
        KeyframeAnimation swing = all.get("swing");
        float[] out = new float[3];
        assertArrayEquals(new float[] {-45, 5, 0}, swing.bones().get("arm_r").rotation().sample(0.25, out), 1e-4F);
        assertArrayEquals(new float[] {-90, 10, 0}, swing.bones().get("arm_r").rotation().sample(0.5, out), 1e-4F);
        assertArrayEquals(new float[] {5, 0, 0}, swing.bones().get("head").rotation().sample(0.9, out), 1e-4F);
        assertArrayEquals(new float[] {0, 0, 0}, swing.bones().get("head").position().sample(0.9, out));
        assertEquals(0.25, swing.markerTime("active_start").orElseThrow());
    }

    @Test
    void loopingAndClamping() {
        Map<String, KeyframeAnimation> all = KeyframeAnimation.parseFile(new StringReader(JSON));
        assertEquals(0.5, all.get("breathe").localTime(2.5), 1e-9);
        assertFalse(all.get("breathe").isFinished(100));
        assertEquals(1.0, all.get("swing").localTime(3.0), 1e-9);
        assertTrue(all.get("swing").isFinished(1.0));
    }

    @Test
    void molangIsRejectedWithLocation() {
        String bad = "{\"animations\":{\"a\":{\"bones\":{\"b\":{\"rotation\":[\"math.sin(q.anim_time)\",0,0]}}}}}";
        var e = assertThrows(IllegalArgumentException.class, () -> KeyframeAnimation.parseFile(new StringReader(bad)));
        assertTrue(e.getMessage().contains("a/b/rotation"), e.getMessage());
    }

    @Test
    void shippedAnimationFilesParse() throws Exception {
        for (String path : new String[] {"/assets/dynasty/geckolib/animations/entity/wanderer.animation.json",
                "/assets/dynasty/player_animations/player.animation.json"}) {
            try (var in = getClass().getResourceAsStream(path)) {
                assertTrue(in != null, "missing " + path);
                var anims = KeyframeAnimation.parseFile(new InputStreamReader(in, StandardCharsets.UTF_8));
                assertTrue(anims.containsKey("attack_one_handed_light_1"), path);
            }
        }
    }
}
