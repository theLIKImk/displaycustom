package io.github.displaycustom;

import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.joml.Matrix4f;
import org.joml.Vector3f;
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

    @Test void capeAndHairContactSurvivesAnimationAndHeadLook() throws Exception {
        var json = Files.readString(Path.of("docs/examples/bone_collision_demo.json"));
        var model = Model.read(new StringReader(json));
        assertThrows(IllegalArgumentException.class, () -> Model.read(new StringReader(json.replace("\"version\": 15", "\"version\": 14"))));
        assertThrows(IllegalArgumentException.class, () -> Model.read(new StringReader(json.replace("\"targets\": [\"torso\"]", "\"targets\": [\"head\"]"))));
        assertThrows(IllegalArgumentException.class, () -> Model.read(new StringReader(json.replace("\"margin\": 0.012", "\"margin\": \"0.012\""))));
        var sampler = new Model.PoseSampler(model);
        int cape = partIndex(model, "cape_hem"), hair = partIndex(model, "hair_lock"), coat = partIndex(model, "coat");
        int face = partIndex(model, "face");
        UUID world = UUID.randomUUID();
        SecondaryMotion.State previous = null;
        boolean swungFreely = false;
        for (int tick = 0; tick <= 60; tick++) {
            var input = sampler.input(List.of("lean"), tick / 20.0, 75, -90, null, null);
            double walk = tick < 20 ? -tick * .11 : (Math.min(tick, 40) - 40) * .11;
            var body = new SecondaryMotion.Body(tick, world, 0, 64, walk, Math.min(tick, 20) * 8, false);
            var frame = sampler.sample(input, body, previous);
            var staticPose = sampler.sample(input);
            previous = frame.state();
            assertEquals(staticPose[coat].matrix(), frame.parts()[coat].matrix());
            assertTrue(staticPose[cape].matrix().equals(model.matrix(model.parts().get(cape), List.of("lean"),
                tick / 20.0, true, 75, -90), 1e-5f));
            assertClear(frame.parts()[coat].matrix(), frame.parts()[cape].matrix(), new Vector3f(.5f, .0882353f, 1), .012f);
            assertClear(frame.parts()[coat].matrix(), frame.parts()[hair].matrix(), new Vector3f(.0333333f, .01785714f, 1), .016f);
            var root = frame.parts()[hair].matrix().transformPosition(new Vector3f(.5f, 1, .5f));
            var scalp = frame.parts()[face].matrix().transformPosition(new Vector3f(.5f, .8f, .025f));
            assertTrue(root.equals(scalp, 1e-5f), "hair root must stay attached to the moving head");
            swungFreely |= !staticPose[cape].matrix().equals(frame.parts()[cape].matrix(), 1e-4f);
        }
        assertTrue(swungFreely);
    }

    @Test void turningTheHeadWhipsTheHairAndFallingRaisesBothTips() throws Exception {
        Model model;
        try (var reader = Files.newBufferedReader(Path.of("docs/examples/bone_collision_demo.json"))) {
            model = Model.read(reader);
        }
        var sampler = new Model.PoseSampler(model);
        UUID world = UUID.randomUUID();
        var neutral = sampler.input(List.of(), 0, 0, 0, null, null);
        var first = sampler.sample(neutral, new SecondaryMotion.Body(1, world, 0, 64, 0, 0, false), null);
        var turned = sampler.sample(sampler.input(List.of(), 0, 45, 0, null, null),
            new SecondaryMotion.Body(2, world, 0, 64, 0, 0, false), first.state());
        assertEquals(first.parts()[partIndex(model, "cape_hem")].matrix(), turned.parts()[partIndex(model, "cape_hem")].matrix());
        assertTrue(Math.abs(turned.state().joints()[3].z()) > 5);
        var fallen = first;
        for (int tick = 2; tick <= 8; tick++)
            fallen = sampler.sample(neutral, new SecondaryMotion.Body(tick, world, 0, 64 - .5 * (tick - 1), 0, 0, false), fallen.state());
        for (String tip : List.of("cape_hem", "hair_lock")) {
            int index = partIndex(model, tip);
            float idleY = first.parts()[index].matrix().transformPosition(new Vector3f(.5f, 0, .5f)).y;
            float liftedY = fallen.parts()[index].matrix().transformPosition(new Vector3f(.5f, 0, .5f)).y;
            assertTrue(liftedY > idleY + .12f, tip + " should lift on downward movement");
        }
    }

    @Test void continuousContactBlocksThinBoxesAndTurnInPlaceDrivesSpring() {
        var contact = new Model.Contact(List.of("body"), List.of(new float[]{0, -1, 0}), 0, 6);
        var settings = new Model.Physics(3, .65f, 5, 45, contact);
        var first = SecondaryMotion.step(settings, null, 0, 0, 0, 0, 1, 0, 0);
        var turned = SecondaryMotion.step(settings, first, .05, 0, 0, 0, 1, 0, Math.toRadians(25));
        assertTrue(turned.z() < -1);
        var box = new BoneCollision.Box(new Matrix4f(), new float[]{0, -.999f, .023f}, new float[]{.05f, .08f, .01f});
        var resolver = new BoneCollision(contact, new BoneCollision.Box[]{box}, new float[]{1, 1, 1}, null);
        var fast = first.withAngles(-45, 0, -60, 0);
        var corrected = resolver.resolve(fast, first, 45);
        assertTrue(corrected.x() < 0 && corrected.x() > -2, "swing must stop on the starting side");
        assertEquals(0f, corrected.vx());
    }

    private static void assertClear(Matrix4f body, Matrix4f branch, Vector3f probe, float margin) {
        var point = new Matrix4f(body).invertAffine().transformPosition(branch.transformPosition(probe));
        boolean inside = point.x > -margin / .52 + .002 && point.x < 1 + margin / .52 - .002
            && point.y > -margin / .76 + .002 && point.y < 1 + margin / .76 - .002
            && point.z > -margin / .36 + .002 && point.z < 1 + margin / .36 - .002;
        assertFalse(inside, "probe inside body: " + point);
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
