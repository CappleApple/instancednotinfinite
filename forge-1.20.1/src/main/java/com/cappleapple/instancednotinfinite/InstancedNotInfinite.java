package com.cappleapple.instancednotinfinite;

import com.cappleapple.instancednotinfinite.config.ServerConfig;
import com.cappleapple.instancednotinfinite.config.ClientConfig;
import com.cappleapple.instancednotinfinite.content.ModContent;
import com.cappleapple.instancednotinfinite.network.ManifestationNetwork;
import com.cappleapple.instancednotinfinite.server.ServerEvents;
import com.mojang.logging.LogUtils;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.common.MinecraftForge;
import org.slf4j.Logger;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.api.distmarker.Dist;

@Mod(InstancedNotInfinite.MOD_ID)
public final class InstancedNotInfinite {
    public static final String MOD_ID = "instancednotinfinite";
    public static final Logger LOGGER = LogUtils.getLogger();

    public InstancedNotInfinite() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModContent.register(modBus);
        ManifestationNetwork.register(modBus);
        if (FMLEnvironment.dist == Dist.CLIENT) {
            com.cappleapple.instancednotinfinite.client.ClientBootstrap.register(modBus);
            ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        }
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, ServerConfig.SPEC);
        modBus.addListener(ServerEvents::serverConfigReloaded);
        ServerEvents.register(MinecraftForge.EVENT_BUS);
    }
}
