package com.zergatul.cheatutils.fabric;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.common.ModLifecycle;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;

/** Runs inside the Minecraft constructor, before options are loaded. */
public final class ModMain implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> Events.RawChunkLoaded.trigger(chunk));
        ClientChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> Events.RawChunkUnloaded.trigger(chunk));

        // Fabric has no event for this, this is early enough
        ModLifecycle.registerKeyMappings(KeyBindingHelper::registerKeyBinding);
    }
}
