package com.cappleapple.instancednotinfinite.compat;

import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/** Affine coordinates used by portal geometry independently of any moving-world integration. */
public final class PortalPose {
    public static final PortalPose IDENTITY = new PortalPose(new Vector3d(), new Quaterniond(), new Vector3d(1));
    private final Vector3d translation;
    private final Quaterniond orientation;
    private final Quaterniond inverseOrientation;
    private final Vector3d scale;

    public PortalPose(Vector3dc translation, Quaterniondc orientation, Vector3dc scale) {
        this.translation = new Vector3d(translation);
        this.orientation = new Quaterniond(orientation).normalize();
        this.inverseOrientation = new Quaterniond(this.orientation).conjugate();
        this.scale = new Vector3d(scale);
        if (scale.x() == 0 || scale.y() == 0 || scale.z() == 0) {
            throw new IllegalArgumentException("Portal pose scale must be invertible");
        }
    }

    public Quaterniondc orientation() { return orientation; }
    public Vector3dc scale() { return scale; }

    public Vec3 transformPosition(Vec3 position) {
        Vector3d result = orientation.transform(vector(position).mul(scale)).add(translation);
        return vector(result);
    }

    public Vec3 transformPositionInverse(Vec3 position) {
        Vector3d result = inverseOrientation.transform(vector(position).sub(translation)).div(scale);
        return vector(result);
    }

    public Vec3 transformNormal(Vec3 direction) {
        return vector(orientation.transform(vector(direction).mul(scale)));
    }

    public Vec3 transformNormalInverse(Vec3 direction) {
        return vector(inverseOrientation.transform(vector(direction)).div(scale));
    }

    private static Vector3d vector(Vec3 value) { return new Vector3d(value.x, value.y, value.z); }
    private static Vec3 vector(Vector3dc value) { return new Vec3(value.x(), value.y(), value.z()); }
}
