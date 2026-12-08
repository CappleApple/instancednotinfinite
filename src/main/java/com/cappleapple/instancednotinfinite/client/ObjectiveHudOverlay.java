package com.cappleapple.instancednotinfinite.client;

import com.cappleapple.instancednotinfinite.definition.ObjectiveDefinition;
import com.cappleapple.instancednotinfinite.network.ObjectiveProgressPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Compact, shared dungeon objective panel, independent of portal tooltips and Jade. */
public final class ObjectiveHudOverlay {
    private static ObjectiveProgressPayload current = ObjectiveProgressPayload.CLEAR;

    private ObjectiveHudOverlay() {}

    public static void update(ObjectiveProgressPayload payload) { current = payload; }
    public static void clear() { current = ObjectiveProgressPayload.CLEAR; }

    public static void render(GuiGraphics gui, DeltaTracker partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        var snapshot = current;
        if (minecraft.player == null || minecraft.level == null || minecraft.screen != null || minecraft.options.hideGui
            || snapshot.instanceId() == null || !minecraft.level.dimension().location().equals(snapshot.dimensionId())) return;

        ResourceLocation target = ResourceLocation.parse(snapshot.target());
        boolean defeat = snapshot.objectiveType() == ObjectiveDefinition.Type.DEFEAT_TARGET;
        Component targetName = defeat ? BuiltInRegistries.ENTITY_TYPE.get(target).getDescription()
            : Component.translatable(BuiltInRegistries.ITEM.get(target).getDescriptionId());
        Component title = Component.translatable(snapshot.completed() ? "instancednotinfinite.objective.complete"
            : defeat ? "instancednotinfinite.objective.defeat" : "instancednotinfinite.objective.return", targetName);
        Component progress = Component.translatable("instancednotinfinite.objective.progress", snapshot.progress(), snapshot.required());
        int available = Math.max(40, gui.guiWidth() - 16);
        int width = Math.min(available, Math.max(148, Math.min(224,
            Math.max(minecraft.font.width(title), minecraft.font.width(progress)) + 16)));
        int x = 8;
        int y = Math.max(8, gui.guiHeight() / 4);
        gui.fill(x, y, x + width, y + 39, 0xD9180922);
        gui.fill(x, y, x + 2, y + 39, snapshot.completed() ? 0xFF71BD89 : 0xFF8D50C4);
        gui.drawString(minecraft.font, minecraft.font.plainSubstrByWidth(title.getString(), width - 16), x + 8, y + 6, 0xFFF4F1F8);
        gui.drawString(minecraft.font, progress, x + 8, y + 18, 0xFFB9ADC4);
        int barWidth = width - 16;
        gui.fill(x + 8, y + 31, x + 8 + barWidth, y + 34, 0xFF281E2D);
        int fill = (int)((long)barWidth * snapshot.progress() / snapshot.required());
        gui.fill(x + 8, y + 31, x + 8 + fill, y + 34, snapshot.completed() ? 0xFF71BD89 : 0xFF8D50C4);
    }
}
