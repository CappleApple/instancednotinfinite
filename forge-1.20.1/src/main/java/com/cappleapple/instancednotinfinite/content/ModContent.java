package com.cappleapple.instancednotinfinite.content;

import com.cappleapple.instancednotinfinite.InstancedNotInfinite;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.DeferredRegister;

public final class ModContent {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, InstancedNotInfinite.MOD_ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, InstancedNotInfinite.MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
        DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, InstancedNotInfinite.MOD_ID);
    public static final RegistryObject<ManifestationPortalBlock> MANIFESTATION_PORTAL = BLOCKS.register(
        "manifestation_portal", () -> new ManifestationPortalBlock(BlockBehaviour.Properties.of().noCollission().strength(-1.0F, 3_600_000.0F).lightLevel(state -> 10).noLootTable()));

    public static final Supplier<BlockEntityType<ManifestationPortalBlockEntity>> MANIFESTATION_PORTAL_BLOCK_ENTITY =
        BLOCK_ENTITY_TYPES.register("manifestation_portal", () ->
            BlockEntityType.Builder.of(ManifestationPortalBlockEntity::new, MANIFESTATION_PORTAL.get()).build(null));

    public static final RegistryObject<ManifestationCatalystItem> MANIFESTATION_CATALYST = ITEMS.register(
        "manifestation_catalyst", () -> new ManifestationCatalystItem(new Item.Properties().stacksTo(16)));

    private ModContent() {
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        BLOCK_ENTITY_TYPES.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(ModContent::creativeTabs);
    }

    private static void creativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(MANIFESTATION_CATALYST);
        }
    }
}
