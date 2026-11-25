package io.github.displaycustom;

import java.util.UUID;

/** Damped angular springs driven by each marked joint's movement in world space. */
final class SecondaryMotion {
    private SecondaryMotion() {}

    record Body(long tick, UUID world, double x, double y, double z, float yaw, boolean sleeping) {
        boolean samePlacement(Body other) {
            return world.equals(other.world) && x == other.x && y == other.y && z == other.z
                && yaw == other.yaw && sleeping == other.sleeping;
        }

        boolean continuousFrom(Body other) {
            return !sleeping && tick > other.tick && !discontinuousFrom(other);
        }

        boolean discontinuousFrom(Body other) {
            double dx = x - other.x, dy = y - other.y, dz = z - other.z;
            return !world.equals(other.world) || sleeping != other.sleeping || dx * dx + dy * dy + dz * dz > 16;
        }
    }

    record Joint(double anchorX, double anchorZ, float x, float z, float vx, float vz) {
        boolean moving() {
            return x != 0 || z != 0 || vx != 0 || vz != 0;
        }
    }

    record State(Body body, Joint[] joints, boolean moving) {}

    static Joint step(Model.Physics settings, Joint previous, double seconds, double anchorX, double anchorZ,
                      double cosYaw, double sinYaw) {
        if (previous == null || seconds <= 0) return new Joint(anchorX, anchorZ, 0, 0, 0, 0);
        double dx = anchorX - previous.anchorX, dz = anchorZ - previous.anchorZ;
        if (dx * dx + dz * dz > 16) return new Joint(anchorX, anchorZ, 0, 0, 0, 0);

        double localX = (cosYaw * dx + sinYaw * dz) / seconds;
        double localZ = (cosYaw * dz - sinYaw * dx) / seconds;
        float limit = settings.maxAngle();
        float targetX = (float) Math.clamp(localZ * settings.response(), -limit, limit);
        float targetZ = (float) Math.clamp(-localX * settings.response(), -limit, limit);
        if (Math.abs(targetX) < .025f) targetX = 0;
        if (Math.abs(targetZ) < .025f) targetZ = 0;
        if (!previous.moving() && targetX == 0 && targetZ == 0) return new Joint(anchorX, anchorZ, 0, 0, 0, 0);

        float x = previous.x, z = previous.z, vx = previous.vx, vz = previous.vz;
        float omega = (float) (2 * Math.PI * settings.frequency());
        float stiffness = omega * omega, damping = 2 * settings.damping() * omega;
        int steps = (int) Math.ceil(seconds * 120);
        float dt = (float) (seconds / steps);
        for (int n = 0; n < steps; n++) {
            vx += (stiffness * (targetX - x) - damping * vx) * dt;
            vz += (stiffness * (targetZ - z) - damping * vz) * dt;
            x += vx * dt;
            z += vz * dt;
            if (Math.abs(x) >= limit) { x = Math.clamp(x, -limit, limit); vx = 0; }
            if (Math.abs(z) >= limit) { z = Math.clamp(z, -limit, limit); vz = 0; }
        }
        if (targetX == 0 && Math.abs(x) < .025f && Math.abs(vx) < .1f) { x = 0; vx = 0; }
        if (targetZ == 0 && Math.abs(z) < .025f && Math.abs(vz) < .1f) { z = 0; vz = 0; }
        return new Joint(anchorX, anchorZ, x, z, vx, vz);
    }
}
