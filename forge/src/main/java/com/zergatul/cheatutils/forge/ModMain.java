package com.zergatul.cheatutils.forge;

import com.mojang.datafixers.util.Either;
import com.zergatul.cheatutils.Constants;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.common.ModLifecycle;
import com.zergatul.cheatutils.common.events.GatherTooltipComponentsEvent;
import com.zergatul.cheatutils.common.events.PreRenderGuiOverlayEvent;
import com.zergatul.cheatutils.helpers.MixinGuiHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

import java.util.ArrayList;
import java.util.List;

/** Constructed on a mod loading thread: only adds listeners. */
@Mod(Constants.MOD_ID)
public final class ModMain {

    public ModMain() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        modEventBus.addListener(ModMain::onRegisterKeyMappings);
        modEventBus.addListener(ModMain::onRegisterGuiOverlays);

        MinecraftForge.EVENT_BUS.addListener(ForgeEvents::onPreRenderGui);
        MinecraftForge.EVENT_BUS.addListener(ForgeEvents::onPostRenderGui);
        MinecraftForge.EVENT_BUS.addListener(ForgeEvents::onPreRenderGuiOverlay);
        MinecraftForge.EVENT_BUS.addListener(ForgeEvents::onPreRenderTooltip);
        MinecraftForge.EVENT_BUS.addListener(ForgeEvents::onChunkLoad);
        MinecraftForge.EVENT_BUS.addListener(ForgeEvents::onChunkUnload);
    }

    private static void onRegisterKeyMappings(final RegisterKeyMappingsEvent event) {
        ModLifecycle.registerKeyMappings(event::register);
    }

    private static void onRegisterGuiOverlays(final RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("armor", new ArmorGuiOverlay());
        event.registerAboveAll("betterstatus", new BetterStatusEffectsGuiOverlay());
    }

    private static class ForgeEvents {

        private static void onPreRenderGui(RenderGuiEvent.Pre event) {
            MixinGuiHelper.onBeforeRender(event.getGuiGraphics());
        }

        private static void onPostRenderGui(RenderGuiEvent.Post event) {
            MixinGuiHelper.onAfterRender(event.getGuiGraphics());
        }

        private static void onPreRenderGuiOverlay(RenderGuiOverlayEvent.Pre event) {
            if (event.getOverlay().id().equals(VanillaGuiOverlay.PLAYER_LIST.id())) {
                if (Events.PreRenderGuiOverlay.trigger(new PreRenderGuiOverlayEvent(PreRenderGuiOverlayEvent.GuiOverlayType.PLAYER_LIST))) {
                    event.setCanceled(true);
                }
            }
        }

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