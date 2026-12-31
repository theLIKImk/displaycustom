package io.github.displaycustom;

import java.util.UUID;

/** Damped angular springs driven by each marked joint's movement in world space. */
final class SecondaryMotion {
    private SecondaryMotion() {}

    record Body(long tick, UUID world, double x, double y, double z, float yaw, boolean sleeping) {
        boolean samePlacement(Body other) {
            return samePlacement(other.world, other.x, other.y, other.z, other.yaw, other.sleeping);
        }

        boolean samePlacement(UUID world, double x, double y, double z, float yaw, boolean sleeping) {
            return this.world.equals(world) && this.x == x && this.y == y && this.z == z
                && this.yaw == yaw && this.sleeping == sleeping;
        }

        boolean continuousFrom(Body other) {
            return !sleeping && tick > other.tick && !discontinuousFrom(other);
        }

        boolean discontinuousFrom(Body other) {
            double dx = x - other.x, dy = y - other.y, dz = z - other.z;
            return !world.equals(other.world) || sleeping != other.sleeping || dx * dx + dy * dy + dz * dz > 16;
        }
    }

    record Joint(double anchorX, double anchorY, double anchorZ, double heading, float x, float z, float vx, float vz) {
        Joint withAngles(float x, float z, float vx, float vz) {
            return new Joint(anchorX, anchorY, anchorZ, heading, x, z, vx, vz);
        }
        boolean moving() {
            return x != 0 || z != 0 || vx != 0 || vz != 0;
        }
    }

    record State(Body body, Joint[] joints, boolean moving) {}

    static Joint step(Model.Physics settings, Joint previous, double seconds, double anchorX, double anchorY,
                      double anchorZ, double cosYaw, double sinYaw, double heading) {
        var idle = new Joint(anchorX, anchorY, anchorZ, heading, 0, 0, 0, 0);
        if (previous == null || seconds <= 0) return idle;
        double dx = anchorX - previous.anchorX, dy = anchorY - previous.anchorY, dz = anchorZ - previous.anchorZ;
        if (dx * dx + dy * dy + dz * dz > 16) return idle;

        double localX = (cosYaw * dx + sinYaw * dz) / seconds;
        double localZ = (cosYaw * dz - sinYaw * dx) / seconds;
        float limit = settings.maxAngle();
        double turnForce = settings.contact() == null ? 0
            : Math.IEEEremainder(heading - previous.heading, 2 * Math.PI) / seconds * settings.contact().turnResponse();
        double fallForce = Math.max(0, -dy / seconds) * settings.fallResponse();
        float targetX = (float) Math.clamp(localZ * settings.response() + fallForce + .45 * Math.abs(turnForce), -limit, limit);
        float targetZ = (float) Math.clamp(-localX * settings.response() - turnForce, -limit, limit);
        if (Math.abs(targetX) < .025f) targetX = 0;
        if (Math.abs(targetZ) < .025f) targetZ = 0;
        if (!previous.moving() && targetX == 0 && targetZ == 0) return idle;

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
        return idle.withAngles(x, z, vx, vz);
    }
}
