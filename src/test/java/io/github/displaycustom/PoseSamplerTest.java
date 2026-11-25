package io.github.displaycustom;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PoseSamplerTest {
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
