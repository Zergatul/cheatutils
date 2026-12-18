package com.zergatul.cheatutils.modules.esp.entity;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.zergatul.cheatutils.collections.FloatList;
import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.compatibility.WrappedRenderType;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.EntityEspConfig;
import com.zergatul.cheatutils.configs.modules.EntityEspEntry;
import com.zergatul.cheatutils.mixins.common.accessors.BooleanStateShardAccessor;
import com.zergatul.cheatutils.mixins.common.accessors.CompositeRenderTypeAccessor;
import com.zergatul.cheatutils.mixins.common.accessors.CompositeStateAccessor;
import com.zergatul.cheatutils.mixins.common.accessors.TextureStateShardAccessor;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.modules.esp.EspGlobal;
import com.zergatul.cheatutils.modules.esp.entity.web.*;
import com.zergatul.cheatutils.modules.utilities.RenderUtilities;
import com.zergatul.cheatutils.render.*;
import com.zergatul.cheatutils.common.events.RenderWorldLastEvent;
import com.zergatul.cheatutils.utils.ColorUtils;
import com.zergatul.cheatutils.web.WebApiRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

public class EntityEsp implements Module {

    public static final EntityEsp INSTANCE = new EntityEsp();

    private final Minecraft mc = Minecraft.getInstance();
    private final SettingHandle<EntityEspConfig> settings = Settings.get(EntityEspConfig.class);
    private final Map<EntityEspEntry, List<BufferedVerticesEntry>> overlayBufferedVertices = new IdentityHashMap<>();
    private final Map<EntityEspEntry, List<BufferedVerticesEntry>> outlineBufferedVertices = new IdentityHashMap<>();
    private final EntityEspScriptRuntime scriptRuntime;
    private boolean enabled = true;

    private EntityEsp() {
        Events.BeforeRenderWorld.add(this::onBeforeRender);
        Events.AfterRenderWorld.add(this::render);

        WebApiRegistry.INSTANCE.register(new ConfigWebApi());
        WebApiRegistry.INSTANCE.register(new ConfigMoveWebApi());
        WebApiRegistry.INSTANCE.register(new EntityInfoWebApi());
        WebApiRegistry.INSTANCE.register(new CodeWebApi());

        this.scriptRuntime = EntityEspScriptRuntime.INSTANCE;
    }

