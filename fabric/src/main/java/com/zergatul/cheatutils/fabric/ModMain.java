package com.zergatul.cheatutils.fabric;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.common.ModLifecycle;
import com.zergatul.cheatutils.utils.DebugScreenExtensions;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;

/** Runs inside the Minecraft constructor, before options and the debug profile are loaded. */
public final class ModMain implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> Events.RawChunkLoaded.trigger(chunk));
        ClientChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> Events.RawChunkUnloaded.trigger(chunk));

        // Fabric has no events for these, this is early enough
        ModLifecycle.registerKeyMappings(KeyBindingHelper::registerKeyBinding);
        DebugScreenExtensions.register(DebugScreenEntries::register);
    }
}
