package com.cappleapple.instancednotinfinite.server;

import com.cappleapple.instancednotinfinite.command.DungeonCommands;
import com.cappleapple.instancednotinfinite.content.PortalCompletionOffering;
import com.cappleapple.instancednotinfinite.definition.DungeonDefinitionRegistry;
import com.cappleapple.instancednotinfinite.instance.DungeonInstanceManager;
import com.cappleapple.instancednotinfinite.manifestation.DungeonManifestationManager;
import com.cappleapple.instancednotinfinite.network.ManifestationNetwork;
import com.cappleapple.instancednotinfinite.recipe.PortalRecipeTierReloadListener;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

public final class ServerEvents {
    private ServerEvents() {
    }

    public static void register(IEventBus gameBus) {
        gameBus.addListener(ServerEvents::addReloadListeners);
        gameBus.addListener(DungeonCommands::register);
        gameBus.addListener(ServerEvents::serverStarted);
        gameBus.addListener(ServerEvents::serverTick);
        gameBus.addListener(ServerEvents::playerTick);
        gameBus.addListener(ServerEvents::playerSafetyTick);
        gameBus.addListener(ServerEvents::playerLogin);
        gameBus.addListener(ServerEvents::playerChangedDimension);
        gameBus.addListener(ServerEvents::playerRespawned);
        gameBus.addListener(ServerEvents::mobSpawnPositionCheck);
        gameBus.addListener(EventPriority.LOWEST, true, ServerEvents::livingDrops);
        gameBus.addListener(ServerEvents::serverStopping);
    }

    private static void addReloadListeners(AddReloadListenerEvent event) {
        event.addListener(DungeonDefinitionRegistry.INSTANCE);
        event.addListener(new PortalRecipeTierReloadListener(
            event.getRegistryAccess(), event.getServerResources(), event.getConditionContext()));
    }

    private static void serverStarted(ServerStartedEvent event) {
        DungeonInstanceManager.start(event.getServer());
        DungeonManifestationManager manager = DungeonManifestationManager.start(event.getServer());
        ManifestationNetwork.bind(manager);
    }

    public static void serverConfigReloaded(ModConfigEvent.Reloading event) {
        if (event.getConfig().getType() != ModConfig.Type.SERVER) {
            return;
        }
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            // File watching can invoke this event away from the server thread.
            server.execute(() -> DungeonInstanceManager.current().ifPresent(manager -> {
                manager.rebuildCatalogue();
                com.cappleapple.instancednotinfinite.InstancedNotInfinite.LOGGER.info(
                    "Rebuilt automatic dungeon catalogue after server config reload; active snapshots were retained");
            }));
        }
    }

    private static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        DungeonInstanceManager.current().ifPresent(DungeonInstanceManager::tick);
        DungeonManifestationManager.current().ifPresent(DungeonManifestationManager::tick);
        com.cappleapple.instancednotinfinite.objective.DungeonObjectives.retryCompletion(event.getServer());
        PortalCompletionOffering.tick(event.getServer());
        com.cappleapple.instancednotinfinite.network.ObjectiveNetwork.sync(event.getServer());
    }

    private static void livingDrops(LivingDropsEvent event) {
        com.cappleapple.instancednotinfinite.objective.DungeonObjectives.defeated(event.getEntity(), event.getSource());
    }

    private static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        if (DungeonInstanceManager.current().map(manager -> manager.returnFallenPlayer(player)).orElse(false)) return;
        DungeonManifestationManager.current().ifPresent(manager -> manager.tryActivatePortal(player));
        DungeonInstanceManager.current().ifPresent(manager -> manager.tryActivateReturnPortal(player));
    }

    private static void playerSafetyTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.START && event.player instanceof ServerPlayer player) {
            DungeonInstanceManager.current().ifPresent(manager -> manager.returnFallenPlayer(player));
        }
    }

    private static void playerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            DungeonInstanceManager.current().ifPresent(manager -> manager.recoverPlayer(player));
            ManifestationNetwork.syncDungeonCatalog(player);
            DungeonManifestationManager.current().ifPresent(manager -> {
                manager.recoverPlayer(player);
                ManifestationNetwork.syncPlayer(manager, player);
            });
        }
    }

    private static void playerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            com.cappleapple.instancednotinfinite.player.PlayerReturnManager.restoreAfterExit(player);
        }
    }

    private static void playerRespawned(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            com.cappleapple.instancednotinfinite.player.PlayerReturnManager.restoreAfterExit(player);
        }
    }

    private static void mobSpawnPositionCheck(MobSpawnEvent.PositionCheck event) {
        if (event.getSpawnType() != MobSpawnType.NATURAL && event.getSpawnType() != MobSpawnType.CHUNK_GENERATION) {
            return;
        }
        DungeonInstanceManager.current().ifPresent(manager -> {
            if (!manager.allowsNaturalMobSpawning(event.getLevel().getLevel(),
                BlockPos.containing(event.getX(), event.getY(), event.getZ()))) {
                event.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
            }
        });
    }

    private static void serverStopping(ServerStoppingEvent event) {
        DungeonManifestationManager.current().ifPresent(DungeonManifestationManager::close);
        ManifestationNetwork.clear();
        com.cappleapple.instancednotinfinite.network.ObjectiveNetwork.clear();
        DungeonInstanceManager.current().ifPresent(DungeonInstanceManager::close);
    }
}
