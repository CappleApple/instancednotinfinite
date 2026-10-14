package com.cappleapple.instancednotinfinite.compat;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Ordinary world coordinates for the Forge 1.20.1 port.
 * Upstream Sable Companion targets 1.21.1; this port installs no moving-world adapter.
 */
public final class SableCoordinates {
    private SableCoordinates() { }

    public static PortalCoordinateFrame subLevel(Level level, BlockPos anchor) { return null; }
    public static PortalCoordinateFrame trackingFrame(Entity entity) { return null; }
    public static boolean isInPlotGrid(Level level, Vec3 position) { return false; }
    public static boolean available(Level level, BlockPos anchor) { return level != null; }
    public static Optional<UUID> subLevelId(Level level, BlockPos anchor) { return Optional.empty(); }

    public static boolean matches(Level level, BlockPos anchor, Optional<UUID> expected) {
        return available(level, anchor) && expected.isEmpty();
    }

    public static Vec3 toWorld(Level level, Vec3 position) { return position; }
    public static Vec3 toLocal(Level level, BlockPos anchor, Vec3 position) { return position; }
    public static AABB worldBounds(Level level, BlockPos anchor, AABB local) { return local; }

    public static double distanceSquared(Level level, Vec3 first, Vec3 second) {
        return first.distanceToSqr(second);
    }

    public static int localYaw(Level level, BlockPos anchor, float worldYaw) { return Math.round(worldYaw); }

    public static int yaw(Vec3 forward) {
        return (int)Math.round(Math.toDegrees(Math.atan2(-forward.x, forward.z)));
    }
}
