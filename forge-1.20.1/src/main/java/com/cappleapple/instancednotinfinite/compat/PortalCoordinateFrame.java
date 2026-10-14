package com.cappleapple.instancednotinfinite.compat;

import java.util.UUID;

/** A coordinate frame contract; Forge 1.20.1 currently supplies no moving-world adapter. */
public interface PortalCoordinateFrame {
    UUID getUniqueId();
    PortalPose logicalPose();
    default PortalPose renderPose() { return logicalPose(); }
}
