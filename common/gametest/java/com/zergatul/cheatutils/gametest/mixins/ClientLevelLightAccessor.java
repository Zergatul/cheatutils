package com.zergatul.cheatutils.gametest.mixins;

import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Deque;

@Mixin(ClientLevel.class)
public interface ClientLevelLightAccessor {

    @Accessor("lightUpdateQueue")
    Deque<Runnable> getLightUpdateQueue_Test();
}