package com.cappleapple.instancednotinfinite.network;

import com.cappleapple.instancednotinfinite.instance.DungeonInstanceManager;
import com.cappleapple.instancednotinfinite.instance.InstanceState;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Sends only changed snapshots; state and contributions remain entirely server-owned. */
public final class ObjectiveNetwork {
    private static final Map<UUID, SentObjective> SENT = new HashMap<>();

    private ObjectiveNetwork() {}

    public static void sync(MinecraftServer server) {
        var online = new HashSet<UUID>();
        var manager = DungeonInstanceManager.get(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            online.add(player.getUUID());
            ObjectiveProgressPayload payload = snapshot(manager, player);
            SentObjective next = new SentObjective(player, payload);
            if (!next.equals(SENT.put(player.getUUID(), next))) {
                ManifestationNetwork.sendObjective(player, payload);
            }
        }
        SENT.keySet().retainAll(online);
    }

    public static ObjectiveProgressPayload snapshot(DungeonInstanceManager manager, ServerPlayer player) {
        return manager.getPlayerInstance(player)
            .filter(instance -> instance.dimensionId().equals(player.level().dimension().location()))
            .filter(instance -> instance.state() == InstanceState.ACTIVE || instance.state() == InstanceState.VACANT
                || instance.state() == InstanceState.COMPLETED)
            .filter(instance -> instance.definition().objective() != null)
            .map(instance -> {
                var objective = instance.definition().objective();
                return new ObjectiveProgressPayload(instance.id().value(), instance.dimensionId(), objective.type(),
                    objective.target(), objective.count(), instance.objectiveProgress(), instance.state() == InstanceState.COMPLETED);
            }).orElse(ObjectiveProgressPayload.CLEAR);
    }

    private record SentObjective(ServerPlayer player, ObjectiveProgressPayload payload) {}

    public static void clear() { SENT.clear(); }
}
