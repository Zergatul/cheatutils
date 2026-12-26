package com.zergatul.cheatutils.mixins.common.accessors;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MultiPlayerGameMode.class)
public interface MultiPlayerGameModeAccessor {

    @Accessor("isDestroying")
    boolean getIsDestroying_CU();

    @Accessor("isDestroying")
    void setIsDestroying_CU(boolean value);

    @Accessor("destroyBlockPos")
    BlockPos getDestroyBlockPos_CU();

    @Accessor("destroyBlockPos")
    void setDestroyBlockPos_CU(BlockPos pos);

    @Accessor("destroyProgress")
    float getDestroyProgress_CU();

    @Accessor("destroyDelay")
    int getDestroyDelay_CU();

    @Invoker("ensureHasSentCarriedItem")
    void ensureHasSentCarriedItem_CU();
}