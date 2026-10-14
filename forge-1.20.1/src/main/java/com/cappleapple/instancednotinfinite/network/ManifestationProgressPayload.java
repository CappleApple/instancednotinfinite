package com.cappleapple.instancednotinfinite.network;

import com.cappleapple.instancednotinfinite.InstancedNotInfinite;
import com.cappleapple.instancednotinfinite.manifestation.ManifestationState;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

public record ManifestationProgressPayload(
    UUID id,
    ManifestationState state,
    float generationProgress,
    float animationProgress,
    long stateChangedGameTime,
    int portalInnerColor,
    int portalOuterColor,
    int portalCountdownTotalTicks,
    int portalCountdownRemainingTicks,
    boolean portalCountdownActive
) {
    public ManifestationProgressPayload(FriendlyByteBuf buffer) {
        this(buffer.readUUID(), buffer.readEnum(ManifestationState.class), buffer.readFloat(), buffer.readFloat(), buffer.readLong(),
            buffer.readInt(), buffer.readInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readBoolean());
    }

    public void write(FriendlyByteBuf buffer) {
        buffer.writeUUID(id);
        buffer.writeEnum(state);
        buffer.writeFloat(generationProgress);
        buffer.writeFloat(animationProgress);
        buffer.writeLong(stateChangedGameTime);
        buffer.writeInt(portalInnerColor);
        buffer.writeInt(portalOuterColor);
        buffer.writeVarInt(portalCountdownTotalTicks);
        buffer.writeVarInt(portalCountdownRemainingTicks);
        buffer.writeBoolean(portalCountdownActive);
    }

}
