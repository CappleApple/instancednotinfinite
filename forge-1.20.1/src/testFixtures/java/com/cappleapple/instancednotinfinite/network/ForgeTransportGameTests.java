package com.cappleapple.instancednotinfinite.network;

import com.cappleapple.instancednotinfinite.InstancedNotInfinite;
import com.cappleapple.instancednotinfinite.content.CatalystData;
import com.cappleapple.instancednotinfinite.content.ManifestationTargetComponent;
import com.cappleapple.instancednotinfinite.content.ModContent;
import com.cappleapple.instancednotinfinite.instance.InstanceLifecycleOverrides;
import com.cappleapple.instancednotinfinite.manifestation.AnimationMode;
import com.cappleapple.instancednotinfinite.manifestation.ManifestationState;
import com.cappleapple.instancednotinfinite.manifestation.PreparationParticleStyle;
import com.cappleapple.instancednotinfinite.snapshot.VisualLayer;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;

@GameTestHolder(InstancedNotInfinite.MOD_ID)
@net.minecraftforge.gametest.PrefixGameTestTemplate(false)
public final class ForgeTransportGameTests {
    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void allClientMessagesRoundTrip(GameTestHelper helper) {
        UUID id = UUID.randomUUID();
        ResourceLocation dungeon = new ResourceLocation(InstancedNotInfinite.MOD_ID, "sky_arena");
        var start = new ManifestationStartPayload(id, new ResourceLocation("minecraft", "overworld"),
            new BlockPos(-45, 64, 123), 237, UUID.randomUUID(), dungeon, -145L,
            AnimationMode.GROUND_UP, ManifestationState.MANIFESTING, 0.6F, 0.4F, 123456L,
            32, 48, 24, -2, 1, -3, 34, 50, 25, 8F, 9F, 7F, 0.3F, 0.8F,
            40, 30, 20, 1.5F, 2.5F, 0.35F, 1F, 2F, 0.2F,
            0xF5010104, 0x732AAAFF, PreparationParticleStyle.SPIRAL, 0xAA33FF, 12, 0.5F, 2F);
        roundTrip(helper, start, ManifestationStartPayload::write, ManifestationStartPayload::new);
        roundTrip(helper, new ManifestationBlocksPayload(id, List.of(
            new ManifestationBlocksPayload.Entry(-2, 20, -3, 15, VisualLayer.STRUCTURE),
            new ManifestationBlocksPayload.Entry(4, 0, 9, 5, VisualLayer.TERRAIN))),
            ManifestationBlocksPayload::write, ManifestationBlocksPayload::new);
        roundTrip(helper, new ManifestationProgressPayload(id, ManifestationState.PORTAL_OPEN,
            1F, 1F, 987L, 0xF5010104, 0x732AAAFF, 1200, 456, true),
            ManifestationProgressPayload::write, ManifestationProgressPayload::new);
        roundTrip(helper, new ManifestationRemovePayload(id), ManifestationRemovePayload::write, ManifestationRemovePayload::new);
        roundTrip(helper, new DungeonCatalogPayload(UUID.randomUUID(), List.of(
            new DungeonCatalogPayload.DungeonEntry(dungeon, 0xF5010104, 0x732AAAFF, true)), List.of(
            new DungeonCatalogPayload.StructurePoolEntry(new ResourceLocation("minecraft", "village"), List.of(dungeon)))),
            DungeonCatalogPayload::write, DungeonCatalogPayload::new);
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void catalystMetadataSurvivesItemSaveAndCopy(GameTestHelper helper) {
        InstanceLifecycleOverrides lifecycle = InstanceLifecycleOverrides.of(-1, 60, 120);
        for (ManifestationTargetComponent target : List.of(
                ManifestationTargetComponent.pool(),
                ManifestationTargetComponent.dungeon(new ResourceLocation(InstancedNotInfinite.MOD_ID, "sky_arena")),
                ManifestationTargetComponent.structurePool(new ResourceLocation("minecraft", "village")))) {
            ItemStack stack = new ItemStack(ModContent.MANIFESTATION_CATALYST.get(), 3);
            stack.getOrCreateTag().putString("OtherModData", "preserved");
            CatalystData.setTarget(stack, target);
            CatalystData.setLifecycle(stack, lifecycle);
            ItemStack restored = ItemStack.of(stack.save(new CompoundTag()));
            helper.assertTrue(target.equals(CatalystData.target(restored.copy())), "Catalyst target changed during save or copy");
            helper.assertTrue(lifecycle.equals(CatalystData.lifecycle(restored)), "Lifecycle overrides changed during save");
            helper.assertTrue(restored.getCount() == 3, "Catalyst count changed during save");
            helper.assertTrue("preserved".equals(restored.getTag().getString("OtherModData")), "Other item NBT was overwritten");
        }
        helper.succeed();
    }

    private static <T> void roundTrip(GameTestHelper helper, T value,
            BiConsumer<T, FriendlyByteBuf> encoder, Function<FriendlyByteBuf, T> decoder) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            encoder.accept(value, buffer);
            helper.assertTrue(value.equals(decoder.apply(buffer)), "Forge message lost fields: " + value.getClass().getSimpleName());
            helper.assertTrue(buffer.readableBytes() == 0, "Forge message decoder did not consume the complete packet");
        } finally {
            buffer.release();
        }
    }
}
