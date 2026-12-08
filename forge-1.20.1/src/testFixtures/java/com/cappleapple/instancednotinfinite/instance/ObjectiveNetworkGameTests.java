package com.cappleapple.instancednotinfinite.instance;

import com.cappleapple.instancednotinfinite.InstancedNotInfinite;
import com.cappleapple.instancednotinfinite.definition.ObjectiveDefinition;
import com.cappleapple.instancednotinfinite.network.ObjectiveNetwork;
import com.cappleapple.instancednotinfinite.network.ObjectiveProgressPayload;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import net.minecraftforge.gametest.GameTestHolder;

@GameTestHolder(InstancedNotInfinite.MOD_ID)
public final class ObjectiveNetworkGameTests {
    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        return List.of(test("codec", ObjectiveNetworkGameTests::codec), test("snapshots", ObjectiveNetworkGameTests::snapshots));
    }

    private static TestFunction test(String name, java.util.function.Consumer<GameTestHelper> run) {
        return new TestFunction("objective_network", "instancednotinfinite.objective_network_" + name,
            "instancednotinfinite_integration:empty", 1200, 0L, true, run);
    }

    private static void codec(GameTestHelper helper) {
        for (ObjectiveProgressPayload value : List.of(ObjectiveProgressPayload.CLEAR,
            new ObjectiveProgressPayload(UUID.randomUUID(), new ResourceLocation("example:instance"),
                ObjectiveDefinition.Type.DEFEAT_TARGET, "minecraft:zombie", 3, 1, false),
            new ObjectiveProgressPayload(UUID.randomUUID(), new ResourceLocation("example:instance"),
                ObjectiveDefinition.Type.RETURN_ITEM, "minecraft:diamond", 1_000_000, 1_000_000, true))) {
            var buffer = new FriendlyByteBuf(Unpooled.buffer());
            try {
                value.write(buffer);
                assertEqual(helper, ObjectiveProgressPayload.read(buffer), value,
                    "Objective packet round trip");
                assertEqual(helper, buffer.readableBytes(), 0, "Objective packet left unread fields");
            } finally {
                buffer.release();
            }
        }
        helper.succeed();
    }

    private static void snapshots(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        DungeonInstanceManager manager = DungeonInstanceManager.get(server);
        DungeonInstance objective = create(manager, "objective_defeat");
        DungeonInstance legacy = create(manager, "surface_igloo");
        GameProfile firstProfile = new GameProfile(UUID.randomUUID(), "ini-snapshot-a");
        ServerPlayer first = player(server, helper.getLevel(), firstProfile);
        ServerPlayer second = player(server, helper.getLevel(), new GameProfile(UUID.randomUUID(), "ini-snapshot-b"));
        try {
            assertEqual(helper, ObjectiveNetwork.snapshot(manager, first), ObjectiveProgressPayload.CLEAR,
                "Outside player acquired an objective HUD");
            enter(manager, first, objective);
            objective.addObjectiveProgress(1);
            var expected = ObjectiveNetwork.snapshot(manager, first);
            assertEqual(helper, expected.progress(), 1, "Snapshot omitted existing progress");
            assertEqual(helper, expected.instanceId(), objective.id().value(), "Snapshot bound wrong run");
            enter(manager, second, objective);
            assertEqual(helper, ObjectiveNetwork.snapshot(manager, second), expected,
                "Late entrant did not receive shared progress");

            server.getPlayerList().remove(first);
            // Reconnect constructs a fresh connection. The snapshot must not depend on prior client state.
            first = player(server, helper.getLevel(), firstProfile);
            enter(manager, first, objective);
            assertEqual(helper, ObjectiveNetwork.snapshot(manager, first), expected,
                "Reconnect did not reconstruct objective HUD state");
            manager.complete(objective.id());
            helper.assertTrue(ObjectiveNetwork.snapshot(manager, second).completed(),
                "Completion did not update the HUD snapshot");
            helper.assertTrue(manager.leave(first), "Leaving objective run failed");
            assertEqual(helper, ObjectiveNetwork.snapshot(manager, first), ObjectiveProgressPayload.CLEAR,
                "Exit did not clear the objective snapshot");
            enter(manager, first, legacy);
            assertEqual(helper, ObjectiveNetwork.snapshot(manager, first), ObjectiveProgressPayload.CLEAR,
                "Dungeon without an objective retained the previous HUD");
        } catch (InstanceOperationException exception) {
            throw new IllegalStateException(exception);
        } finally {
            server.getPlayerList().remove(first);
            server.getPlayerList().remove(second);
            delete(manager, objective);
            delete(manager, legacy);
        }
        helper.startSequence().thenWaitUntil(() -> {
            helper.assertTrue(manager.get(objective.id()).isEmpty(), "Waiting for objective snapshot cleanup");
            helper.assertTrue(manager.get(legacy.id()).isEmpty(), "Waiting for legacy snapshot cleanup");
        }).thenSucceed();
    }

    private static void assertEqual(GameTestHelper helper, Object actual, Object expected, String message) {
        helper.assertTrue(java.util.Objects.equals(actual, expected), message + ": expected " + expected + ", got " + actual);
    }

    private static ServerPlayer player(MinecraftServer server, ServerLevel level, GameProfile profile) {

        ServerPlayer player = new ServerPlayer(server, level, profile);
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player);
        return player;
    }

    private static DungeonInstance create(DungeonInstanceManager manager, String path) {
        try {
            return manager.create(new ResourceLocation("instancednotinfinite:" + path));
        } catch (InstanceOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static void enter(DungeonInstanceManager manager, ServerPlayer player, DungeonInstance run) {
        try {
            manager.enter(player, run.id());
        } catch (InstanceOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static void delete(DungeonInstanceManager manager, DungeonInstance run) {
        try {
            manager.delete(run.id());
        } catch (InstanceOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
