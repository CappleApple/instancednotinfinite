package com.cappleapple.instancednotinfinite.recipe;

import com.cappleapple.instancednotinfinite.InstancedNotInfinite;
import com.cappleapple.instancednotinfinite.content.CatalystData;
import com.cappleapple.instancednotinfinite.content.ManifestationTargetComponent;
import com.cappleapple.instancednotinfinite.content.ModContent;
import java.util.Optional;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(InstancedNotInfinite.MOD_ID)
@PrefixGameTestTemplate(false)
@SuppressWarnings("deprecation")
public final class StructureRecipeCompatibilityGameTests {
    private StructureRecipeCompatibilityGameTests() {
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void generatedRecipeCraftsTheExpectedLayoutAndTargetNbt(GameTestHelper helper) {
        ResourceLocation dungeon = new ResourceLocation("instancednotinfinite", "surface_igloo");
        PortalRecipeReport report = PortalRecipeGenerationService.INSTANCE.report(dungeon).orElseThrow();
        var loadedRecipe = helper.getLevel().getRecipeManager().byKey(report.recipeId().orElseThrow()).orElseThrow();
        helper.assertTrue(loadedRecipe instanceof ShapedRecipe, "Generated portal recipe must remain a standard shaped recipe");
        ShapedRecipe recipe = (ShapedRecipe)loadedRecipe;
        AbstractContainerMenu menu = new AbstractContainerMenu(null, 0) {
            @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
            @Override public boolean stillValid(Player player) { return true; }
        };
        TransientCraftingContainer grid = new TransientCraftingContainer(menu, 3, 3);
        ItemStack signature = item(report.signature().orElseThrow());
        ItemStack theme = item(report.theme().orElseThrow());
        ItemStack core = item(report.core().orElseThrow());
        ItemStack catalyst = item(report.catalyst().orElseThrow());
        ItemStack[] expectedLayout = {signature, theme, signature, theme, core, theme, signature, catalyst, signature};
        for (int slot = 0; slot < expectedLayout.length; slot++) grid.setItem(slot, expectedLayout[slot].copy());
        helper.assertTrue(recipe.matches(grid, helper.getLevel()), "The STS/TCT/SPS portal layout did not match on Forge 1.20.1");
        ItemStack crafted = recipe.assemble(grid, helper.getLevel().registryAccess());
        helper.assertTrue(crafted.is(ModContent.MANIFESTATION_CATALYST.get()) && crafted.getCount() == 1,
            "Crafting did not produce one manifestation catalyst");
        helper.assertTrue(ManifestationTargetComponent.dungeon(dungeon).equals(CatalystData.target(crafted)),
            "The crafted catalyst lost its exact-dungeon target NBT");
        grid.setItem(7, ItemStack.EMPTY);
        helper.assertTrue(!recipe.matches(grid, helper.getLevel()), "Portal crafting accepted a missing catalyst ingredient");
        helper.succeed();
    }

    private static ItemStack item(ResolvedIngredient role) {
        return new ItemStack(BuiltInRegistries.ITEM.get(role.selectedItem()));
    }

    @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty")
    public static void customPlacementRarityDoesNotResolveItsRegistrationType(GameTestHelper helper) {
        StructurePlacement placement = new StructurePlacement(
            new Vec3i(0, 0, 0), StructurePlacement.FrequencyReductionMethod.DEFAULT,
            0.4F, 0, Optional.empty()) {
            @Override
            protected boolean isPlacementChunk(ChunkGeneratorStructureState state, int chunkX, int chunkZ) {
                return false;
            }

            @Override
            public StructurePlacementType<?> type() {
                throw new ClassCastException("registration wrapper must not be resolved for rarity analysis");
            }
        };

        double rarity = StructureRecipeAnalyzer.placementRarity(placement, 0.6D, 1, 1, true);
        helper.assertTrue(Math.abs(rarity - 0.72D) < 0.000_001D,
            "Custom placement rarity was not calculated from raw structure-set metadata");
        helper.succeed();
    }
}
