package com.zergatul.cheatutils.render.gl;

import com.mojang.blaze3d.vertex.BufferUploader;
import org.lwjgl.opengl.GL30;

// 1.21.1 and older. BufferUploader doesn't bind its vertex array again if it was the last one it used,
// so it has to know when we bind something else. Vanilla VertexBuffer does the same.
public class VertexArrayObject {

    private int id;

    public VertexArrayObject() {
        id = GL30.glGenVertexArrays();
    }

    public void bind() {
        BufferUploader.invalidate();
        GL30.glBindVertexArray(id);
    }

    public void unbind() {
        BufferUploader.invalidate();
        GL30.glBindVertexArray(0);
    }

    public void delete() {
        if (id != 0) {
            GL30.glDeleteVertexArrays(id);
            id = 0;
        }
    }
}