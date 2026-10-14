package com.cappleapple.instancednotinfinite.content;

import com.cappleapple.instancednotinfinite.instance.InstanceLifecycleOverrides;
import com.mojang.serialization.Codec;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.ItemStack;

/** Persistent catalyst metadata; Forge 1.20.1 synchronizes these tags with the item stack. */
public final class CatalystData {
    private static final String TARGET = "instancednotinfinite:manifestation_target";
    private static final String LIFECYCLE = "instancednotinfinite:instance_lifecycle";

    private CatalystData() { }

    public static ManifestationTargetComponent target(ItemStack stack) {
        return read(stack, TARGET, ManifestationTargetComponent.CODEC);
    }

    public static void setTarget(ItemStack stack, ManifestationTargetComponent value) {
        write(stack, TARGET, ManifestationTargetComponent.CODEC, value);
    }

    public static InstanceLifecycleOverrides lifecycle(ItemStack stack) {
        return read(stack, LIFECYCLE, InstanceLifecycleOverrides.CODEC);
    }

    public static void setLifecycle(ItemStack stack, InstanceLifecycleOverrides value) {
        write(stack, LIFECYCLE, InstanceLifecycleOverrides.CODEC, value);
    }

    private static <T> T read(ItemStack stack, String key, Codec<T> codec) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(key)) return null;
        return codec.parse(NbtOps.INSTANCE, tag.get(key)).result().orElse(null);
    }

    private static <T> void write(ItemStack stack, String key, Codec<T> codec, T value) {
        if (value == null) {
            stack.removeTagKey(key);
            return;
        }
        stack.getOrCreateTag().put(key, codec.encodeStart(NbtOps.INSTANCE, value)
            .getOrThrow(false, message -> { throw new IllegalArgumentException(message); }));
    }
}
