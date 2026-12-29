package io.github.displaycustom.api;

import java.util.UUID;

/** Immutable descriptor of a placed custom block. The ID survives chunk unload and restart. */
public record CustomBlock(String id, String modelId, UUID worldId, int x, int y, int z, float yaw, float pitch,
                          boolean collision, int breakTicks, double blastResistance, String movementBase) {
    public CustomBlock(String id, String modelId, UUID worldId, int x, int y, int z, float yaw, float pitch,
                       boolean collision, int breakTicks, double blastResistance) {
        this(id, modelId, worldId, x, y, z, yaw, pitch, collision, breakTicks, blastResistance, null);
    }
}
