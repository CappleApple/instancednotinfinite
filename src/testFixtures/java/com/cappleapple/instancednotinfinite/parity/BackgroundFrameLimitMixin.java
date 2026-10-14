package com.cappleapple.instancednotinfinite.parity;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Development fixture: cap rendering from the first loading frame, including while unfocused. */
@Mixin(value = Minecraft.class, remap = false)
public abstract class BackgroundFrameLimitMixin {
    @Inject(method = "getFramerateLimit", at = @At("HEAD"), cancellable = true, remap = false)
    private void capBackgroundRendering(CallbackInfoReturnable<Integer> callback) {
        if (Boolean.getBoolean("ini.clientParity")) callback.setReturnValue(30);
    }
}
