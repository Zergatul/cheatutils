package com.zergatul.cheatutils.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL30;

public class MainFrameBuffer {

    public static void bind() {
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, getFBO());
    }

    private static int getFBO() {
        RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
        return target.frameBufferId;
    }
}