package com.cappleapple.instancednotinfinite.client;

import com.cappleapple.instancednotinfinite.content.ModContent;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;

public final class ClientBootstrap {
    private ClientBootstrap() {
    }

    public static void register(IEventBus modBus) {
        MinecraftForge.EVENT_BUS.addListener(ManifestationWorldRenderer::render);
        MinecraftForge.EVENT_BUS.addListener(ClientBootstrap::clientTick);
        MinecraftForge.EVENT_BUS.addListener(ClientBootstrap::renderFrame);
        MinecraftForge.EVENT_BUS.addListener(ClientBootstrap::loggingOut);
        modBus.addListener(ClientBootstrap::reloadListeners);
        modBus.addListener(ClientBootstrap::registerRenderers);
        modBus.addListener(ClientBootstrap::registerGuiLayers);
    }

    private static void renderFrame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        double elapsed = ClientAnimationTime.advance(System.nanoTime(), Minecraft.getInstance().isPaused());
        ClientManifestationStore.animate(elapsed);
    }

    private static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!Minecraft.getInstance().isPaused()) ClientManifestationStore.tick();
        DistantHorizonsClientCompat.tick();
    }
    private static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ObjectiveHudOverlay.clear();
        ClientManifestationStore.clear();
        ClientAnimationTime.reset();
        ClientDungeonCatalog.clear();
        DistantHorizonsClientCompat.reset();
    }
    private static void reloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener)resourceManager -> ClientManifestationStore.resourcesReloaded());
    }
    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(
            ModContent.MANIFESTATION_PORTAL_BLOCK_ENTITY.get(), ManifestationPortalBlockEntityRenderer::new);
    }
    private static void registerGuiLayers(RegisterGuiOverlaysEvent event) {
        event.registerAbove(
            VanillaGuiOverlay.CROSSHAIR.id(), "dungeon_objective",
            (forgeGui, gui, partialTick, width, height) -> ObjectiveHudOverlay.render(gui, partialTick));
        event.registerAbove(
            VanillaGuiOverlay.CROSSHAIR.id(), "portal_information",
            (forgeGui, gui, partialTick, width, height) -> PortalHudOverlay.render(gui, partialTick));
    }
}
