package com.cappleapple.instancednotinfinite.parity;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Development fixture: suppress cursor capture before any warp or input-mode change. */
@Mixin(value = MouseHandler.class, remap = false)
public abstract class BackgroundMouseMixin {
    @Inject(method = "grabMouse", at = @At("HEAD"), cancellable = true, remap = false)
    private void noMouseCapture(CallbackInfo callback) { callback.cancel(); }
}
