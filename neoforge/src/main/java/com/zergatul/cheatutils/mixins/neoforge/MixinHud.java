package com.zergatul.cheatutils.mixins.neoforge;

import com.zergatul.cheatutils.modules.visuals.ArmorOverlay;
import com.zergatul.cheatutils.modules.PanicModeState;
import com.zergatul.cheatutils.modules.PanicModeCategory;
import com.zergatul.cheatutils.modules.visuals.BetterStatusEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public abstract class MixinHud {

    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    protected abstract Player getCameraPlayer();

    @Shadow
    protected abstract int getVisibleVehicleHeartRows(int p_93013_);

    @Shadow
    protected abstract LivingEntity getPlayerVehicleWithHealth();

    @Shadow
    protected abstract int getVehicleMaxHearts(LivingEntity entity);

    @Inject(at = @At("TAIL"), method = "extractAirLevel")
    private void onAfterRenderAirLevel(GuiGraphicsExtractor graphics, CallbackInfo info) {
        if (PanicModeState.isActive(PanicModeCategory.VISUALS)) return;
        Player player = this.getCameraPlayer();
        if (player == null) {
            return;
        }

        if (ArmorOverlay.INSTANCE.getSettings().get().enabled()) {
            int j1 = graphics.guiHeight() - 39;
            int j2 = j1 - 10;

            LivingEntity livingentity = this.getPlayerVehicleWithHealth();
            int l2 = this.getVehicleMaxHearts(livingentity);
            if (l2 == 0) {
                j2 -= 10;
            }

            int k3 = this.getVisibleVehicleHeartRows(l2) - 1;
            j2 -= k3 * 10;

            int i3 = player.getMaxAirSupply();
            int j3 = Math.min(player.getAirSupply(), i3);
            if (player.isEyeInFluid(FluidTags.WATER) || j3 < i3) {
                j2 -= 10;
            }

            ArmorOverlay.INSTANCE.render(graphics, player, graphics.guiWidth() / 2 + 28, j2 - 6);
        }

        if (BetterStatusEffects.INSTANCE.getSettings().get().enabled()) {
            BetterStatusEffects.INSTANCE.render(graphics, player, graphics.guiHeight() - 50 - 2 * this.minecraft.font.lineHeight - 25);
        }
    }
}