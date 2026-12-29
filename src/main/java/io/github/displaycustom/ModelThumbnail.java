package io.github.displaycustom;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Base-pose geometry, fitted into one model-picker card. */
final class ModelThumbnail {
    private static final int DISPLAY_LIMIT = 96;
    record Part(Model.Part part, Matrix4f transform, Model.TextValue text) {}
    private record Candidate(Part part, float area) {}
    private final List<Part> parts;

    ModelThumbnail(Model model) {
        var hidden = new HashSet<String>();
        if (model.actionMenu() != null && model.actionMenu().initiallyHidden() != null)
            for (String id : model.actionMenu().initiallyHidden()) hidden.addAll(DisplayCustomPlugin.menuParts(model, id));
        if (model.equipmentAppearance() != null)
            for (var rule : model.equipmentAppearance()) if (rule.show() != null)
                for (String id : rule.show()) hidden.addAll(DisplayCustomPlugin.menuParts(model, id));

        var sampler = new Model.PoseSampler(model);
        var pose = sampler.sample(sampler.input(List.of(), 0, 0, 0, null, null));
        var min = new Vector3f(Float.POSITIVE_INFINITY);
        var max = new Vector3f(Float.NEGATIVE_INFINITY);
        var candidates = new ArrayList<Candidate>();
        for (int i = 0; i < pose.length; i++) {
            var part = model.parts().get(i);
            if (part.heldItem() != null || hidden.contains(part.id()) || !pose[i].motion().visible()) continue;
            var transform = new Matrix4f().rotationY(.18f).mul(pose[i].matrix());
            var partMin = new Vector3f(Float.POSITIVE_INFINITY);
            var partMax = new Vector3f(Float.NEGATIVE_INFINITY);
            addBounds(part.entityType(), transform, partMin, partMax);
            min.min(partMin);
            max.max(partMax);
            float area = (partMax.x - partMin.x) * (partMax.y - partMin.y);
            candidates.add(new Candidate(new Part(part, transform, pose[i].text()), area));
        }
        if (candidates.isEmpty()) {
            parts = List.of();
            return;
        }
        var size = new Vector3f(max).sub(min);
        float factor = Math.min(.32f / Math.max(size.x, .01f), .275f / Math.max(size.y, .01f));
        factor = Math.min(factor, .16f / Math.max(size.z, .01f));
        var fit = new Matrix4f().scale(factor)
            .translate(-(min.x + max.x) / 2, -(min.y + max.y) / 2, -min.z);
        if (candidates.size() > DISPLAY_LIMIT) candidates.sort(Comparator.comparingDouble(Candidate::area).reversed());
        parts = candidates.stream().limit(DISPLAY_LIMIT).map(Candidate::part)
            .map(part -> new Part(part.part(), new Matrix4f(fit).mul(part.transform()), part.text())).toList();
    }

    private static void addBounds(String type, Matrix4f transform, Vector3f min, Vector3f max) {
        float start = "block".equals(type) ? 0 : -.5f;
        var point = new Vector3f();
        for (int corner = 0; corner < 8; corner++) {
            float z = "text".equals(type) ? 0 : start + (corner >> 2);
            transform.transformPosition(start + (corner & 1), start + ((corner >> 1) & 1), z, point);
            min.min(point);
            max.max(point);
        }
    }

    List<Part> parts() { return parts; }
}