    public SettingHandle<EntityEspConfig> getSettings() {
        return settings;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void toggle() {
        enabled = !enabled;
    }

    private void onBeforeRender() {
        scriptRuntime.clearScriptResults();
    }

    public MultiBufferSource onRenderEntityModifyBufferSource(Entity entity, MultiBufferSource bufferSource) {
        if (mc.player != null && EspGlobal.enabled) {
            for (EntityEspEntry config : settings.get().entries()) {
                if (!config.enabled()) {
                    continue;
                }

                if (!config.isValidEntity(entity)) {
                    continue;
                }

                boolean drawOverlay =
                        config.drawOverlay() &&
                        entity.distanceToSqr(mc.player) < config.getOverlayMaxDistanceSqr() &&
                        !isOverlayDisabledFromScript(config, entity);
                boolean drawOutline =
                        config.useModOutline() &&
                        entity.distanceToSqr(mc.player) < config.getOutlineMaxDistanceSqr() &&
                        !isOutlineDisabledFromScript(config, entity);
                if (drawOverlay || drawOutline) {
                    // TODO: cache wrappers? each entity = new wrapper!
                    return new EntityEsp.MultiBufferSourceWrapper(config, bufferSource, drawOverlay, drawOutline);
                }
            }
        }

        return bufferSource;
    }

    public boolean shouldEntityHaveOutline(Entity entity) {
        if (!enabled || !EspGlobal.enabled) {
            return false;
        }
        if (mc.player == null) {
            return false;
        }
        for (EntityEspEntry config : settings.get().entries()) {
            if (config.useMinecraftOutline() && config.isValidEntity(entity) && entity.distanceToSqr(mc.player) < config.getOutlineMaxDistanceSqr()) {
                return !isOutlineDisabledFromScript(config, entity);
            }
        }
        return false;
    }

    public Integer getOutlineColor(Entity entity) {
        if (!EspGlobal.enabled) {
            return null;
        }
        for (EntityEspEntry config : settings.get().entries()) {
            if (config.useMinecraftOutline() && config.isValidEntity(entity)) {
                return config.outlineColor().getRGB();
            }
        }
        return null;
    }

    private void render(RenderWorldLastEvent event) {
        assert mc.player != null;

        if (!enabled || !EspGlobal.enabled) {
            return;
        }

        float partialTicks = event.getTickDelta();

        Vec3 playerPos = event.getPlayerPos();
        double playerX = playerPos.x;
        double playerY = playerPos.y;
        double playerZ = playerPos.z;

        Vec3 tracerCenter = event.getTracerCenter();
        double tracerX = tracerCenter.x;
        double tracerY = tracerCenter.y;
        double tracerZ = tracerCenter.z;

        MainFrameBuffer.bind();

        LineRenderer lineRenderer = RenderUtilities.INSTANCE.getLineRenderer();
        ThickLineRenderer thickLineRenderer = RenderUtilities.INSTANCE.getThickLineRenderer();

        lineRenderer.begin(event, false);
        thickLineRenderer.begin(event, false);

        ImmutableList<EntityEspEntry> list = settings.get().entries();
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof LocalPlayer) {
                continue;
            }

            if (entity.isRemoved()) {
                continue;
            }

            double dx = entity.getX() - playerX;
            double dy = entity.getY() - playerY;
            double dz = entity.getZ() - playerZ;
            double distanceSqr = dx * dx + dy * dy + dz * dz;

            EntityEspEntry bbConfig = list.stream().filter(c ->
                    c.enabled() &&
                    c.drawBoundingBox() &&
                    c.isValidEntity(entity) &&
                    distanceSqr < c.getBoundingBoxMaxDistanceSqr()).findFirst().orElse(null);

            if (bbConfig != null && !isCollisionBoxDisabledFromScript(bbConfig, entity)) {
                Vec3 pos = entity.getPosition(partialTicks);
                AABB box = entity.getDimensions(entity.getPose()).makeBoundingBox(pos);

                float r = bbConfig.boundingBoxColor().getRed() / 255f;
                float g = bbConfig.boundingBoxColor().getGreen() / 255f;
                float b = bbConfig.boundingBoxColor().getBlue() / 255f;
                float a = bbConfig.boundingBoxColor().getAlpha() / 255f;

                final float lineWidth = (float) bbConfig.boundingBoxWidth();
                if (lineWidth == 1) {
                    lineRenderer.cuboid(
                            box.minX, box.minY, box.minZ,
                            box.maxX, box.maxY, box.maxZ,
                            r, g, b, a);
                } else {
                    thickLineRenderer.setWidth(lineWidth);
                    thickLineRenderer.cuboid(
                            box.minX, box.minY, box.minZ,
                            box.maxX, box.maxY, box.maxZ,
                            r, g, b, a);
                }
            }

            EntityEspEntry tracerConfig = list.stream().filter(c ->
                    c.enabled() &&
                    c.drawTracers() &&
                    c.type().isInstance(entity) &&
                    distanceSqr < c.getTracerMaxDistanceSqr()).findFirst().orElse(null);

            if (tracerConfig != null && !isTracerDisabledFromScript(tracerConfig, entity)) {
                Integer colorOverrideBoxed = scriptRuntime.getTracerColorOverride(tracerConfig, entity);
                float r, g, b, a;
                if (colorOverrideBoxed == null) {
                    r = tracerConfig.tracerColor().getRed() / 255f;
                    g = tracerConfig.tracerColor().getGreen() / 255f;
                    b = tracerConfig.tracerColor().getBlue() / 255f;
                    a = tracerConfig.tracerColor().getAlpha() / 255f;
                } else {
                    int color = colorOverrideBoxed;
                    r = ColorUtils.r(color);
                    g = ColorUtils.g(color);
                    b = ColorUtils.b(color);
                    a = ColorUtils.a(color);
                }

                Vec3 pos = entity.getPosition(event.getTickDelta());
                final float lineWidth = (float) tracerConfig.tracerWidth();
                if (lineWidth == 1) {
                    lineRenderer.line(tracerX, tracerY, tracerZ, pos.x, pos.y, pos.z, r, g, b, a);
                } else {
                    thickLineRenderer.setWidth(lineWidth);
                    thickLineRenderer.line(tracerX, tracerY, tracerZ, pos.x, pos.y, pos.z, r, g, b, a);
                }
            }
        }

        lineRenderer.end();
        thickLineRenderer.end();

