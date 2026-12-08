package com.cappleapple.instancednotinfinite.config;

import net.minecraftforge.common.ForgeConfigSpec;

/** Client-owned presentation choices that never affect dungeon state or server behavior. */
public final class ClientConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ClientConfig INSTANCE;

    public final ForgeConfigSpec.BooleanValue jadeIntegration;
    public final ForgeConfigSpec.BooleanValue builtInPortalTooltips;
    public final ForgeConfigSpec.BooleanValue showDungeonPreviews;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        INSTANCE = new ClientConfig(builder);
        SPEC = builder.build();
    }

    private ClientConfig(ForgeConfigSpec.Builder builder) {
        builder.push("tooltips");
        jadeIntegration = builder.comment(
                "Use Jade for dungeon loading and portal information when Jade is installed.",
                "Disable this to use the built-in portal panel instead, when that panel is enabled.")
            .define("jadeIntegration", ProductionConfigDefaults.JADE_INTEGRATION);
        builtInPortalTooltips = builder.comment(
                "Show Instanced Not Infinite's built-in loading and portal panel when Jade is unavailable or its integration is disabled.")
            .define("builtInPortalTooltips", ProductionConfigDefaults.BUILT_IN_PORTAL_TOOLTIPS);
        builder.pop();

        builder.push("items");
        showDungeonPreviews = builder.comment(
                "Show dungeon structure icons and miniatures on catalyst items.",
                "Disable this to show portal visuals instead in inventories, hands, and dropped items.")
            .define("showDungeonPreviews", ProductionConfigDefaults.SHOW_DUNGEON_PREVIEWS);
        builder.pop();
    }

    public static boolean jadeIntegrationEnabled() {
        return configuredOrDefault(INSTANCE.jadeIntegration);
    }

    public static boolean builtInPortalTooltipsEnabled() {
        return configuredOrDefault(INSTANCE.builtInPortalTooltips);
    }

    public static boolean dungeonPreviewsEnabled() {
        return configuredOrDefault(INSTANCE.showDungeonPreviews);
    }

    private static boolean configuredOrDefault(ForgeConfigSpec.BooleanValue value) {
        try {
            return value.get();
        } catch (IllegalStateException notLoadedYet) {
            return value.getDefault();
        }
    }
}
