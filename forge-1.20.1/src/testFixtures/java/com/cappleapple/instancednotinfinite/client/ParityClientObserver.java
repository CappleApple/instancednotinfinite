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
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;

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
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !Boolean.getBoolean("ini.clientParity")) return;
        Minecraft client = Minecraft.getInstance();
        if (!configured) {
            org.apache.logging.log4j.core.config.Configurator.setLevel("net.minecraft.network.Connection", org.apache.logging.log4j.Level.DEBUG);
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
            + "\njadeTarget=" + JadeTargetBridge.current().map(target -> target.kind() + ":" + target.dungeonId()).orElse("none")
            + "\ndistantHorizonsSuppressed=" + DistantHorizonsClientCompat.shouldSuppress()
            + "\n" + gpuObservation() + "\n" + optionalObservation() + "\n";
        try {
            Files.writeString(Path.of("parity-client-observation.txt"), text);
        } catch (java.io.IOException failure) {
            com.cappleapple.instancednotinfinite.InstancedNotInfinite.LOGGER.warn("Could not write parity observations", failure);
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

    private static String reconnect(Minecraft client) {
        if (!(client.screen instanceof net.minecraft.client.gui.screens.DisconnectedScreen
                || client.screen instanceof net.minecraft.client.gui.screens.TitleScreen)
                || client.level != null || client.player != null || client.getConnection() != null) {
            return "reconnect refused: client is not on a title or disconnected screen";
        }
        String address = System.getProperty("ini.parityServerAddress", "127.0.0.1:25572");
        var serverAddress = net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(address);
        var serverData = new net.minecraft.client.multiplayer.ServerData("INI parity", address, false);
        net.minecraft.client.gui.screens.ConnectScreen.startConnecting(client.screen, client, serverAddress, serverData, false);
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
