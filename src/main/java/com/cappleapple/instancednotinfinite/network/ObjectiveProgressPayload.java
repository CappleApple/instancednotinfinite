package com.cappleapple.instancednotinfinite.network;

import com.cappleapple.instancednotinfinite.InstancedNotInfinite;
import com.cappleapple.instancednotinfinite.definition.ObjectiveDefinition;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** A replacement snapshot for the receiving player's current dungeon, or an explicit clear. */
public record ObjectiveProgressPayload(
    UUID instanceId, ResourceLocation dimensionId, ObjectiveDefinition.Type objectiveType,
    String target, int required, int progress, boolean completed
) implements CustomPacketPayload {
    public static final ObjectiveProgressPayload CLEAR = new ObjectiveProgressPayload(null, null, null, "", 0, 0, false);
    public static final Type<ObjectiveProgressPayload> TYPE = new Type<>(
        ResourceLocation.fromNamespaceAndPath(InstancedNotInfinite.MOD_ID, "objective_progress"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ObjectiveProgressPayload> STREAM_CODEC =
        CustomPacketPayload.codec(ObjectiveProgressPayload::write, ObjectiveProgressPayload::read);

    public ObjectiveProgressPayload {
        if (instanceId != null) {
            if (dimensionId == null || objectiveType == null || !com.cappleapple.instancednotinfinite.definition.DefinitionParser.isResourceId(target)
                || required < 1 || required > 1_000_000 || progress < 0 || progress > required) {
                throw new IllegalArgumentException("Invalid objective snapshot");
            }
        }
    }

    private static ObjectiveProgressPayload read(RegistryFriendlyByteBuf buffer) {
        if (!buffer.readBoolean()) return CLEAR;
        return new ObjectiveProgressPayload(buffer.readUUID(), buffer.readResourceLocation(),
            buffer.readEnum(ObjectiveDefinition.Type.class), buffer.readUtf(256),
            buffer.readVarInt(), buffer.readVarInt(), buffer.readBoolean());
    }

    private void write(RegistryFriendlyByteBuf buffer) {
        buffer.writeBoolean(instanceId != null);
        if (instanceId == null) return;
        buffer.writeUUID(instanceId);
        buffer.writeResourceLocation(dimensionId);
        buffer.writeEnum(objectiveType);
        buffer.writeUtf(target, 256);
        buffer.writeVarInt(required);
        buffer.writeVarInt(progress);
        buffer.writeBoolean(completed);
    }

    @Override public Type<ObjectiveProgressPayload> type() { return TYPE; }
}
