package com.cappleapple.instancednotinfinite.network;

import com.cappleapple.instancednotinfinite.InstancedNotInfinite;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

public record ManifestationRemovePayload(UUID id) {
    public ManifestationRemovePayload(FriendlyByteBuf buffer) { this(buffer.readUUID()); }
    public void write(FriendlyByteBuf buffer) { buffer.writeUUID(id); }
}
