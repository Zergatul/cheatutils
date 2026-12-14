package com.zergatul.cheatutils.clienttest.mixins;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** There is no renderer and no sound manager in tests, level created without level extractor. */
@Mixin(ClientLevel.class)
public abstract class MixinClientLevel {

    @Shadow
    private int skyFlashTime;

    @Inject(method = "sendBlockUpdated", at = @At("HEAD"), cancellable = true)
    private void onSendBlockUpdated(BlockPos pos, BlockState old, BlockState current, int updateFlags, CallbackInfo info) {
        info.cancel();
    }

    @Inject(method = "onSectionBecomingNonEmpty", at = @At("HEAD"), cancellable = true)
    private void onSectionBecomingNonEmpty(long sectionNode, CallbackInfo info) {
        info.cancel();
    }

    @Inject(method = "setBlocksDirty", at = @At("HEAD"), cancellable = true)
    private void onSetBlocksDirty(BlockPos pos, BlockState oldState, BlockState newState, CallbackInfo info) {
        info.cancel();
    }

    @Inject(method = "setSectionDirtyWithNeighbors", at = @At("HEAD"), cancellable = true)
    private void onSetSectionDirtyWithNeighbors(int chunkX, int chunkY, int chunkZ, CallbackInfo info) {
        info.cancel();
    }

    @Inject(method = "setSectionRangeDirty", at = @At("HEAD"), cancellable = true)
    private void onSetSectionRangeDirty(int minSectionX, int minSectionY, int minSectionZ, int maxSectionX, int maxSectionY, int maxSectionZ, CallbackInfo info) {
        info.cancel();
    }

    @Inject(method = "onBlockEntityAdded", at = @At("HEAD"), cancellable = true)
    private void onBlockEntityAdded(BlockEntity blockEntity, CallbackInfo info) {
        // looks up block entity renderer
        info.cancel();
    }

    @Inject(method = "getSkyFlashTime", at = @At("HEAD"), cancellable = true)
    private void onGetSkyFlashTime(CallbackInfoReturnable<Integer> info) {
        // vanilla checks hideLightningFlash option
        info.setReturnValue(skyFlashTime);
    }

    // there is no sound manager, sounds are dropped

    @Inject(method = "playSound", at = @At("HEAD"), cancellable = true)
    private void onPlaySound(double x, double y, double z, SoundEvent sound, SoundSource source, float volume, float pitch, boolean distanceDelay, long seed, CallbackInfo info) {
        info.cancel();
    }

    @Inject(
            method = "playSeededSound(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
            at = @At("HEAD"),
            cancellable = true)
    private void onPlaySeededEntitySound(Entity except, Entity sourceEntity, Holder<SoundEvent> sound, SoundSource source, float volume, float pitch, long seed, CallbackInfo info) {
        info.cancel();
    }

    @Inject(
            method = "playLocalSound(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V",
            at = @At("HEAD"),
            cancellable = true)
    private void onPlayLocalEntitySound(Entity sourceEntity, SoundEvent sound, SoundSource source, float volume, float pitch, CallbackInfo info) {
        info.cancel();
    }

    @Inject(method = "playPlayerSound", at = @At("HEAD"), cancellable = true)
    private void onPlayPlayerSound(SoundEvent sound, SoundSource source, float volume, float pitch, CallbackInfo info) {
        info.cancel();
    }
}