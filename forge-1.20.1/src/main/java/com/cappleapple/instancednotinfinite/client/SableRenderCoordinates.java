package com.cappleapple.instancednotinfinite.client;

import com.cappleapple.instancednotinfinite.compat.SableCoordinates;
import com.mojang.blaze3d.vertex.PoseStack;
import com.cappleapple.instancednotinfinite.compat.PortalCoordinateFrame;
import com.cappleapple.instancednotinfinite.compat.PortalPose;
import java.util.OptionalDouble;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** World-stage portal translation and targeting share the same coordinate frame. */
final class SableRenderCoordinates {
    private SableRenderCoordinates() { }

    private static PortalPose pose(Level level, BlockPos anchor) {
        PortalCoordinateFrame subLevel = SableCoordinates.subLevel(level, anchor);
        return subLevel == null ? null : subLevel.renderPose();
    }

    static void translate(PoseStack stack, Level level, BlockPos anchor, Vec3 local, Vec3 camera) {
        PortalPose pose = pose(level, anchor);
        Vec3 world = pose == null ? local : pose.transformPosition(local);
        stack.translate(world.x - camera.x, world.y - camera.y, world.z - camera.z);
        if (pose != null) {
            stack.mulPose(new Quaternionf(pose.orientation()));
            stack.scale((float)pose.scale().x(), (float)pose.scale().y(), (float)pose.scale().z());
        }
    }

    static OptionalDouble rayDistance(Level level, BlockPos anchor, Vec3 camera, Vec3 look,
            double centerX, double centerY, double centerZ, int rotation, float width, float height,
            float depth, double maximumDistance) {
        if (!SableCoordinates.available(level, anchor)) return OptionalDouble.empty();
        PortalPose pose = pose(level, anchor);
        if (pose != null) {
            camera = pose.transformPositionInverse(camera);
            // Do not normalize: the ray parameter must remain a distance in world space, including scale.
            look = pose.transformNormalInverse(look);
        }
        return PortalTargetingMath.rayDistance(camera.x, camera.y, camera.z, look.x, look.y, look.z,
            centerX, centerY, centerZ, rotation, width, height, depth, maximumDistance);
    }
}
