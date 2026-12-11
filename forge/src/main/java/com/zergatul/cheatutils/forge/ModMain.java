package com.zergatul.cheatutils.forge;

import com.mojang.datafixers.util.Either;
import com.zergatul.cheatutils.Constants;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.common.ModLifecycle;
import com.zergatul.cheatutils.common.events.GatherTooltipComponentsEvent;
import com.zergatul.cheatutils.utils.DebugScreenExtensions;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

import java.util.ArrayList;
import java.util.List;

/** Constructed on a mod loading thread: only adds listeners. */
@Mod(Constants.MOD_ID)
public final class ModMain {

    public ModMain(FMLJavaModLoadingContext context) {
        BusGroup modBusGroup = context.getModBusGroup();
        FMLCommonSetupEvent.getBus(modBusGroup).addListener(ModMain::onCommonSetup);

        RegisterKeyMappingsEvent.BUS.addListener(ModMain::onRegisterKeyMappings);

        RenderTooltipEvent.GatherComponents.BUS.addListener(ForgeEvents::onPreRenderTooltip);
        ChunkEvent.Load.BUS.addListener(ForgeEvents::onChunkLoad);
        ChunkEvent.Unload.BUS.addListener(ForgeEvents::onChunkUnload);
    }

    private static void onCommonSetup(final FMLCommonSetupEvent event) {
        // Forge has no event for debug screen entries
        event.enqueueWork(() -> {
            MappedRegistry<DebugScreenEntry> registry = (MappedRegistry<DebugScreenEntry>) BuiltInClientRegistries.DEBUG_SCREEN_ENTRY;
            registry.unfreeze();
            try {
                DebugScreenExtensions.register((id, entry) -> Registry.register(registry, id, entry));
            } finally {
                registry.freeze();
            }
        });
    }

    private static void onRegisterKeyMappings(final RegisterKeyMappingsEvent event) {
        ModLifecycle.registerKeyMappings(event::register);
    }

    private static class ForgeEvents {

        private static void onPreRenderTooltip(RenderTooltipEvent.GatherComponents event) {
            List<Component> list = new ArrayList<>();
            Events.GatherTooltipComponents.trigger(new GatherTooltipComponentsEvent(event.getItemStack(), list));
            list.forEach(c -> event.getTooltipElements().add(Either.left(c)));
        }

        private static void onChunkLoad(ChunkEvent.Load event) {
            if (event.getLevel().isClientSide()) {
                Events.RawChunkLoaded.trigger((LevelChunk) event.getChunk());
            }
        }

        private static void onChunkUnload(ChunkEvent.Unload event) {
            if (event.getLevel().isClientSide()) {
                Events.RawChunkUnloaded.trigger((LevelChunk) event.getChunk());
            }
        }
    }
}