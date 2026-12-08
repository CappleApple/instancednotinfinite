package com.cappleapple.instancednotinfinite.objective;

import com.cappleapple.instancednotinfinite.InstancedNotInfinite;
import com.cappleapple.instancednotinfinite.definition.ObjectiveDefinition;
import com.cappleapple.instancednotinfinite.instance.DungeonInstance;
import com.cappleapple.instancednotinfinite.instance.DungeonInstanceManager;
import com.cappleapple.instancednotinfinite.instance.DungeonInstanceSavedData;
import com.cappleapple.instancednotinfinite.instance.InstanceOperationException;
import com.cappleapple.instancednotinfinite.instance.InstanceState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

/** Server-thread objective updates. Progress belongs to the instance, not individual players. */
public final class DungeonObjectives {
    private DungeonObjectives() {}

    public static void defeated(LivingEntity victim, DamageSource source) {
        if (!(source.getEntity() instanceof ServerPlayer player)
            || player.level() != victim.level()) return;
        DungeonInstanceManager.current().flatMap(manager -> manager.getPlayerInstance(player))
            .filter(instance -> instance.dimensionId().equals(victim.level().dimension().location()))
            .filter(instance -> instance.state() == InstanceState.ACTIVE)
            .filter(instance -> matches(instance, ObjectiveDefinition.Type.DEFEAT_TARGET,
                BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()).toString()))
            .ifPresent(instance -> advance(player.getServer(), instance, 1));
    }

    /** Called for matching items intersecting an instance-side return portal. */
    public static int offer(MinecraftServer server, DungeonInstance instance, ItemEntity item) {
        if (!item.isAlive() || !instance.dimensionId().equals(item.level().dimension().location())
            || instance.state() != InstanceState.ACTIVE) return 0;
        ItemStack stack = item.getItem();
        if (stack.isEmpty() || !matches(instance, ObjectiveDefinition.Type.RETURN_ITEM,
            BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())) return 0;
        int accepted = instance.addObjectiveProgress(stack.getCount());
        if (accepted == 0) return 0;
        // Consume before completion callbacks run; leave surplus items in the world.
        stack.shrink(accepted);
        if (stack.isEmpty()) item.discard();
        else item.setItem(stack);
        changed(server, instance);
        return accepted;
    }

    private static boolean matches(DungeonInstance instance, ObjectiveDefinition.Type type, String target) {
        ObjectiveDefinition objective = instance.definition().objective();
        return objective != null && objective.type() == type && objective.target().equals(target);
    }

    private static void advance(MinecraftServer server, DungeonInstance instance, int amount) {
        if (instance.addObjectiveProgress(amount) > 0) changed(server, instance);
    }

    private static void changed(MinecraftServer server, DungeonInstance instance) {
        DungeonInstanceSavedData.get(server).changed();
        completeIfReady(server, instance);
    }

    /** Recovers a fully progressed snapshot, including saves taken before completion. */
    public static void retryCompletion(MinecraftServer server) {
        for (DungeonInstance instance : DungeonInstanceManager.get(server).instances()) {
            if (instance.definition().objective() != null
                && (instance.state() == InstanceState.ACTIVE || instance.state() == InstanceState.VACANT)) {
                completeIfReady(server, instance);
            }
        }
    }

    private static void completeIfReady(MinecraftServer server, DungeonInstance instance) {
        if (instance.objectiveProgress() < instance.definition().objective().count()) return;
        try {
            DungeonInstanceManager.get(server).complete(instance.id());
        } catch (InstanceOperationException exception) {
            InstancedNotInfinite.LOGGER.warn("Could not complete objective for dungeon {}", instance.id(), exception);
        }
    }
}
