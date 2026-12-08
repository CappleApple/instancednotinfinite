package com.cappleapple.instancednotinfinite.client;

import com.cappleapple.instancednotinfinite.content.ManifestationPortalBlockEntity;
import com.cappleapple.instancednotinfinite.manifestation.ManifestationState;
import com.mojang.blaze3d.vertex.VertexBuffer;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.sounds.SoundSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Development-only observation and nonintrusive client setup. */
@EventBusSubscriber(modid = "instancednotinfinite", value = Dist.CLIENT)
public final class ParityClientObserver {
    private static int ticks;
    private static boolean configured;
    private static String lastAction = "none";
    private static String lastActionResult = "none";
    private static final java.util.concurrent.atomic.AtomicBoolean SCREENSHOT_PENDING = new java.util.concurrent.atomic.AtomicBoolean();
    private static final java.util.concurrent.ExecutorService SCREENSHOT_IO = java.util.concurrent.Executors.newSingleThreadExecutor(work -> {
        Thread thread = new Thread(work, "INI-Parity-Screenshot-IO");
        thread.setDaemon(true);
        return thread;
    });
    private static volatile String screenshotFailure = "none";
    private static final Map<Class<?>, Map<String, Field>> FIELDS = new java.util.HashMap<>();
    private static long worldRenderFrames;
    private static long framesWithManifestations;
    private static long framesWithPortals;

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (!Boolean.getBoolean("ini.clientParity")
            || event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        worldRenderFrames++;
        var manifestations = ClientManifestationStore.values();
        if (!manifestations.isEmpty()) framesWithManifestations++;
        for (var value : manifestations) {
            if (value.state() == ManifestationState.PORTAL_OPEN || value.state() == ManifestationState.PORTAL_OPENING) {
                framesWithPortals++;
                break;
            }
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("ini.clientParity")) return;
        Minecraft client = Minecraft.getInstance();
        if (!configured) {
            client.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0D);
            client.options.pauseOnLostFocus = false;
            client.options.framerateLimit().set(30);
            client.getWindow().setFramerateLimit(30);
            configured = true;
        }
        ticks++;
        if (ticks >= Integer.getInteger("ini.parityMaximumTicks", 12000)) {
            lastAction = "timeout";
            lastActionResult = "stopping client after " + ticks + " ticks";
            writeActionResult();
            client.stop();
            return;
        }
        if (ticks % 10 == 0) processAction(client);
        int screenshotInterval = Math.max(100, Integer.getInteger("ini.parityScreenshotIntervalTicks", 200));
        if (ticks % screenshotInterval == 0) captureScreenshot(client);
        if (ticks % 40 != 0) return;
        String observations = ClientManifestationStore.values().stream()
            .map(value -> value.id() + ":" + value.state() + ":blocks=" + value.blockCount()
                + ":generationComplete=" + value.generationComplete() + ":animation=" + value.animationProgress())
            .collect(java.util.stream.Collectors.joining(","));
        String text = "screen=" + (client.screen == null ? "none" : client.screen.getClass().getName())
            + "\nscreenTitle=" + (client.screen == null ? "none" : client.screen.getTitle().getString())
            + "\nscreenDetails=" + screenDetails(client.screen)
            + "\n" + connectionObservation(client)
            + "\ndimension=" + (client.level == null ? "none" : client.level.dimension().location())
            + "\nposition=" + (client.player == null ? "none" : client.player.position())
            + "\nlook=" + (client.player == null ? "none" : client.player.getLookAngle()) + "\nmanifestations=" + observations
            + "\nheld=" + (client.player == null ? "none" : client.player.getMainHandItem())
            + "\ndungeonPreviewsEnabled=" + com.cappleapple.instancednotinfinite.config.ClientConfig.dungeonPreviewsEnabled()
            + "\nmouseCaptured=" + client.mouseHandler.isMouseGrabbed() + "\nmasterVolume="
            + client.options.getSoundSourceVolume(SoundSource.MASTER)
            + "\nlastAction=" + lastAction + "\nlastActionResult=" + lastActionResult
            + "\nscreenshotFailure=" + screenshotFailure
            + "\nwindowVisible=" + (org.lwjgl.glfw.GLFW.glfwGetWindowAttrib(client.getWindow().getWindow(), org.lwjgl.glfw.GLFW.GLFW_VISIBLE) == org.lwjgl.glfw.GLFW.GLFW_TRUE)
            + "\nwindowFocused=" + (org.lwjgl.glfw.GLFW.glfwGetWindowAttrib(client.getWindow().getWindow(), org.lwjgl.glfw.GLFW.GLFW_FOCUSED) == org.lwjgl.glfw.GLFW.GLFW_TRUE)
            + "\nviewport=" + client.getWindow().getWidth() + "x" + client.getWindow().getHeight()
            + "\nconfiguredFrameLimit=" + client.getWindow().getFramerateLimit()
            + "\nworldRenderFrames=" + worldRenderFrames
            + "\nframesWithManifestations=" + framesWithManifestations
            + "\nframesWithPortals=" + framesWithPortals
            + "\ncatalogDungeons=" + ClientDungeonCatalog.dungeonIds().size()
            + "\ncatalogPoolCatalysts=" + mapSize(ClientDungeonCatalog.class, "structurePools")
            + "\ncatalogPreviews=" + mapSize(ClientDungeonCatalog.class, "portalPreviews")
            + "\nloadedEndpointBlocks=" + (client.level == null ? 0 : ManifestationPortalBlockEntity.loadedIn(client.level).size())
            + "\nobjective=" + objectiveObservation()
            + "\njadeTarget=" + JadeTargetBridge.current().map(target -> target.kind() + ":" + target.dungeonId()).orElse("none")
            + "\ndistantHorizonsSuppressed=" + DistantHorizonsClientCompat.shouldSuppress()
            + "\n" + gpuObservation() + "\n" + optionalObservation() + "\n";
        try {
            Files.writeString(Path.of("parity-client-observation.txt"), text);
        } catch (java.io.IOException failure) {
            com.cappleapple.instancednotinfinite.InstancedNotInfinite.LOGGER.warn("Could not write parity observations", failure);
        }
    }

    private static String objectiveObservation() {
        try {
            return String.valueOf(field(ObjectiveHudOverlay.class, null, "current"));
        } catch (ReflectiveOperationException | RuntimeException failure) {
            return failure.toString();
        }
    }

    private static String screenDetails(net.minecraft.client.gui.screens.Screen screen) {
        if (screen == null) return "none";
        for (String name : new String[] { "status", "reason", "details" }) {
            try {
                Object value = field(screen.getClass(), screen, name);
                if (value instanceof net.minecraft.network.chat.Component component) return component.getString();
                if (value != null) return value.toString();
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) { }
        }
        return "none";
    }

    private static String connectionObservation(Minecraft client) {
        try {
            net.minecraft.network.Connection connection = client.getConnection() == null ? null : client.getConnection().getConnection();
            if (connection == null && client.screen != null) {
                try {
                    Object value = field(client.screen.getClass(), client.screen, "connection");
                    if (value instanceof net.minecraft.network.Connection active) connection = active;
                } catch (NoSuchFieldException ignored) { }
            }
            if (connection == null) return "connection=none";
            return "connection=" + connection.getRemoteAddress()
                + "\nconnectionOpen=" + connection.isConnected()
                + "\nconnectionConnecting=" + connection.isConnecting()
                + "\nconnectionListener=" + (connection.getPacketListener() == null ? "none" : connection.getPacketListener().getClass().getName())
                + "\nconnectionPacketsReceived=" + connection.getAverageReceivedPackets()
                + "\nconnectionHandlingFault=" + optionalField(connection, "handlingFault")
                + "\nconnectionPacketsSent=" + connection.getAverageSentPackets()
                + "\n" + channelObservation(connection.channel());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            return "connectionObservationError=" + failure;
        }
    }

    /** Read-only transport observations; this never changes auto-read, handlers, or handshake state. */
    private static String channelObservation(io.netty.channel.Channel channel) {
        if (channel == null) return "channel=none";
        io.netty.util.AttributeKey<Object> protocol = io.netty.util.AttributeKey.valueOf("protocol");
        Object value = channel.hasAttr(protocol) ? channel.attr(protocol).get() : "absent";
        return "channelActive=" + channel.isActive() + "\nchannelOpen=" + channel.isOpen()
            + "\nchannelRegistered=" + channel.isRegistered()
            + "\nchannelAutoRead=" + channel.config().isAutoRead()
            + "\nchannelWritable=" + channel.isWritable() + "\nchannelBytesBeforeWritable=" + channel.bytesBeforeWritable()
            + "\nchannelSelection=" + selectionObservation(channel)
            + "\nchannelLocal=" + channel.localAddress() + "\nchannelRemote=" + channel.remoteAddress()
            + "\nchannelProtocolAttribute=" + value
            + "\nchannelPipeline=" + channel.pipeline().names()
            + "\nchannelHandlers=" + channel.pipeline().toMap().entrySet().stream()
                .map(entry -> entry.getKey() + ":" + entry.getValue().getClass().getName())
                .collect(java.util.stream.Collectors.joining(","));
    }

    private static Object optionalField(Object instance, String name) {
        for (Class<?> type = instance.getClass(); type != null; type = type.getSuperclass()) {
            try { return field(type, instance, name); }
            catch (NoSuchFieldException ignored) { }
            catch (ReflectiveOperationException | RuntimeException | LinkageError failure) { return failure.toString(); }
        }
        return "absent";
    }

    private static String selectionObservation(io.netty.channel.Channel channel) {
        Object value = optionalField(channel, "selectionKey");
        try {
            if (value instanceof java.nio.channels.SelectionKey key) {
                return "valid=" + key.isValid() + ",interestOps=" + key.interestOps() + ",readyOps=" + key.readyOps();
            }
            return String.valueOf(value);
        } catch (RuntimeException failure) { return failure.toString(); }
    }

    private static void processAction(Minecraft client) {
        Path request = Path.of("parity-action.txt");
        if (!Files.isRegularFile(request)) return;
        try {
            lastAction = Files.readString(request).trim().toLowerCase(java.util.Locale.ROOT);
            Files.delete(request);
            switch (lastAction) {
                case "stop" -> {
                    lastActionResult = "client.stop requested";
                    writeActionResult();
                    client.stop();
                    return;
                }
                case "connect", "reconnect" -> lastActionResult = reconnect(client);
                case "search" -> lastActionResult = searchRecipeViewers();
                case "previews-on", "previews-off" -> {
                    var value = com.cappleapple.instancednotinfinite.config.ClientConfig.INSTANCE.showDungeonPreviews;
                    value.set(lastAction.equals("previews-on"));
                    value.save();
                    lastActionResult = "items.showDungeonPreviews=" + value.get();
                }
                case "preview-screen" -> {
                    if (client.player == null) throw new IllegalStateException("No client player");
                    client.setScreen(new CatalystPreviewScreen());
                    lastActionResult = "opened catalyst preview screen";
                }
                case "capture" -> {
                    captureScreenshot(client);
                    lastActionResult = "requested framebuffer capture";
                }
                case "inventory" -> {
                    if (client.player == null) throw new IllegalStateException("No client player");
                    client.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(client.player));
                    lastActionResult = "opened InventoryScreen";
                }
                case "close" -> {
                    client.setScreen(null);
                    lastActionResult = "closed screen";
                }
                case "use" -> {
                    if (client.player == null || client.gameMode == null) throw new IllegalStateException("No game mode or player");
                    if (!(client.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit)
                            || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) {
                        throw new IllegalStateException("Current crosshair does not target a block: " + client.hitResult);
                    }
                    var result = client.gameMode.useItemOn(client.player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
                    lastActionResult = "useItemOn=" + result + ";block=" + hit.getBlockPos()
                        + ";face=" + hit.getDirection() + ";location=" + hit.getLocation();
                }
                case "drop" -> {
                    if (client.player == null) throw new IllegalStateException("No client player");
                    lastActionResult = "player.drop=" + client.player.drop(false);
                }
                default -> lastActionResult = "unknown action";
            }
        } catch (java.io.IOException | RuntimeException | LinkageError failure) {
            lastActionResult = failure.toString();
        }
        writeActionResult();
    }


    /** Uses Minecraft's item renderer with the production item model in each display context. */
    private static final class CatalystPreviewScreen extends net.minecraft.client.gui.screens.Screen {
        private final net.minecraft.world.item.ItemStack[] stacks;
        private Integer previousSwapInterval;
        private final String[] labels = { "Exact dungeon", "Structure pool", "Untargeted" };
        private final net.minecraft.world.item.ItemDisplayContext[] contexts = {
            net.minecraft.world.item.ItemDisplayContext.GUI,
            net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
            net.minecraft.world.item.ItemDisplayContext.GROUND
        };

        private CatalystPreviewScreen() {
            super(net.minecraft.network.chat.Component.literal("Catalyst preview validation"));
            var dungeon = net.minecraft.resources.ResourceLocation.tryParse(
                System.getProperty("ini.parityPreviewDungeon", "minecraft:igloo"));
            var pool = net.minecraft.resources.ResourceLocation.tryParse(
                System.getProperty("ini.parityPreviewPool", "instancednotinfinite:recipe_test_pool"));
            stacks = new net.minecraft.world.item.ItemStack[] {
                ClientDungeonCatalog.itemStack(java.util.Objects.requireNonNull(dungeon)),
                ClientDungeonCatalog.poolItemStack(java.util.Objects.requireNonNull(pool)),
                new net.minecraft.world.item.ItemStack(
                    com.cappleapple.instancednotinfinite.content.ModContent.MANIFESTATION_CATALYST.get())
            };
        }

        @Override
        protected void init() {
            super.init();
            var interval = com.cappleapple.instancednotinfinite.config.ServerConfig.INSTANCE.poolItemSwapIntervalSeconds;
            if (previousSwapInterval == null) previousSwapInterval = interval.get();
            interval.set(3600);
        }

        @Override
        public void removed() {
            if (previousSwapInterval != null) {
                com.cappleapple.instancednotinfinite.config.ServerConfig.INSTANCE.poolItemSwapIntervalSeconds.set(previousSwapInterval);
                previousSwapInterval = null;
            }
            super.removed();
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public void render(net.minecraft.client.gui.GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            super.render(graphics, mouseX, mouseY, partialTick);
            graphics.fill(0, 0, width, height, 0xFF182025);
            graphics.drawCenteredString(font, "Catalyst item appearance", width / 2, 7, 0xFFFFFF);
            boolean previews = com.cappleapple.instancednotinfinite.config.ClientConfig.dungeonPreviewsEnabled();
            graphics.drawCenteredString(font, "items.showDungeonPreviews = " + previews, width / 2, 21,
                previews ? 0xA4E5A2 : 0x79C9FF);
            for (int column = 0; column < stacks.length; column++) {
                int centerX = width * (column * 2 + 1) / 6;
                graphics.drawCenteredString(font, labels[column], centerX, 39, 0xFFFFFF);
                for (int row = 0; row < contexts.length; row++) {
                    int centerY = 84 + row * 78;
                    graphics.fill(centerX - 57, centerY - 28, centerX + 57, centerY + 28, 0xFF28343C);
                    graphics.flush();
                    graphics.pose().pushPose();
                    if (contexts[row] == net.minecraft.world.item.ItemDisplayContext.GUI) {
                        graphics.pose().translate(centerX - 24, centerY - 24, 100);
                        graphics.pose().scale(3, 3, 3);
                        graphics.renderItem(stacks[column], 0, 0);
                    } else {
                        graphics.pose().translate(centerX, centerY, 150);
                        graphics.pose().scale(54, -54, 54);
                        minecraft.getItemRenderer().renderStatic(stacks[column], contexts[row], 15728880,
                            net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
                            graphics.pose(), graphics.bufferSource(), minecraft.level, 0);
                    }
                    graphics.flush();
                    graphics.pose().popPose();
                    String caption = switch (contexts[row]) {
                        case GUI -> "Inventory";
                        case FIRST_PERSON_RIGHT_HAND -> "Held item";
                        default -> "Dropped item";
                    };
                    graphics.drawCenteredString(font, caption, centerX, centerY + 32, 0xB9C8D0);
                }
            }
        }
    }

    private static String reconnect(Minecraft client) {
        if (!(client.screen instanceof net.minecraft.client.gui.screens.DisconnectedScreen
                || client.screen instanceof net.minecraft.client.gui.screens.TitleScreen)
                || client.level != null || client.player != null || client.getConnection() != null) {
            return "reconnect refused: client is not on a title or disconnected screen";
        }
        String address = System.getProperty("ini.parityServerAddress", "127.0.0.1:25571");
        var serverAddress = net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(address);
        var serverData = new net.minecraft.client.multiplayer.ServerData("INI parity", address, net.minecraft.client.multiplayer.ServerData.Type.OTHER);
        net.minecraft.client.gui.screens.ConnectScreen.startConnecting(client.screen, client, serverAddress, serverData, false, null);
        return "reconnecting to " + address;
    }

    private static String searchRecipeViewers() {
        StringBuilder results = new StringBuilder();
        var mods = ModList.get();
        if (mods.isLoaded("emi")) {
            try {
                Class<?> api = Class.forName("dev.emi.emi.api.EmiApi");
                api.getMethod("setSearchText", String.class).invoke(null, "@instanced");
                results.append("emi search applied");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                results.append("emi search failed: ").append(failure);
            }
        }
        if (mods.isLoaded("jei")) {
            if (!results.isEmpty()) results.append("; ");
            try {
                Class<?> plugin = Class.forName("com.cappleapple.instancednotinfinite.compat.jei.InstancedNotInfiniteJeiPlugin");
                Object runtime = field(plugin, null, "runtime");
                if (runtime == null) throw new IllegalStateException("JEI runtime unavailable");
                Class<?> runtimeApi = Class.forName("mezz.jei.api.runtime.IJeiRuntime");
                Object filter = runtimeApi.getMethod("getIngredientFilter").invoke(runtime);
                Class<?> filterApi = Class.forName("mezz.jei.api.runtime.IIngredientFilter");
                filterApi.getMethod("setFilterText", String.class).invoke(filter, "@instanced");
                results.append("jei search applied");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                results.append("jei search failed: ").append(failure);
            }
        }
        return results.isEmpty() ? "no recipe viewer installed" : results.toString();
    }

    private static void writeActionResult() {
        try {
            Files.writeString(Path.of("parity-action-result.txt"),
                "tick=" + ticks + "\naction=" + lastAction + "\nresult=" + lastActionResult + "\n");
        } catch (java.io.IOException failure) {
            com.cappleapple.instancednotinfinite.InstancedNotInfinite.LOGGER.warn("Could not write parity action result", failure);
        }
    }

    private static void captureScreenshot(Minecraft client) {
        if (!SCREENSHOT_PENDING.compareAndSet(false, true)) return;
        final com.mojang.blaze3d.platform.NativeImage screenshot;
        try {
            screenshot = Screenshot.takeScreenshot(client.getMainRenderTarget());
        } catch (RuntimeException failure) {
            screenshotFailure = failure.toString();
            SCREENSHOT_PENDING.set(false);
            return;
        }
        SCREENSHOT_IO.execute(() -> {
            Path temporary = Path.of("parity-client-screenshot.tmp.png");
            try (screenshot) {
                screenshot.writeToFile(temporary);
                Files.move(temporary, Path.of("parity-client-screenshot.png"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                screenshotFailure = "none";
            } catch (java.io.IOException | RuntimeException failure) {
                screenshotFailure = failure.toString();
            } finally {
                SCREENSHOT_PENDING.set(false);
            }
        });
    }

    private static int mapSize(Class<?> type, String fieldName) {
        try { return ((Map<?, ?>)field(type, null, fieldName)).size(); }
        catch (ReflectiveOperationException | RuntimeException | LinkageError failure) { return -1; }
    }

    /** Reads uploaded buffers and their source statistics without changing build scheduling or rendering. */
    private static String gpuObservation() {
        try {
            Map<?, ?> entries = (Map<?, ?>) field(HologramMeshCache.class, null, "ENTRIES");
            int meshes = 0;
            int building = 0;
            int liveBuffers = 0;
            long quads = 0;
            long failedModels = 0;
            long bytes = 0;
            for (Object entry : entries.values()) {
                if (field(entry.getClass(), entry, "job") != null) building++;
                Object mesh = field(entry.getClass(), entry, "mesh");
                if (mesh == null) continue;
                meshes++;
                for (VertexBuffer buffer : (VertexBuffer[]) field(mesh.getClass(), mesh, "buckets")) {
                    if (buffer != null && !buffer.isInvalid() && buffer.getFormat() != null) liveBuffers++;
                }
                Object stats = field(mesh.getClass(), mesh, "stats");
                quads += ((Number) field(stats.getClass(), stats, "quads")).longValue();
                bytes += ((Number) field(stats.getClass(), stats, "gpuBytes")).longValue();
                failedModels += ((Number) field(stats.getClass(), stats, "failedModels")).longValue();
            }
            return "meshCacheEntries=" + entries.size() + "\nmeshBuildJobs=" + building
                + "\nuploadedMeshes=" + meshes + "\nliveGpuBuffers=" + liveBuffers
                + "\nuploadedQuads=" + quads + "\nuploadedGpuBytes=" + bytes
                + "\nfailedBlockModels=" + failedModels
                + "\ngeneratedIcons=" + ((Map<?, ?>) field(DungeonIconCache.class, null, "CACHE")).size();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            return "gpuObservationError=" + failure;
        }
    }

    private static String optionalObservation() {
        var mods = ModList.get();
        String result = "jeiLoaded=" + mods.isLoaded("jei") + "\nemiLoaded=" + mods.isLoaded("emi")
            + "\njadeLoaded=" + mods.isLoaded("jade") + "\njadeActive=" + JadeIntegration.active()
            + "\ndistantHorizonsLoaded=" + mods.isLoaded("distanthorizons");
        try {
            if (mods.isLoaded("jei")) {
                Class<?> plugin = Class.forName("com.cappleapple.instancednotinfinite.compat.jei.InstancedNotInfiniteJeiPlugin");
                result += "\njeiRuntimePresent=" + (field(plugin, null, "runtime") != null)
                    + "\njeiRegisteredCatalysts=" + ((java.util.List<?>) field(plugin, null, "registered")).size();
            }
            if (mods.isLoaded("emi")) {
                Class<?> reload = Class.forName("dev.emi.emi.runtime.EmiReloadManager");
                result += "\nemiIndexLoaded=" + reload.getMethod("isLoaded").invoke(null);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) { result += "\noptionalObservationError=" + failure; }
        return result;
    }

    private static Object field(Class<?> type, Object instance, String name) throws ReflectiveOperationException {
        Map<String, Field> cached = FIELDS.computeIfAbsent(type, ignored -> new java.util.HashMap<>());
        Field field = cached.get(name);
        if (field == null) {
            field = type.getDeclaredField(name);
            field.setAccessible(true);
            cached.put(name, field);
        }
        return field.get(instance);
    }
}
