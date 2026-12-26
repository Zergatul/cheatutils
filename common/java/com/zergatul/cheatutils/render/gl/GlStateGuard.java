package com.zergatul.cheatutils.render.gl;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.BufferUploader;
import org.lwjgl.opengl.GL33;

import static org.lwjgl.opengl.GL30.*;

// 1.21.1 and older. Vanilla caches GL state in GlStateManager and skips GL calls when the cached value matches,
// while CheatUtils renderers change the same state with raw GL calls. The guard saves the GL state before
// CheatUtils renders and restores it afterward, updating GlStateManager caches as well as GL itself.
public class GlStateGuard {

    // vanilla units 0-2, and the unit CheatUtils programs bind their textures and samplers to (Program.unit)
    private static final int[] TEXTURE_UNITS = { 0, 1, 2, 7 };

    private final int[] textures = new int[TEXTURE_UNITS.length];
    private final int[] samplers = new int[TEXTURE_UNITS.length];
    private int program;
    private int vertexArray;
    private int arrayBuffer;
    private int drawFrameBuffer;
    private int readFrameBuffer;
    private int activeTexture;
    private boolean blend;
    private int blendSrcRgb;
    private int blendDstRgb;
    private int blendSrcAlpha;
    private int blendDstAlpha;
    private boolean depthTest;
    private boolean depthMask;
    private boolean cull;

    private GlStateGuard() {}

    public static GlStateGuard save() {
        GlStateGuard guard = new GlStateGuard();

        guard.program = glGetInteger(GL_CURRENT_PROGRAM);
        guard.vertexArray = glGetInteger(GL_VERTEX_ARRAY_BINDING);
        guard.arrayBuffer = glGetInteger(GL_ARRAY_BUFFER_BINDING);
        guard.drawFrameBuffer = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        guard.readFrameBuffer = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);

        guard.blend = glIsEnabled(GL_BLEND);
        guard.blendSrcRgb = glGetInteger(GL_BLEND_SRC_RGB);
        guard.blendDstRgb = glGetInteger(GL_BLEND_DST_RGB);
        guard.blendSrcAlpha = glGetInteger(GL_BLEND_SRC_ALPHA);
        guard.blendDstAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
        guard.depthTest = glIsEnabled(GL_DEPTH_TEST);
        guard.depthMask = glGetBoolean(GL_DEPTH_WRITEMASK);
        guard.cull = glIsEnabled(GL_CULL_FACE);

        guard.activeTexture = glGetInteger(GL_ACTIVE_TEXTURE);
        for (int i = 0; i < TEXTURE_UNITS.length; i++) {
            glActiveTexture(GL_TEXTURE0 + TEXTURE_UNITS[i]);
            guard.textures[i] = glGetInteger(GL_TEXTURE_BINDING_2D);
            guard.samplers[i] = glGetInteger(GL33.GL_SAMPLER_BINDING);
        }
        glActiveTexture(guard.activeTexture);

        return guard;
    }

    // Each GlStateManager call brings its cache to the saved value, possibly without calling GL.
    // The raw call that follows brings GL to the same value.
    public void restore() {
        glUseProgram(program);
        glBindVertexArray(vertexArray);
        BufferUploader.invalidate();
        glBindBuffer(GL_ARRAY_BUFFER, arrayBuffer);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, drawFrameBuffer);
        glBindFramebuffer(GL_READ_FRAMEBUFFER, readFrameBuffer);

        if (blend) {
            GlStateManager._enableBlend();
            glEnable(GL_BLEND);
        } else {
            GlStateManager._disableBlend();
            glDisable(GL_BLEND);
        }
        GlStateManager._blendFuncSeparate(blendSrcRgb, blendDstRgb, blendSrcAlpha, blendDstAlpha);
        glBlendFuncSeparate(blendSrcRgb, blendDstRgb, blendSrcAlpha, blendDstAlpha);

        if (depthTest) {
            GlStateManager._enableDepthTest();
            glEnable(GL_DEPTH_TEST);
        } else {
            GlStateManager._disableDepthTest();
            glDisable(GL_DEPTH_TEST);
        }
        GlStateManager._depthMask(depthMask);
        glDepthMask(depthMask);

        if (cull) {
            GlStateManager._enableCull();
            glEnable(GL_CULL_FACE);
        } else {
            GlStateManager._disableCull();
            glDisable(GL_CULL_FACE);
        }

        for (int i = 0; i < TEXTURE_UNITS.length; i++) {
            GlStateManager._activeTexture(GL_TEXTURE0 + TEXTURE_UNITS[i]);
            glActiveTexture(GL_TEXTURE0 + TEXTURE_UNITS[i]);
            GlStateManager._bindTexture(textures[i]);
            glBindTexture(GL_TEXTURE_2D, textures[i]);
            // vanilla doesn't use sampler objects, a sampler left bound would override texture parameters
            GL33.glBindSampler(TEXTURE_UNITS[i], samplers[i]);
        }
        GlStateManager._activeTexture(activeTexture);
        glActiveTexture(activeTexture);
    }
}
