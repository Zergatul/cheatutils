package com.zergatul.cheatutils.gametest.mixins;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Minecraft.class)
public interface MinecraftLoopAccessor {

    @Invoker("runTick")
    void runTick_Test(boolean advanceGameTime);

    @Mutable
    @Accessor("levelSource")
    void setLevelSource_Test(LevelStorageSource levelSource);
}