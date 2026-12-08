package com.cappleapple.instancednotinfinite.network;

import com.cappleapple.instancednotinfinite.definition.DefinitionParser;
import com.cappleapple.instancednotinfinite.definition.ObjectiveDefinition;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/** A replacement snapshot for the receiving player's current dungeon, or an explicit clear. */
public record ObjectiveProgressPayload(
    UUID instanceId, ResourceLocation dimensionId, ObjectiveDefinition.Type objectiveType,
    String target, int required, int progress, boolean completed
) {
    public static final ObjectiveProgressPayload CLEAR = new ObjectiveProgressPayload(null, null, null, "", 0, 0, false);

    public ObjectiveProgressPayload {
        if (instanceId != null) {
            if (dimensionId == null || objectiveType == null || !DefinitionParser.isResourceId(target)
                || required < 1 || required > ObjectiveDefinition.MAX_COUNT || progress < 0 || progress > required) {
                throw new IllegalArgumentException("Invalid objective snapshot");
            }
        }
    }

    public static ObjectiveProgressPayload read(FriendlyByteBuf buffer) {
        if (!buffer.readBoolean()) return CLEAR;
        return new ObjectiveProgressPayload(buffer.readUUID(), buffer.readResourceLocation(),
            buffer.readEnum(ObjectiveDefinition.Type.class), buffer.readUtf(256),
            buffer.readVarInt(), buffer.readVarInt(), buffer.readBoolean());
    }

    public void write(FriendlyByteBuf buffer) {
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
}
