package com.zergatul.cheatutils.forge;

import com.zergatul.cheatutils.modules.visuals.BetterStatusEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

public class BetterStatusEffectsGuiOverlay implements IGuiOverlay {

    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || !gui.shouldDrawSurvivalElements()) {
            return;
        }
        if (!(mc.getCameraEntity() instanceof Player player)) {
            return;
        }
        if (BetterStatusEffects.INSTANCE.getSettings().get().enabled() && !player.getActiveEffects().isEmpty()) {
            gui.setupOverlayRenderState(true, false);
            int height = Math.max(gui.leftHeight, gui.rightHeight) + 24 + mc.font.lineHeight;
            BetterStatusEffects.INSTANCE.render(graphics, player, screenHeight - height);
            gui.leftHeight = gui.rightHeight = height;
        }
    }
}