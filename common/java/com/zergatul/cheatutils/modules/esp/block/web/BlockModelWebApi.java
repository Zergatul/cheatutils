package com.zergatul.cheatutils.modules.esp.block.web;


import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.zergatul.cheatutils.common.RegistryExtensions;
import com.zergatul.cheatutils.modules.esp.entity.EntityEsp;
import com.zergatul.cheatutils.utils.JavaRandom;
import com.zergatul.cheatutils.wrappers.BakedModelWrapper;
import net.minecraft.client.Minecraft;
import com.zergatul.cheatutils.web.ApiException;
import com.zergatul.cheatutils.web.HttpResponseCodes;
import com.zergatul.cheatutils.web.WebApiBase;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;

import java.util.*;
import java.util.concurrent.ExecutionException;

public class BlockModelWebApi extends WebApiBase {

    private final Minecraft mc = Minecraft.getInstance();
    private final JavaRandom random = new JavaRandom(0);

    @Override
    public String getRoute() {
        return "block-model";
    }

    @Override
    public String get(String id) throws ExecutionException, InterruptedException {
        Block block = RegistryExtensions.safeParseNoDefault(BuiltInRegistries.BLOCK, id);
        if (block == null) {
            throw new ApiException("Cannot find block by id.", HttpResponseCodes.NOT_FOUND);
        }

        // item models are shared with the renderer, and extracting quads from them changes their state
        List<Quad> quads = mc.submit(() -> getQuads(block)).get();
        return gson.toJson(quads);
    }

    private List<Quad> getQuads(Block block) {
        List<Quad> quads = getFromBlockModel(block);
        if (quads.isEmpty()) {
            quads = getFromItemRenderer(block);
        }

        return quads;
    }

    private List<Quad> getFromBlockModel(Block block) {
        List<Quad> result = new ArrayList<>();

        BlockState state = block.defaultBlockState();
        BakedModel model = mc.getBlockRenderer().getBlockModel(state);
        for (Direction direction : Direction.values()) {
            List<BakedQuad> quads = BakedModelWrapper.getQuads(model, state, direction, random);
            for (BakedQuad quad : quads) {
                result.add(new Quad(quad, state));
            }
        }

        List<BakedQuad> quads = BakedModelWrapper.getQuads(model, state, null, random);
        for (BakedQuad quad : quads) {
            result.add(new Quad(quad, state));
        }

        return result;
    }

    private List<Quad> getFromItemRenderer(Block block) {
        List<Quad> result = new ArrayList<>();

        PoseStack poseStack = new PoseStack();
        ItemStack stack = new ItemStack(block);
        MemoryMultiBufferSource bufferSources = new MemoryMultiBufferSource();
        mc.getItemRenderer().renderStatic(
                stack,
                ItemDisplayContext.GROUND,
                0, OverlayTexture.NO_OVERLAY,
                poseStack,
                bufferSources,
                null,
                0);

        for (RenderType renderType : bufferSources.buffers.keySet()) {
            if (renderType.mode() != VertexFormat.Mode.QUADS) {
                continue;
            }

            ResourceLocation texture = EntityEsp.INSTANCE.getTextureFromRenderType(renderType).orElse(null);
            if (texture == null) {
                continue;
            }

            MemoryVertexConsumer consumer = bufferSources.buffers.get(renderType);
            int i = 0;
            while (i <= consumer.vertices.size() - 4) {
                result.add(new Quad(
                        texture.toString(),
                        consumer.vertices.get(i++),
                        consumer.vertices.get(i++),
                        consumer.vertices.get(i++),
                        consumer.vertices.get(i++)));
            }
        }

        fitIntoBlock(result);
        return result;
    }

    // display transform of items has different scale and offset for different blocks
    // fit into [-0.5 .. +0.5] cube, like normal block model
    private static void fitIntoBlock(List<Quad> quads) {
        Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);
        for (Quad quad : quads) {
            for (Vertex vertex : quad.vertices) {
                min.min(new Vector3f(vertex.x, vertex.y, vertex.z));
                max.max(new Vector3f(vertex.x, vertex.y, vertex.z));
            }
        }

        Vector3f center = min.add(max, new Vector3f()).mul(0.5f);
        Vector3f size = max.sub(min, new Vector3f());
        float scale = 1 / size.get(size.maxComponent());
        for (Quad quad : quads) {
            for (Vertex vertex : quad.vertices) {
                vertex.x = (vertex.x - center.x) * scale;
                vertex.y = (vertex.y - center.y) * scale;
                vertex.z = (vertex.z - center.z) * scale;
            }
        }
    }

    private static class MemoryMultiBufferSource implements MultiBufferSource {

        public Map<RenderType, MemoryVertexConsumer> buffers = new HashMap<>();

        @Override
        public VertexConsumer getBuffer(RenderType renderType) {
            if (buffers.containsKey(renderType)) {
                return buffers.get(renderType);
            } else {
                MemoryVertexConsumer consumer = new MemoryVertexConsumer();
                buffers.put(renderType, consumer);
                return consumer;
            }
        }
    }

    public static class MemoryVertexConsumer implements VertexConsumer {

        private Vertex current;
        public List<Vertex> vertices = new ArrayList<>();

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            current = new Vertex();
            current.x = (float) x;
            current.y = (float) y;
            current.z = (float) z;
            vertices.add(current);
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            current.r = r;
            current.g = g;
            current.b = b;
            current.a = a;
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            current.u = u;
            current.v = v;
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int x, int y) {
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return this;
        }

        @Override
        public void endVertex() {}

        @Override
        public void defaultColor(int r, int g, int b, int a) {}

        @Override
        public void unsetDefaultColor() {}
    }

    public static class Quad {

        public final String location;
        public final Vertex[] vertices;

        public Quad(BakedQuad quad, BlockState state) {
            this.location = quad.getSprite().atlasLocation().toString();

            int[] values = quad.getVertices();
            this.vertices = new Vertex[4];
            for (int i = 0; i < 4; i++) {
                int offset = i * 8;
                this.vertices[i] = new Vertex();
                this.vertices[i].x = Float.intBitsToFloat(values[offset]) - 0.5f;
                this.vertices[i].y = Float.intBitsToFloat(values[offset + 1]) - 0.5f;
                this.vertices[i].z = Float.intBitsToFloat(values[offset + 2]) - 0.5f;

                if (quad.isTinted()) {
                    int color = Minecraft.getInstance().getBlockColors().getColor(state, null, null, quad.getTintIndex());
                    this.vertices[i].r = (color >> 16) & 0xFF;
                    this.vertices[i].g = (color >> 8) & 0xFF;
                    this.vertices[i].b = color & 0xFF;
                    this.vertices[i].a = 255;
                } else {
                    // vertex data uses ABGR
                    int color = values[offset + 3];
                    this.vertices[i].r = color & 0xFF;
                    this.vertices[i].g = (color >> 8) & 0xFF;
                    this.vertices[i].b = (color >> 16) & 0xFF;
                    this.vertices[i].a = (color >> 24) & 0xFF;
                }

                this.vertices[i].u = Float.intBitsToFloat(values[offset + 4]);
                this.vertices[i].v = Float.intBitsToFloat(values[offset + 5]);
            }
        }

        public Quad(String location, Vertex v1, Vertex v2, Vertex v3, Vertex v4) {
            this.location = location;
            this.vertices = new Vertex[] { v1, v2, v3, v4 };
        }
    }

    public static class Vertex {
        public float x;
        public float y;
        public float z;
        public int r;
        public int g;
        public int b;
        public int a;
        public float u;
        public float v;
    }
}