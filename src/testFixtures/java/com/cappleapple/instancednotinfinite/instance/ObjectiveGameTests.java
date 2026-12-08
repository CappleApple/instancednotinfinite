package com.cappleapple.instancednotinfinite.instance;

import com.cappleapple.instancednotinfinite.InstancedNotInfinite;
import com.cappleapple.instancednotinfinite.content.ManifestationPortalBlockEntity;
import com.cappleapple.instancednotinfinite.content.PortalCompletionOffering;
import com.cappleapple.instancednotinfinite.definition.DefinitionParser;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

@GameTestHolder(InstancedNotInfinite.MOD_ID)
public final class ObjectiveGameTests {
    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        return List.of(
            test("persistence", ObjectiveGameTests::persistence),
            test("target_validation", ObjectiveGameTests::targetValidation),
            test("completion_recovery", ObjectiveGameTests::completionRecovery),
            test("shared_kills", ObjectiveGameTests::sharedKills),
            test("return_items", ObjectiveGameTests::returnItems),
            test("legacy_offering", ObjectiveGameTests::legacyOffering));
    }

    private static TestFunction test(String name, java.util.function.Consumer<GameTestHelper> run) {
        return new TestFunction("objectives", "instancednotinfinite.objectives_" + name,
            "instancednotinfinite_integration:empty", 1200, 0L, true, run);
    }

    private static void persistence(GameTestHelper helper) {
        try {
            var definition = DefinitionParser.parse("example:objective", JsonParser.parseString("""
                {"formatVersion":1,"structure":"minecraft:igloo/top","structureKind":"template",
                 "biomes":["minecraft:snowy_plains"],"environment":{"type":"surface"},
                 "objective":{"type":"return_item","target":"minecraft:diamond","count":3}}
                """));
            helper.assertValueEqual(DungeonDefinitionNbt.load(DungeonDefinitionNbt.save(definition)), definition,
                "Objective snapshot round trip");
            var instance = new DungeonInstance(new InstanceId(UUID.randomUUID()), definition,
                ResourceLocation.parse("example:instance"), ResourceLocation.parse(definition.structure()),
                definition.structureKind(), ResourceLocation.parse("minecraft:snowy_plains"), 1L, 1000L);
            helper.assertValueEqual(instance.addObjectiveProgress(1), 0, "Creating instance must not accept progress");
            instance.transition(InstanceState.ACTIVE, 1001L);
            helper.assertValueEqual(instance.addObjectiveProgress(1), 1, "Initial progress");
            var restored = DungeonInstance.load(instance.save()).orElseThrow();
            helper.assertValueEqual(restored.objectiveProgress(), 1, "Shared progress was not persisted");
            helper.assertValueEqual(restored.definition().objective(), definition.objective(), "Snapshot changed objective");
            helper.assertValueEqual(restored.addObjectiveProgress(Integer.MAX_VALUE), 2, "Progress must saturate at goal");
            helper.assertValueEqual(restored.objectiveProgress(), 3, "Saturated goal");
            helper.assertValueEqual(restored.addObjectiveProgress(-1), 0, "Negative progress must be ignored");
            restored.transition(InstanceState.COMPLETED, 1002L);
            helper.assertValueEqual(restored.addObjectiveProgress(1), 0, "Completed instance accepted progress");
            var legacy = instance.save();
            legacy.getCompound("Definition").remove("Objective");
            legacy.remove("ObjectiveProgress");
            var oldInstance = DungeonInstance.load(legacy).orElseThrow();
            helper.assertTrue(oldInstance.definition().objective() == null, "Legacy snapshot enabled objectives");
            helper.assertValueEqual(oldInstance.objectiveProgress(), 0, "Legacy progress must default to zero");
            helper.assertValueEqual(oldInstance.addObjectiveProgress(1), 0, "Legacy run accepted objective progress");
        } catch (com.cappleapple.instancednotinfinite.definition.DefinitionException exception) {
            throw new IllegalStateException(exception);
        }
        helper.succeed();
    }

    private static void targetValidation(GameTestHelper helper) {
        for (String kind : List.of("defeat_target", "return_item")) {
            List<String> invalid = kind.equals("return_item")
                ? List.of("example:missing_objective_item", "minecraft:air")
                : List.of("example:missing_objective_entity");
            for (String target : invalid) {
                try {
                    var json = JsonParser.parseString("""
                        {"formatVersion":1,"structure":"minecraft:igloo/top","structureKind":"template",
                         "biomes":["minecraft:snowy_plains"],"environment":{"type":"surface"}}
                        """).getAsJsonObject();
                    var objective = new com.google.gson.JsonObject();
                    objective.addProperty("type", kind);
                    objective.addProperty("target", target);
                    json.add("objective", objective);
                    var definition = DefinitionParser.parse("example:invalid_target", json);
                    try {
                        com.cappleapple.instancednotinfinite.definition.DefinitionResolver.resolveForPreparation(
                            helper.getLevel().registryAccess(), definition, 1L);
                        helper.fail("Unknown or unusable objective target was accepted: " + target);
                    } catch (com.cappleapple.instancednotinfinite.definition.ResolutionException expected) {
                        helper.assertTrue(expected.getMessage().contains(target), "Target error omitted the invalid ID");
                    }
                } catch (com.cappleapple.instancednotinfinite.definition.DefinitionException exception) {
                    throw new IllegalStateException(exception);
                }
            }
        }
        helper.succeed();
    }

    private static void completionRecovery(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        DungeonInstanceManager manager = DungeonInstanceManager.get(server);
        DungeonInstance run = create(manager, "objective_return");
        var completions = new java.util.concurrent.atomic.AtomicInteger();
        java.util.function.Consumer<com.cappleapple.instancednotinfinite.api.event.DungeonCompletedEvent> count = event -> {
            if (event.instance().id().equals(run.id().value())) completions.incrementAndGet();
        };
        NeoForge.EVENT_BUS.addListener(count);
        try {
            run.addObjectiveProgress(3);
            var restored = DungeonInstance.load(run.save()).orElseThrow();
            DungeonInstanceSavedData.get(server).put(restored);
            helper.assertValueEqual(restored.state(), InstanceState.ACTIVE, "Recovery fixture must precede completion");
            com.cappleapple.instancednotinfinite.objective.DungeonObjectives.retryCompletion(server);
            helper.assertValueEqual(restored.state(), InstanceState.COMPLETED, "Full saved progress did not complete after recovery");
            com.cappleapple.instancednotinfinite.objective.DungeonObjectives.retryCompletion(server);
            helper.assertValueEqual(completions.get(), 1, "Recovery emitted completion more than once");
        } finally {
            NeoForge.EVENT_BUS.unregister(count);
            delete(manager, run);
        }
        cleanup(helper, manager, List.of(run));
    }

    private static void sharedKills(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        DungeonInstanceManager manager = DungeonInstanceManager.get(server);
        DungeonInstance run = create(manager, "objective_defeat");
        DungeonInstance other = create(manager, "objective_defeat");
        ServerPlayer first = player(server, helper.getLevel(), "ini-objective-a");
        ServerPlayer second = player(server, helper.getLevel(), "ini-objective-b");
        try {
            enter(manager, first, run);
            ServerLevel level = first.serverLevel();
            BlockPos center = run.plan().orElseThrow().entryPosition();
            kill(level, center, EntityType.PIG.create(level), level.damageSources().playerAttack(first));
            kill(level, center, new Zombie(level), level.damageSources().generic());
            kill(helper.getLevel(), helper.absolutePos(BlockPos.ZERO), new Zombie(helper.getLevel()),
                helper.getLevel().damageSources().playerAttack(second));
            kill(level, center, new Zombie(level), level.damageSources().playerAttack(second));
            Zombie cancelled = new Zombie(level);
            java.util.function.Consumer<LivingDeathEvent> preventDeath = event -> {
                if (event.getEntity() == cancelled) event.setCanceled(true);
            };
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, preventDeath);
            try {
                kill(level, center, cancelled, level.damageSources().playerAttack(first));
            } finally {
                NeoForge.EVENT_BUS.unregister(preventDeath);
            }
            helper.assertValueEqual(run.objectiveProgress(), 0, "Unrelated deaths advanced the objective");
            Zombie noDrops = new Zombie(level);
            java.util.function.Consumer<LivingDropsEvent> preventDrops = event -> {
                if (event.getEntity() == noDrops) event.setCanceled(true);
            };
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, preventDrops);
            try {
                kill(level, center, noDrops, level.damageSources().playerAttack(first));
            } finally {
                NeoForge.EVENT_BUS.unregister(preventDrops);
            }
            helper.assertValueEqual(run.objectiveProgress(), 1, "First participant's kill was not counted");
            noDrops.die(level.damageSources().playerAttack(first));
            helper.assertValueEqual(run.objectiveProgress(), 1, "Repeated die call counted the same corpse twice");
            helper.assertValueEqual(run.state(), InstanceState.ACTIVE, "Run completed before required count");
            helper.assertValueEqual(DungeonInstance.load(run.save()).orElseThrow().objectiveProgress(), 1,
                "Kill progress was not saved");
            enter(manager, second, run);
            var lootRule = level.getGameRules().getRule(GameRules.RULE_DOMOBLOOT);
            boolean originalLoot = lootRule.get();
            lootRule.set(false, server);
            try {
                kill(level, center, new Zombie(level), level.damageSources().playerAttack(second));
            } finally {
                lootRule.set(originalLoot, server);
            }
            helper.assertValueEqual(run.objectiveProgress(), 2, "Participants did not share kill progress");
            helper.assertValueEqual(run.state(), InstanceState.COMPLETED, "Objective did not use completion lifecycle");
            kill(level, center, new Zombie(level), level.damageSources().playerAttack(first));
            helper.assertValueEqual(run.objectiveProgress(), 2, "Completed objective counted another death");
            helper.assertValueEqual(other.objectiveProgress(), 0, "Progress leaked into a different instance");
        } finally {
            server.getPlayerList().remove(first);
            server.getPlayerList().remove(second);
            delete(manager, run);
            delete(manager, other);
        }
        cleanup(helper, manager, List.of(run, other));
    }

    private static void returnItems(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        DungeonInstanceManager manager = DungeonInstanceManager.get(server);
        DungeonInstance run = create(manager, "objective_return");
        DungeonInstance other = create(manager, "objective_return");
        ServerPlayer first = player(server, helper.getLevel(), "ini-return-a");
        ServerPlayer second = player(server, helper.getLevel(), "ini-return-b");
        try {
            enter(manager, first, run);
            enter(manager, second, run);
            ServerLevel level = first.serverLevel();
            ManifestationPortalBlockEntity portal = returnPortal(level, run);
            ItemEntity wrong = item(level, portal, new ItemStack(Items.BLAZE_POWDER, 2));
            PortalCompletionOffering.tick(server);
            helper.assertValueEqual(run.objectiveProgress(), 0, "Default offering bypassed the objective");
            helper.assertValueEqual(run.state(), InstanceState.ACTIVE, "Default offering completed objective run");
            helper.assertValueEqual(wrong.getItem().getCount(), 2, "Unrelated offering was consumed");
            wrong.discard();

            ItemEntity away = new ItemEntity(level, portal.getBlockPos().getX() + 20,
                portal.getBlockPos().getY(), portal.getBlockPos().getZ(), new ItemStack(Items.DIAMOND, 4));
            level.addFreshEntity(away);
            PortalCompletionOffering.tick(server);
            helper.assertValueEqual(run.objectiveProgress(), 0, "Items outside the return portal were counted");
            away.discard();

            ItemEntity firstOffering = item(level, portal, new ItemStack(Items.DIAMOND));
            firstOffering.setThrower(first);
            PortalCompletionOffering.tick(server);
            helper.assertTrue(firstOffering.isRemoved(), "Contributed item was not consumed");
            helper.assertValueEqual(run.objectiveProgress(), 1, "First contribution missing");
            ItemEntity secondOffering = item(level, portal, new ItemStack(Items.DIAMOND, 4));
            secondOffering.setThrower(second);
            PortalCompletionOffering.tick(server);
            helper.assertValueEqual(run.objectiveProgress(), 3, "Contributions were not shared");
            helper.assertValueEqual(secondOffering.getItem().getCount(), 2, "Excess items were consumed");
            helper.assertValueEqual(run.state(), InstanceState.COMPLETED, "Offering objective did not complete run");
            PortalCompletionOffering.tick(server);
            helper.assertValueEqual(secondOffering.getItem().getCount(), 2, "Completed run consumed excess twice");
            helper.assertValueEqual(other.objectiveProgress(), 0, "Offering progress leaked to another instance");
        } finally {
            server.getPlayerList().remove(first);
            server.getPlayerList().remove(second);
            delete(manager, run);
            delete(manager, other);
        }
        cleanup(helper, manager, List.of(run, other));
    }

    private static void legacyOffering(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        DungeonInstanceManager manager = DungeonInstanceManager.get(server);
        DungeonInstance run = create(manager, "surface_igloo");
        try {
            ServerLevel level = level(server, run);
            ItemEntity offering = item(level, returnPortal(level, run), new ItemStack(Items.BLAZE_POWDER, 2));
            PortalCompletionOffering.tick(server);
            helper.assertTrue(run.definition().objective() == null, "Legacy fixture unexpectedly has an objective");
            helper.assertValueEqual(run.state(), InstanceState.COMPLETED, "Legacy completion offering stopped working");
            helper.assertValueEqual(offering.getItem().getCount(), 1, "Legacy offering must still consume one item");
        } finally {
            delete(manager, run);
        }
        cleanup(helper, manager, List.of(run));
    }

    private static void kill(ServerLevel level, BlockPos pos, LivingEntity mob, DamageSource source) {
        mob.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        level.addFreshEntity(mob);
        mob.hurt(source, 1000.0F);
        mob.discard();
    }

    private static ItemEntity item(ServerLevel level, ManifestationPortalBlockEntity portal, ItemStack stack) {
        Vec3 center = portal.interactionBounds().getCenter();
        ItemEntity item = new ItemEntity(level, center.x, center.y, center.z, stack);
        item.setNoGravity(true);
        item.setDeltaMovement(Vec3.ZERO);
        item.setNeverPickUp();
        level.addFreshEntity(item);
        return item;
    }

    private static ManifestationPortalBlockEntity returnPortal(ServerLevel level, DungeonInstance run) {
        return ManifestationPortalBlockEntity.loadedIn(level).stream()
            .filter(portal -> portal.endpoint() == ManifestationPortalBlockEntity.Endpoint.RETURN)
            .filter(portal -> portal.instanceId().filter(run.id().value()::equals).isPresent())
            .findFirst().orElseThrow(() -> new IllegalStateException("Run has no loaded return portal"));
    }

    private static ServerPlayer player(MinecraftServer server, ServerLevel level, String name) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false);
        ServerPlayer player = new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        return player;
    }

    private static ServerLevel level(MinecraftServer server, DungeonInstance instance) {
        return server.getLevel(ResourceKey.create(Registries.DIMENSION, instance.dimensionId()));
    }

    private static DungeonInstance create(DungeonInstanceManager manager, String path) {
        try {
            return manager.create(ResourceLocation.parse("instancednotinfinite:" + path));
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

    private static void cleanup(GameTestHelper helper, DungeonInstanceManager manager, List<DungeonInstance> runs) {
        helper.startSequence().thenWaitUntil(() -> {
            for (DungeonInstance run : runs) helper.assertTrue(manager.get(run.id()).isEmpty(), "Waiting for objective cleanup");
        }).thenSucceed();
    }
}
