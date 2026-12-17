package com.zergatul.cheatutils.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL30;

public class MainFrameBuffer {

    private static int lastFrameBufferObject;

    public static void enter() {
        RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
        lastFrameBufferObject = target.frameBufferId;
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, lastFrameBufferObject);
    }

    public static void exit() {
        // TODO: the same frame buffer restored???
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, lastFrameBufferObject);
    }
}