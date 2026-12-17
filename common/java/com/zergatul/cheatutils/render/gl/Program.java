package com.zergatul.cheatutils.render.gl;

import com.mojang.blaze3d.systems.RenderSystem;
import com.zergatul.cheatutils.mixins.common.accessors.GlCommandEncoderAccessor;
import org.lwjgl.opengl.GL30;

import static com.zergatul.cheatutils.render.GlHelper.getGlDevice;

public abstract class Program {

    public final AbstractVertexData buffer;

    protected int id;
    protected int unit;

    protected Program(String name, AbstractVertexData buffer) {
        Shader vertexShader = new Shader(name + ".vert", Shader.Type.VERTEX);
        Shader fragmentShader = new Shader(name + ".frag", Shader.Type.FRAGMENT);

        id = GL30.glCreateProgram();
        GL30.glAttachShader(id, vertexShader.getId());
        GL30.glAttachShader(id, fragmentShader.getId());
        bindAttributes();
        GL30.glLinkProgram(id);

        int status = GL30.glGetProgrami(id, GL30.GL_LINK_STATUS);
        if (status == GL30.GL_FALSE) {
            String log = GL30.glGetProgramInfoLog(id);
            GL30.glDeleteProgram(id);
            throw new IllegalStateException("Cannot link program:\n" + log);
        }

        vertexShader.delete();
        fragmentShader.delete();

        this.unit = Math.min(7, GL30.glGetInteger(GL30.GL_MAX_TEXTURE_IMAGE_UNITS));

        this.buffer = buffer;
    }

    protected abstract void bindAttributes();

    protected void use() {
        GL30.glUseProgram(id);

        // vanilla calls glUseProgram only when the next pipeline's program differs from the last one it bound
        ((GlCommandEncoderAccessor) getGlDevice(RenderSystem.getDevice()).createCommandEncoder()).setLastProgram_CU(null);
    }

    public void delete() {
        if (id != 0) {
            GL30.glDeleteProgram(id);
            id = 0;
        }
        buffer.delete();
    }
}