        drawOverlays(event);
        drawOutlines(event);
    }

    private void drawOverlays(RenderWorldLastEvent event) {
        EntityOverlayRenderer renderer = RenderUtilities.INSTANCE.getEntityOverlayRenderer();
        for (EntityEspEntry config : overlayBufferedVertices.keySet()) {
            renderer.begin();

            List<BufferedVerticesEntry> entries = overlayBufferedVertices.get(config);
            for (BufferedVerticesEntry entry: entries) {
                FloatList list = entry.list;
                if (list.size() == 0) {
                    continue;
                }

                int size = list.size();
                if (size % 20 != 0) {
                    continue; // invalid buffer, silently skip
                }

                int i = 0;
                while (i < size) {
                    float x1 = list.get(i++);
                    float y1 = list.get(i++);
                    float z1 = list.get(i++);
                    float u1 = list.get(i++);
                    float v1 = list.get(i++);
                    float x2 = list.get(i++);
                    float y2 = list.get(i++);
                    float z2 = list.get(i++);
                    float u2 = list.get(i++);
                    float v2 = list.get(i++);
                    float x3 = list.get(i++);
                    float y3 = list.get(i++);
                    float z3 = list.get(i++);
                    float u3 = list.get(i++);
                    float v3 = list.get(i++);
                    float x4 = list.get(i++);
                    float y4 = list.get(i++);
                    float z4 = list.get(i++);
                    float u4 = list.get(i++);
                    float v4 = list.get(i++);
                    renderer.quad(
                            x1, y1, z1, u1, v1,
                            x2, y2, z2, u2, v2,
                            x3, y3, z3, u3, v3,
                            x4, y4, z4, u4, v4);
                }

                AbstractTexture texture = mc.getTextureManager().getTexture(entry.texture);
                renderer.renderBuffer(event.getMvp(), texture.getId(), entry.cull);
            }

            renderer.end(
                    config.overlayColor().getRed() / 255f,
                    config.overlayColor().getGreen() / 255f,
                    config.overlayColor().getBlue() / 255f,
                    config.overlayColor().getAlpha() / 255f);
        }

        overlayBufferedVertices.clear();
    }

    private void drawOutlines(RenderWorldLastEvent event) {
        EntityOutlineRenderer renderer = RenderUtilities.INSTANCE.getEntityOutlineRenderer();
        for (EntityEspEntry config : outlineBufferedVertices.keySet()) {
            renderer.begin();

            for (BufferedVerticesEntry entry : outlineBufferedVertices.get(config)) {
                FloatList list = entry.list;
                if (list.size() == 0) {
                    continue;
                }

                int size = list.size();
                int i = 0;
                while (i < size) {
                    float x1 = list.get(i++);
                    float y1 = list.get(i++);
                    float z1 = list.get(i++);
                    float u1 = list.get(i++);
                    float v1 = list.get(i++);
                    float x2 = list.get(i++);
                    float y2 = list.get(i++);
                    float z2 = list.get(i++);
                    float u2 = list.get(i++);
                    float v2 = list.get(i++);
                    float x3 = list.get(i++);
                    float y3 = list.get(i++);
                    float z3 = list.get(i++);
                    float u3 = list.get(i++);
                    float v3 = list.get(i++);
                    float x4 = list.get(i++);
                    float y4 = list.get(i++);
                    float z4 = list.get(i++);
                    float u4 = list.get(i++);
                    float v4 = list.get(i++);
                    renderer.quad(
                            x1, y1, z1, u1, v1,
                            x2, y2, z2, u2, v2,
                            x3, y3, z3, u3, v3,
                            x4, y4, z4, u4, v4);
                }

                AbstractTexture texture = mc.getTextureManager().getTexture(entry.texture);
                renderer.renderBuffer(event.getMvp(), texture.getId(), entry.cull);
            }

            renderer.end(
                    config.outlineColor().getRed() / 255f,
                    config.outlineColor().getGreen() / 255f,
                    config.outlineColor().getBlue() / 255f,
                    config.outlineColor().getAlpha() / 255f);
        }

        outlineBufferedVertices.clear();
    }

    private boolean isCollisionBoxDisabledFromScript(EntityEspEntry config, Entity entity) {
        return scriptRuntime.getBooleanFromScript(config, entity, result -> result.collisionBoxDisabled);
    }

    private boolean isTracerDisabledFromScript(EntityEspEntry config, Entity entity) {
        return scriptRuntime.getBooleanFromScript(config, entity, result -> result.tracerDisabled);
    }

    private boolean isOverlayDisabledFromScript(EntityEspEntry config, Entity entity) {
        return scriptRuntime.getBooleanFromScript(config, entity, result -> result.overlayDisabled);
    }

    private boolean isOutlineDisabledFromScript(EntityEspEntry config, Entity entity) {
        return scriptRuntime.getBooleanFromScript(config, entity, result -> result.outlineDisabled);
    }

    public static class MultiBufferSourceWrapper implements MultiBufferSource {

        private final EntityEspEntry config;
        private final MultiBufferSource source;
        private final boolean overlay;
        private final boolean outline;

        public MultiBufferSourceWrapper(EntityEspEntry config, MultiBufferSource source, boolean overlay, boolean outline) {
            this.config = config;
            this.source = source;
            this.overlay = overlay;
            this.outline = outline;
        }

        @Override
        public VertexConsumer getBuffer(RenderType renderType) {
            if (isGoodRenderType(renderType)) {
                // for Iris compatibility
                if (renderType instanceof WrappedRenderType wrapped) {
                    renderType = wrapped.unwrap();
                }
                if (renderType instanceof CompositeRenderTypeAccessor accessor) {
                    RenderType.CompositeState state = accessor.getState_CU();
                    RenderStateShard.EmptyTextureStateShard shard = ((CompositeStateAccessor) (Object) state).getTextureState_CU();
                    if (shard instanceof RenderStateShard.TextureStateShard textureStateShard) {
                        Optional<ResourceLocation> texture = ((TextureStateShardAccessor) textureStateShard).getTexture_CU();
                        if (texture.isPresent()) {
                            boolean cull = ((BooleanStateShardAccessor) ((CompositeStateAccessor) (Object) state).getCullState_CU()).isEnabled_CU();
                            VertexConsumer inner = source.getBuffer(renderType);
                            if (inner instanceof VertexConsumerWrapper) {
                                return inner;
                            } else {
                                return new VertexConsumerWrapper(config, texture.get(), cull, source.getBuffer(renderType), overlay, outline);
                            }
                        }
                    }
                }
            }

            return source.getBuffer(renderType);
        }

        private static boolean isGoodRenderType(RenderType renderType) {
            if (renderType.outline().isEmpty()) {
                return false;
            }
            if (renderType.mode() != VertexFormat.Mode.QUADS) {
                return false;
            }
            if (renderType.format().getElements().stream().noneMatch(e -> e.usage() == VertexFormatElement.Usage.POSITION)) {
                return false;
            }
            if (renderType.format().getElements().stream().noneMatch(e -> e.usage() == VertexFormatElement.Usage.UV)) {
                return false;
            }
            return true;
        }
    }

    public static class VertexConsumerWrapper implements VertexConsumer {

        private final VertexConsumer consumer;
        private FloatList overlayList;
        private FloatList outlineList;

        public VertexConsumerWrapper(
                EntityEspEntry config,
                ResourceLocation texture,
                boolean cull,
                VertexConsumer consumer,
                boolean overlay,
                boolean outline
        ) {
            this.consumer = consumer;

            if (overlay) {
                List<BufferedVerticesEntry> entries = EntityEsp.INSTANCE.overlayBufferedVertices.computeIfAbsent(config, c -> new ArrayList<>());
                for (BufferedVerticesEntry entry : entries) {
                    if (entry.texture.equals(texture) && entry.cull == cull) {
                        overlayList = entry.list;
                        break;
                    }
                }

                if (overlayList == null) {
                    BufferedVerticesEntry entry = new BufferedVerticesEntry(texture, cull, new FloatList());
                    entries.add(entry);
                    overlayList = entry.list;
                }
            }

            if (outline) {
                List<BufferedVerticesEntry> entries = EntityEsp.INSTANCE.outlineBufferedVertices.computeIfAbsent(config, c -> new ArrayList<>());
                for (BufferedVerticesEntry entry : entries) {
                    if (entry.texture.equals(texture) && entry.cull == cull) {
                        outlineList = entry.list;
                        break;
                    }
                }

                if (outlineList == null) {
                    BufferedVerticesEntry entry = new BufferedVerticesEntry(texture, cull, new FloatList());
                    entries.add(entry);
                    outlineList = entry.list;
                }
            }
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if (overlayList != null) {
                overlayList.add(x);
                overlayList.add(y);
                overlayList.add(z);
            }
            if (outlineList != null) {
                outlineList.add(x);
                outlineList.add(y);
                outlineList.add(z);
            }
            consumer.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            consumer.setColor(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer setUv(float x, float y) {
            if (overlayList != null) {
                overlayList.add(x);
                overlayList.add(y);
            }
            if (outlineList != null) {
                outlineList.add(x);
                outlineList.add(y);
            }
            consumer.setUv(x, y);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int x, int y) {
            consumer.setUv1(x, y);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int x, int y) {
            consumer.setUv2(x, y);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            consumer.setNormal(x, y, z);
            return this;
        }
    }

    private record BufferedVerticesEntry(ResourceLocation texture, boolean cull, FloatList list) {}
}