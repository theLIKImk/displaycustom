package io.github.displaycustom;

import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SecondaryMotionTest {
    @Test void physicsRequiresV10AndNumericParameters() {
        String json = """
            {"version":%d,"name":"rig",
             "parts":[{"id":"hair","material":"IRON_BLOCK","position":[0,0,0],"rotation":[0,0,0],"scale":[1,1,1]}],
             "groups":[{"id":"joint","position":[0,0,0],"rotation":[0,0,0],"scale":[1,1,1],
                        "physics":{"frequency":%s,"damping":0.7,"response":4,"maxAngle":15}}]}
            """;
        assertEquals(2.5f, Model.read(new StringReader(json.formatted(10, "2.5"))).groups().getFirst().physics().frequency());
        assertThrows(IllegalArgumentException.class, () -> Model.read(new StringReader(json.formatted(9, "2.5"))));
        assertThrows(IllegalArgumentException.class, () -> Model.read(new StringReader(json.formatted(10, "\"2.5\""))));
        assertThrows(IllegalArgumentException.class, () -> Model.read(new StringReader(json.formatted(10, "7"))));
    }

    @Test void whaleHairRespondsIndependentlyAndSettlesBackToTheAnimatedPose() throws Exception {
        Model whale;
        try (var reader = new InputStreamReader(getClass().getResourceAsStream("/models/whale_girl.json"),
                StandardCharsets.UTF_8)) {
            whale = Model.read(reader);
        }
        var sampler = new Model.PoseSampler(whale);
        var input = sampler.input(List.of("stand"), .15, 12, -5, null, null);
        UUID world = UUID.randomUUID();
        var neutral = sampler.sample(input);
        var first = sampler.sample(input, body(world, 1, 0), null);
        var moved = sampler.sample(input, body(world, 2, .2), first.state());
        var standing = sampler.sample(input, body(world, 2, 0), first.state());
        int hair = partIndex(whale, "left_side_hair_2");
        int eye = partIndex(whale, "left_eye_white");
        assertTrue(moved.state().moving());
        assertFalse(standing.state().moving());
        assertFalse(neutral[hair].matrix().equals(moved.parts()[hair].matrix(), 1e-5f));
        assertEquals(neutral[eye].matrix(), moved.parts()[eye].matrix());
        assertEquals(neutral[hair].matrix(), standing.parts()[hair].matrix());
        var teleported = sampler.sample(input, body(world, 3, 32), moved.state());
        assertFalse(teleported.state().moving());
        assertEquals(neutral[hair].matrix(), teleported.parts()[hair].matrix());

        for (int tick = 3; tick < 65; tick++) moved = sampler.sample(input, body(world, tick, .2), moved.state());
        assertFalse(moved.state().moving());
        assertEquals(neutral[hair].matrix(), moved.parts()[hair].matrix());
    }

    private static int partIndex(Model model, String id) {
        for (int index = 0; index < model.parts().size(); index++) {
            if (model.parts().get(index).id().equals(id)) return index;
        }
        throw new AssertionError(id);
    }

    private static SecondaryMotion.Body body(UUID world, long tick, double z) {
        return new SecondaryMotion.Body(tick, world, 0, 64, z, 0, false);
    }
}
