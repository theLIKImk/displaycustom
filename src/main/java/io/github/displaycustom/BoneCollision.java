package io.github.displaycustom;

import java.util.List;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Model-local contact constraints for angular springs. Each test uses authored collider transforms. */
final class BoneCollision {
    private static final float RAD = (float) (Math.PI / 180);
    private static final float[] RECOVERY = {0, -.25f, .25f, -.5f, .5f, -.75f, .75f, -1, 1};

    record Box(Matrix4f boneToBox, float[] center, float[] size) {}

    private final List<float[]> points;
    private final Box[] boxes;
    private final float margin;
    private final float[] scale, pivot;
    private final Matrix4f rotation = new Matrix4f();
    private final Matrix4f toBox = new Matrix4f();
    private final Matrix4f startRotation = new Matrix4f();
    private final Matrix4f startToBox = new Matrix4f();
    private final Vector3f point = new Vector3f();
    private final Vector3f start = new Vector3f();

    BoneCollision(Model.Contact contact, Box[] boxes, float[] scale, float[] pivot) {
        this.points = contact.points();
        this.boxes = boxes;
        this.margin = contact.margin();
        this.scale = scale;
        this.pivot = pivot;
    }

    SecondaryMotion.Joint resolve(SecondaryMotion.Joint requested, SecondaryMotion.Joint previous, float limit) {
        float x = previous == null ? 0 : previous.x(), z = previous == null ? 0 : previous.z();
        float targetX = requested.x(), targetZ = requested.z();
        if ((x != targetX || z != targetZ) && clear(x, z)) {
            // Walk the angular path from the last safe pose so a fast swing cannot jump to the far side.
            int steps = (int) Math.ceil(Math.max(Math.abs(targetX - x), Math.abs(targetZ - z)) / 2);
            for (int step = 1; step <= steps; step++) {
                float fraction = (float) step / steps;
                float low = (float) (step - 1) / steps, high = fraction;
                float fromX = lerp(x, targetX, low), fromZ = lerp(z, targetZ, low);
                if (clearPath(fromX, fromZ, lerp(x, targetX, high), lerp(z, targetZ, high))) continue;
                for (int refinement = 0; refinement < 6; refinement++) {
                    float mid = (low + high) / 2;
                    if (clearPath(fromX, fromZ, lerp(x, targetX, mid), lerp(z, targetZ, mid))) low = mid;
                    else high = mid;
                }
                return stopped(requested, lerp(x, targetX, low), lerp(z, targetZ, low));
            }
            return requested;
        }
        if (clear(targetX, targetZ)) return requested;
        // Animation may move a collider onto the last pose. Find the nearest available angular pose.
        float best = Float.POSITIVE_INFINITY;
        for (float pitch : RECOVERY) for (float roll : RECOVERY) {
            float candidateX = limit * pitch, candidateZ = limit * roll;
            float dx = candidateX - targetX, dz = candidateZ - targetZ;
            float cost = dx * dx + dz * dz;
            if (cost >= best || !clear(candidateX, candidateZ)) continue;
            best = cost;
            x = candidateX;
            z = candidateZ;
        }
        return Float.isFinite(best) ? stopped(requested, x, z) : requested;
    }

    private boolean clear(float x, float z) {
        return clearPath(x, z, x, z);
    }

    private boolean clearPath(float fromX, float fromZ, float x, float z) {
        boolean sweep = fromX != x || fromZ != z;
        shape(rotation, x, z);
        if (sweep) shape(startRotation, fromX, fromZ);
        for (Box box : boxes) {
            if (box == null) continue;
            box.boneToBox.mul(rotation, toBox);
            if (sweep) box.boneToBox.mul(startRotation, startToBox);
            for (float[] probe : points) {
                toBox.transformPosition(point.set(probe[0], probe[1], probe[2]));
                if (Math.abs(point.x - box.center[0]) < box.size[0] / 2 + margin
                    && Math.abs(point.y - box.center[1]) < box.size[1] / 2 + margin
                    && Math.abs(point.z - box.center[2]) < box.size[2] / 2 + margin) return false;
                if (sweep) {
                    startToBox.transformPosition(start.set(probe[0], probe[1], probe[2]));
                    if (crossesBox(box)) return false;
                }
            }
        }
        return true;
    }

    private void shape(Matrix4f matrix, float x, float z) {
        matrix.rotationX(x * RAD).rotateZ(z * RAD).scale(scale[0], scale[1], scale[2]);
        if (pivot != null) matrix.translate(-pivot[0], -pivot[1], -pivot[2]);
    }

    private boolean crossesBox(Box box) {
        float entry = 0, exit = 1;
        for (int axis = 0; axis < 3; axis++) {
            float from = start.get(axis) - box.center[axis];
            float direction = point.get(axis) - start.get(axis);
            float extent = box.size[axis] / 2 + margin;
            if (direction == 0) {
                if (Math.abs(from) >= extent) return false;
                continue;
            }
            float a = (-extent - from) / direction, b = (extent - from) / direction;
            entry = Math.max(entry, Math.min(a, b));
            exit = Math.min(exit, Math.max(a, b));
            if (entry >= exit) return false;
        }
        return true;
    }

    private static float lerp(float from, float to, float fraction) {
        return from + (to - from) * fraction;
    }

    private static SecondaryMotion.Joint stopped(SecondaryMotion.Joint joint, float x, float z) {
        return joint.withAngles(x, z, 0, 0);
    }
}
