package com.zergatul.cheatutils.mixins.fabric;

import com.zergatul.cheatutils.configs.modules.ReachConfig;
import com.zergatul.cheatutils.modules.hacks.Reach;
import com.zergatul.cheatutils.utils.RayCast;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class MixinGameRenderer {

    @Shadow
    @Final
    private Minecraft minecraft;

    // attack range is hard-coded in vanilla method and cannot be longer than block range
    // inject before TAIL, FreeCam overrides camera entity position until there
    @Inject(method = "pick(F)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/profiling/ProfilerFiller;pop()V"))
    private void onOverrideAttackRange(float partialTicks, CallbackInfo info) {
        ReachConfig config = Reach.INSTANCE.getSettings().get();
        if (!config.overrideAttackRange()) {
            return;
        }

        Entity camera = this.minecraft.getCameraEntity();
        double blockRange = this.minecraft.gameMode.getPickRange();
        this.minecraft.hitResult = RayCast.pick(camera, blockRange, config.attackRange(), partialTicks);
        this.minecraft.crosshairPickEntity = null;
        if (this.minecraft.hitResult instanceof EntityHitResult hit) {
            Entity target = hit.getEntity();
            if (target instanceof LivingEntity || target instanceof ItemFrame) {
                this.minecraft.crosshairPickEntity = target;
            }
        }
    }
}