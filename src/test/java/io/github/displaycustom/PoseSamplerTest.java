package io.github.displaycustom;

import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PoseSamplerTest {
    @Test void deepBoneChainsValidateAndSampleWithAndWithoutInheritedGaze() {
        int count = 4_096;
        var groups = new java.util.StringJoiner(",");
        for (int i = count - 1; i >= 0; i--) {
            String extra = i == 0 ? ",\"tags\":[\"head\"]" : ",\"group\":\"g" + (i - 1) + "\"";
            if (i == count - 1) extra += ",\"look\":{\"yawScale\":0,\"pitchScale\":0,\"maxYaw\":180,\"maxUp\":90,\"maxDown\":90,\"lift\":0}";
            groups.add("""
                {"id":"g%d","kind":"bone","position":[0,0.015625,0],"rotation":[0,0,0],"scale":[1,1,1]%s}""".formatted(i, extra));
        }
        var json = """
            {"version":15,"name":"deep","groups":[%s],"parts":[
              {"id":"tip","group":"g%d","type":"item","position":[1,0,0],"rotation":[0,0,0],"scale":[1,1,1]},
              {"id":"parent_tip","group":"g%d","type":"item","position":[1,0,0],"rotation":[0,0,0],"scale":[1,1,1]}]}
            """.formatted(groups, count - 1, count - 2);
        var model = Model.read(new StringReader(json));
        assertEquals(count, model.groups().size());
        var sampler = new Model.PoseSampler(model);
        var poses = sampler.sample(sampler.input(List.of(), 0, 90, 0, null, null));
        assertTrue(poses[0].matrix().getTranslation(new Vector3f()).equals(new Vector3f(1, 64, 0), 1e-5f));
        assertTrue(poses[1].matrix().getTranslation(new Vector3f()).equals(new Vector3f(0, 64 - .015625f, 1), 1e-5f));
        assertTrue(model.matrix(model.parts().getFirst(), List.of(), 0, true, 90, 0).equals(poses[0].matrix(), 1e-5f));
        assertThrows(IllegalArgumentException.class, () -> Model.read(new StringReader(
            json.replace("\"tags\":[\"head\"]", "\"group\":\"g4095\""))));
    }

    @Test void independentChildDropsOnlyParentGazeAndRetainsItsAnimation() {
        String source = """
            {"version":15,"name":"independent_look","groups":[
              {"id":"head","tags":["head"],"position":[0,1,0],"rotation":[0,0,0],"scale":[1,1,1],
               "look":{"yawScale":1,"pitchScale":0.8,"maxYaw":80,"maxUp":38,"maxDown":32,"lift":0.10625}},
              {"id":"bridge","group":"head","position":[0,0,0],"rotation":[0,0,0],"scale":[1,1,1]},
              {"id":"hair","group":"bridge","position":[0,0,-0.4],"rotation":[0,0,0],"scale":[1,1,1],
               "look":{"yawScale":0.18,"pitchScale":0.08,"maxYaw":13,"maxUp":1.5,"maxDown":5,"lift":0}}],
              "parts":[
                {"id":"face","group":"head","type":"item","position":[0,0,0],"rotation":[0,0,0],"scale":[1,1,1]},
                {"id":"strand","group":"hair","tags":["head"],"type":"item","position":[0,0,0],"rotation":[0,0,0],"scale":[1,1,1]}],
              "animations":{"pose":{"duration":1,"loop":false,"tracks":{"head":[
                {"time":0,"position":[0,1,0],"rotation":[-30,0,0],"scale":[1,1,1]}]}}}}
            """;
        var model = Model.read(new StringReader(source));
        var sampler = new Model.PoseSampler(model);
        var clip = List.of("pose");
        float rad = (float) (Math.PI / 180);
        var expectedHead = new Matrix4f().translation(0, 1 + .10625f * (float) Math.sin(8 * rad), 0)
            .rotateY(-80 * rad).rotateX(-38 * rad);
        var expectedHair = new Matrix4f().translation(0, 1, 0).rotateX(-30 * rad)
            .translate(0, 0, -.4f).rotateY(-13 * rad).rotateX(-1.5f * rad);
        var frame = sampler.sample(sampler.input(clip, 0, 100, -90, null, null));
        assertTrue(expectedHead.equals(frame[0].matrix(), 1e-5f));
        assertTrue(expectedHair.equals(frame[1].matrix(), 1e-5f));
        for (int i = 0; i < frame.length; i++)
            assertTrue(frame[i].matrix().equals(model.matrix(model.parts().get(i), clip, 0, true, 100, -90, (Model.Layer) null, null), 1e-5f));
        var withoutTags = Model.read(new StringReader(source.replace("\"tags\":[\"head\"],", "")));
        var independent = new Model.PoseSampler(withoutTags);
        assertTrue(expectedHair.equals(independent.sample(independent.input(clip, 0, 100, -90, null, null))[1].matrix(), 1e-5f));
        assertThrows(IllegalArgumentException.class, () -> Model.read(new StringReader(source.replace("\"maxUp\":38", "\"maxUp\":91"))));
        assertThrows(IllegalArgumentException.class, () -> Model.read(new StringReader(source.replace("\"lift\":0.10625", "\"lift\":\"0.10625\""))));
    }

    @Test void batchedSamplerMatchesIndividualSampling() throws Exception {
        for (String name : List.of("demo", "motion_demo", "text_style_demo", "humanoid_demo", "advanced_demo", "studio_demo")) {
            try (var reader = new InputStreamReader(getClass().getResourceAsStream("/fixtures/" + name + ".json"),
                    StandardCharsets.UTF_8)) {
                Model model = Model.read(reader).validate();
                Model.PoseSampler sampler = new Model.PoseSampler(model);
                var names = model.animations() == null ? List.<String>of() : List.copyOf(model.animations().keySet());
                checkFrame(model, sampler, List.of(), 0, null, null);
                for (String clipName : names) {
                    var clip = model.animations().get(clipName);
                    var overlay = new Model.Animation(clip.duration(), clip.loop(), clip.tracks(), clip.sounds(),
                        clip.interpolation(), clip.tags(), clip.itemUse(), true);
                    for (double time : new double[]{0, .2, clip.duration() / 2.0, clip.duration(), clip.duration() + .1}) {
                        checkFrame(model, sampler, List.of(clipName), time, null, null);
                        checkFrame(model, sampler, names, time, new Model.Layer(clip, time * .6),
                            new Model.Layer(overlay, time * .8));
                    }
                }
            }
        }
    }

    private static void checkFrame(Model model, Model.PoseSampler sampler, List<String> names, double time,
                                   Model.Layer action, Model.Layer reaction) {
        var frame = sampler.sample(new Model.PoseInput(names, time, 32, -11, action, reaction));
        var base = names.isEmpty() ? null : model.animations().get(names.getFirst());
        var visible = new HashMap<String, Matrix4f>();
        float top = 0;
        for (int index = 0; index < frame.length; index++) {
            var part = model.parts().get(index);
            var expected = model.matrix(part, names, time, true, 32, -11, action, reaction);
            var actual = frame[index];
            assertTrue(expected.equals(actual.matrix(), 1e-5f), () -> model.name() + "/" + part.id() + " at " + time);
            assertEquals(model.motion(part, base, time, true, action, reaction), actual.motion());
            assertEquals(action != null && model.affectedBy(part, action.clip())
                || reaction != null && model.affectedBy(part, reaction.clip()), actual.overlaid());
            if (part.entityType().equals("text")) {
                assertEquals(model.layeredText(part, base, time, action, reaction), actual.text());
            }
            if (actual.motion().visible()) {
                visible.put(part.id(), actual.matrix());
                top = Math.max(top, cornerTop(part, expected));
            }
        }
        assertEquals(top, model.topHeight(visible), 1e-5f);
    }

    private static float cornerTop(Model.Part part, Matrix4f matrix) {
        if (part.entityType().equals("text")) return matrix.m31();
        float offset = part.entityType().equals("block") ? 0 : -.5f;
        float top = Float.NEGATIVE_INFINITY;
        for (int corner = 0; corner < 8; corner++) {
            var point = new Vector3f((corner & 1) + offset, (corner >> 1 & 1) + offset, (corner >> 2 & 1) + offset);
            top = Math.max(top, matrix.transformPosition(point).y);
        }
        return top;
    }
}
