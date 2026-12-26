package com.zergatul.cheatutils.forge;

import com.zergatul.cheatutils.modules.visuals.ArmorOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

public class ArmorGuiOverlay implements IGuiOverlay {

    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
        if (Minecraft.getInstance().options.hideGui || !gui.shouldDrawSurvivalElements()) {
            return;
        }
        if (!(Minecraft.getInstance().getCameraEntity() instanceof Player player)) {
            return;
        }
        if (ArmorOverlay.INSTANCE.getSettings().get().enabled()) {
            gui.setupOverlayRenderState(true, false);
            ArmorOverlay.INSTANCE.render(graphics, player, screenWidth / 2 + 28, screenHeight - gui.rightHeight - 6);
            gui.rightHeight += 12;
        }
    }
}