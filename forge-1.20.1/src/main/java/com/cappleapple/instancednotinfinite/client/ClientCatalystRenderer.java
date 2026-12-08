package com.cappleapple.instancednotinfinite.client;

import com.cappleapple.instancednotinfinite.content.CatalystData;
import com.cappleapple.instancednotinfinite.InstancedNotInfinite;
import com.cappleapple.instancednotinfinite.config.ClientConfig;
import com.cappleapple.instancednotinfinite.config.ServerConfig;
import com.cappleapple.instancednotinfinite.content.ManifestationTargetComponent;
import com.cappleapple.instancednotinfinite.content.ModContent;
import com.cappleapple.instancednotinfinite.manifestation.PortalColor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public final class ClientCatalystRenderer extends BlockEntityWithoutLevelRenderer {
    private static final ClientDungeonCatalog.PortalPreviewColors FALLBACK_PORTAL =
        new ClientDungeonCatalog.PortalPreviewColors(new ResourceLocation(
            InstancedNotInfinite.MOD_ID, "manifestation_catalyst"), 0xF5010104, 0x732AAAFF);
    private static ClientCatalystRenderer instance;

    private static final class GuiPortalRenderType extends net.minecraft.client.renderer.RenderStateShard {
        private GuiPortalRenderType() { super("ini_gui_portal_states", () -> {}, () -> {}); }
        private static final RenderType TYPE = RenderType.create(
            "instancednotinfinite_gui_portal", com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR,
            com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, RenderType.SMALL_BUFFER_SIZE,
            false, true, RenderType.CompositeState.builder()
                .setShaderState(POSITION_COLOR_SHADER)
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                .setCullState(NO_CULL)
                .setWriteMaskState(COLOR_WRITE)
                .createCompositeState(false));
    }

    private ClientCatalystRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static ClientCatalystRenderer get() {
        if (instance == null) instance = new ClientCatalystRenderer();
        return instance;
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffer, int light, int overlay) {
        ManifestationTargetComponent target = CatalystData.target(stack);
        if (!ClientConfig.dungeonPreviewsEnabled()) {
            renderPortalItem(target, pose, buffer);
            return;
        }
        if (context != ItemDisplayContext.GUI) {
            renderWorldItem(target, pose, buffer, light, overlay);
            return;
        }
        if (target != null && target.kind().equals("structure_pool")) {
            renderStructurePool(target.id().orElseThrow(), pose, buffer, light, overlay);
            return;
        }
        Optional<ResourceLocation> texture = target == null
            ? Optional.empty()
            : target.id().flatMap(DungeonIconCache::request);
        if (texture.isPresent()) {
            renderFlatIcon(texture.orElseThrow(), pose, buffer, light, overlay, 1.0F);
        } else {
            renderPortalItem(target, pose, buffer);
        }
    }

    private static void renderWorldItem(
        ManifestationTargetComponent target,
        PoseStack pose,
        MultiBufferSource buffer,
        int light,
        int overlay
    ) {
        if (target == null || target.id().isEmpty()) {
            renderPortalItem(target, pose, buffer);
            return;
        }
        ResourceLocation targetId = target.id().orElseThrow();
        if (target.kind().equals("dungeon")) {
            boolean rendered = DungeonIconCache.requestMiniature(targetId).map(miniature -> {
                DungeonMiniatureRenderer.renderItem(miniature, pose);
                return true;
            }).orElse(false);
            if (!rendered) renderPortalItem(target, pose, buffer);
            return;
        }
        if (!target.kind().equals("structure_pool")) {
            renderPortalItem(target, pose, buffer);
            return;
        }

        var members = ClientDungeonCatalog.structurePoolMembers(targetId).stream().distinct().sorted().toList();
        if (members.isEmpty()) {
            renderPortalItem(target, pose, buffer);
            return;
        }
        members.forEach(DungeonIconCache::requestMiniature);
        long elapsed = ClientAnimationTime.millis();
        long intervalMillis = ServerConfig.INSTANCE.poolItemSwapIntervalSeconds.get() * 1_000L;
        PoolCatalystAnimation.ModelFrame frame = PoolCatalystAnimation.modelFrame(
            elapsed, members.size(), intervalMillis);
        var miniature = DungeonIconCache.requestMiniature(members.get(frame.index()));
        if (miniature.isPresent()) {
            DungeonMiniatureRenderer.renderItem(
                miniature.orElseThrow(), pose, frame.scale(), frame.rotationDegrees());
        } else {
            var colors = ClientDungeonCatalog.portalPreview(members.get(frame.index())).orElse(FALLBACK_PORTAL);
            renderPortal(colors, pose, buffer, elapsed, frame.scale(), frame.rotationDegrees());
        }
    }

    private static void renderPortalItem(
        ManifestationTargetComponent target,
        PoseStack pose,
        MultiBufferSource buffer
    ) {
        java.util.List<ClientDungeonCatalog.PortalPreviewColors> previews;
        if (target == null) {
            previews = ClientDungeonCatalog.portalPreviews();
        } else if (target.kind().equals("dungeon")) {
            previews = target.id().flatMap(ClientDungeonCatalog::portalPreview).stream().toList();
        } else if (target.kind().equals("structure_pool")) {
            previews = target.id()
                .map(ClientDungeonCatalog::structurePoolMembers)
                .map(ClientDungeonCatalog::portalPreviews)
                .orElse(java.util.List.of());
        } else {
            previews = ClientDungeonCatalog.portalPreviews();
        }
        if (previews.isEmpty()) previews = java.util.List.of(FALLBACK_PORTAL);

        long elapsed = ClientAnimationTime.millis();
        int index = 0;
        float scale = 1.0F;
        float rotation = 0.0F;
        if (previews.size() > 1) {
            long intervalMillis = ServerConfig.INSTANCE.poolItemSwapIntervalSeconds.get() * 1_000L;
            PoolCatalystAnimation.ModelFrame frame = PoolCatalystAnimation.modelFrame(
                elapsed, previews.size(), intervalMillis);
            index = frame.index();
            scale = frame.scale();
            rotation = frame.rotationDegrees();
        }
        renderPortal(previews.get(index), pose, buffer, elapsed, scale, rotation);
    }

    private static void renderPortal(
        ClientDungeonCatalog.PortalPreviewColors colors,
        PoseStack pose,
        MultiBufferSource buffer,
        long elapsed,
        float scale,
        float rotation
    ) {
        PortalGeometryRenderer.renderItemPortal(
            pose, buffer, colors.innerColor(), colors.outerColor(), elapsed / 50.0, scale, rotation);
    }

    private static void renderStructurePool(
        ResourceLocation poolId,
        PoseStack pose,
        MultiBufferSource buffer,
        int light,
        int overlay
    ) {
        var members = ClientDungeonCatalog.structurePoolMembers(poolId).stream().distinct().sorted().toList();
        long elapsed = ClientAnimationTime.millis();
        long swapIntervalMillis = ServerConfig.INSTANCE.poolItemSwapIntervalSeconds.get() * 1_000L;
        if (members.isEmpty()) {
            renderPortal(FALLBACK_PORTAL, pose, buffer, elapsed, 1.0F, 0.0F);
            return;
        }
        var icons = members.stream()
            .map(DungeonIconCache::request)
            .toList();
        PoolCatalystAnimation.IconFrame frame = PoolCatalystAnimation.iconFrame(
            elapsed, members.size(), swapIntervalMillis);
        renderPoolIcon(members.get(frame.currentIndex()), icons.get(frame.currentIndex()),
            pose, buffer, light, overlay, elapsed, 1.0F - frame.blend());
        if (frame.blend() > 0.0F && frame.nextIndex() != frame.currentIndex()) {
            renderPoolIcon(members.get(frame.nextIndex()), icons.get(frame.nextIndex()),
                pose, buffer, light, overlay, elapsed, frame.blend());
        }
    }

    private static void renderPoolIcon(
        ResourceLocation dungeonId,
        Optional<ResourceLocation> texture,
        PoseStack pose,
        MultiBufferSource buffer,
        int light,
        int overlay,
        long elapsed,
        float alpha
    ) {
        if (texture.isPresent()) {
            renderFlatIcon(texture.orElseThrow(), pose, buffer, light, overlay, alpha);
        } else {
            // Keep the member's slot and resolved colors while its generated GUI sprite is pending.
            var colors = ClientDungeonCatalog.portalPreview(dungeonId).orElse(FALLBACK_PORTAL);
            var fadedColors = new ClientDungeonCatalog.PortalPreviewColors(
                dungeonId, PortalColor.scaleAlpha(colors.innerColor(), alpha),
                PortalColor.scaleAlpha(colors.outerColor(), alpha));
            // GUI crossfades must not let the cube's depth writes cut a hole in the other flat sprite.
            MultiBufferSource iconBuffer = type -> buffer.getBuffer(
                type == RenderType.debugQuads() ? GuiPortalRenderType.TYPE : type);
            renderPortal(fadedColors, pose, iconBuffer, elapsed, 1.0F, 0.0F);
        }
    }

    private static void renderFlatIcon(
        ResourceLocation texture,
        PoseStack pose,
        MultiBufferSource buffer,
        int light,
        int overlay,
        float alpha
    ) {
        VertexConsumer vertices = buffer.getBuffer(RenderType.entityTranslucent(texture));
        var matrix = pose.last().pose();
        int alphaByte = Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F);
        vertices.vertex(matrix, 0, 0, 0).color(255, 255, 255, alphaByte).uv(0, 1).overlayCoords(overlay).uv2(light).normal(0, 0, 1).endVertex();
        vertices.vertex(matrix, 1, 0, 0).color(255, 255, 255, alphaByte).uv(1, 1).overlayCoords(overlay).uv2(light).normal(0, 0, 1).endVertex();
        vertices.vertex(matrix, 1, 1, 0).color(255, 255, 255, alphaByte).uv(1, 0).overlayCoords(overlay).uv2(light).normal(0, 0, 1).endVertex();
        vertices.vertex(matrix, 0, 1, 0).color(255, 255, 255, alphaByte).uv(0, 0).overlayCoords(overlay).uv2(light).normal(0, 0, 1).endVertex();
    }

}
