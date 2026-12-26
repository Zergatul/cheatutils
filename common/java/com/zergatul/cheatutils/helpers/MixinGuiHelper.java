package com.zergatul.cheatutils.helpers;

import com.mojang.blaze3d.systems.RenderSystem;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.common.events.RenderGuiEvent;
import com.zergatul.cheatutils.common.events.RenderWorldLastEvent;
import com.zergatul.cheatutils.render.gl.GlStateGuard;
import net.minecraft.client.gui.GuiGraphics;

/** ForgeGui overrides whole render method, so loaders have different hooks. */
public class MixinGuiHelper {

    public static void onBeforeRender(GuiGraphics graphics) {
        if (RenderWorldLastEvent.last != null) {
            GlStateGuard guard = GlStateGuard.save();
            Events.PreRenderGui.trigger(new RenderGuiEvent(graphics, RenderWorldLastEvent.last));
            guard.restore();
            RenderSystem.setShaderColor(1, 1, 1, 1);
        }
    }

    public static void onAfterRender(GuiGraphics graphics) {
        if (RenderWorldLastEvent.last != null) {
            GlStateGuard guard = GlStateGuard.save();
            Events.PostRenderGui.trigger(new RenderGuiEvent(graphics, RenderWorldLastEvent.last));
            guard.restore();
        }
    }
}