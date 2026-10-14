package com.cappleapple.instancednotinfinite.compat.jade;

import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/** Common plugin discovery must not verify any Minecraft client classes on a dedicated server. */
@WailaPlugin("jade")
public final class InstancedNotInfiniteJadePlugin implements IWailaPlugin {
    @Override
    public void registerClient(IWailaClientRegistration registration) {
        JadeClientRegistration.register(registration);
    }
}
