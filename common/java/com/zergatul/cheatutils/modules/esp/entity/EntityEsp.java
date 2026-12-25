package com.zergatul.cheatutils.modules.esp.entity;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.zergatul.cheatutils.collections.FloatList;
import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.EntityEspConfig;
import com.zergatul.cheatutils.configs.modules.EntityEspEntry;
import com.zergatul.cheatutils.mixins.common.accessors.RenderSetupAccessor;
import com.zergatul.cheatutils.mixins.common.accessors.RenderTypeAccessor;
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
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.Nullable;

import java.util.*;

import static com.zergatul.cheatutils.render.GlHelper.getGlTexture;

public class EntityEsp implements Module {

    public static final EntityEsp INSTANCE = new EntityEsp();

    private final Minecraft mc = Minecraft.getInstance();
    private final SettingHandle<EntityEspConfig> settings = Settings.get(EntityEspConfig.class);
    private final Map<EntityEspEntry, List<EntityTypeVertexConsumerEntry>> outlineVertexConsumers = new IdentityHashMap<>();
    private final Map<EntityEspEntry, List<EntityTypeVertexConsumerEntry>> overlayVertexConsumers = new IdentityHashMap<>();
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

    public EntityRenderParameters getEntityRenderParameters(Entity entity) {
        if (mc.player == null || !EspGlobal.enabled || !enabled) {
            return EntityRenderParameters.EMPTY;
        }

        EntityEspEntry outlineConfig = null;
        EntityEspEntry overlayConfig = null;

        for (EntityEspEntry config : settings.get().entries()) {
            if (!config.enabled()) {
                continue;
            }

            if (!config.isValidEntity(entity)) {
                continue;
            }

            if (outlineConfig == null) {
                boolean drawOutline = config.useModOutline() &&
                        entity.distanceToSqr(mc.player) < config.getOutlineMaxDistanceSqr() &&
                        !isOutlineDisabledFromScript(config, entity);
                if (drawOutline) {
                    outlineConfig = config;
                }
            }

            if (overlayConfig == null) {
                boolean drawOverlay = config.drawOverlay() &&
                        entity.distanceToSqr(mc.player) < config.getOverlayMaxDistanceSqr() &&
                        !isOverlayDisabledFromScript(config, entity);
                if (drawOverlay) {
                    overlayConfig = config;
                }
            }
        }

        if (outlineConfig != null || overlayConfig != null) {
            return new EntityRenderParameters(outlineConfig, overlayConfig);
        } else {
            return EntityRenderParameters.EMPTY;
        }
    }

    public Optional<Identifier> getTextureFromRenderType(RenderType renderType) {
        RenderSetup setup = ((RenderTypeAccessor) renderType).getState_CU();
        Map<String, RenderSetup.TextureBinding> textures = ((RenderSetupAccessor) (Object) setup).getTextures_CU();
        RenderSetup.TextureBinding binding = textures.get("Sampler0");
        if (binding == null) {
            return Optional.empty();
        }

        return Optional.of(binding.location());
    }

    public boolean isGoodRenderTypeForOverlays(RenderType renderType) {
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

    public VertexConsumer getOutlineVertexConsumer(EntityEspEntry config, Identifier texture, boolean cull) {
        List<EntityTypeVertexConsumerEntry> entries = outlineVertexConsumers.computeIfAbsent(config, c -> new ArrayList<>());
        for (EntityTypeVertexConsumerEntry entry : entries) {
            if (entry.texture.equals(texture) && entry.cull == cull) {
                return entry.consumer;
            }
        }

        BufferVertexConsumer consumer = new BufferVertexConsumer();
        entries.add(new EntityTypeVertexConsumerEntry(texture, cull, consumer));
        return consumer;
    }

    public VertexConsumer getOverlayVertexConsumer(EntityEspEntry config, Identifier texture, boolean cull) {
        List<EntityTypeVertexConsumerEntry> entries = overlayVertexConsumers.computeIfAbsent(config, c -> new ArrayList<>());
        for (EntityTypeVertexConsumerEntry entry : entries) {
            if (entry.texture.equals(texture) && entry.cull == cull) {
                return entry.consumer;
            }
        }

        BufferVertexConsumer consumer = new BufferVertexConsumer();
        entries.add(new EntityTypeVertexConsumerEntry(texture, cull, consumer));
        return consumer;
    }

    public boolean shouldEntityHaveOutline(Entity entity) {
        return findMinecraftOutlineEntry(entity) != null;
    }

    public Integer getOutlineColor(Entity entity) {
        EntityEspEntry config = findMinecraftOutlineEntry(entity);
        return config != null ? config.outlineColor().getRGB() : null;
    }

    private @Nullable EntityEspEntry findMinecraftOutlineEntry(Entity entity) {
        if (!enabled || !EspGlobal.enabled) {
            return null;
        }
        if (mc.player == null) {
            return null;
        }
        for (EntityEspEntry config : settings.get().entries()) {
            if (config.useMinecraftOutline() && config.isValidEntity(entity) && entity.distanceToSqr(mc.player) < config.getOutlineMaxDistanceSqr()) {
                return !isOutlineDisabledFromScript(config, entity) ? config : null;
            }
        }
        return null;
    }

    private void render(RenderWorldLastEvent event) {
        assert mc.level != null && mc.player != null;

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
        for (EntityEspEntry config : overlayVertexConsumers.keySet()) {
            renderer.begin();

            List<EntityTypeVertexConsumerEntry> entries = overlayVertexConsumers.get(config);
            for (EntityTypeVertexConsumerEntry entry: entries) {
                FloatList list = entry.consumer.list;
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
                renderer.renderBuffer(event.getMvp(), getGlTexture(texture.getTexture()).glId(), entry.cull);
            }

            renderer.end(
                    config.overlayColor().getRed() / 255f,
                    config.overlayColor().getGreen() / 255f,
                    config.overlayColor().getBlue() / 255f,
                    config.overlayColor().getAlpha() / 255f);
        }

        overlayVertexConsumers.clear();
    }

    private void drawOutlines(RenderWorldLastEvent event) {
        EntityOutlineRenderer renderer = RenderUtilities.INSTANCE.getEntityOutlineRenderer();
        for (EntityEspEntry config : outlineVertexConsumers.keySet()) {
            renderer.begin();

            for (EntityTypeVertexConsumerEntry entry : outlineVertexConsumers.get(config)) {
                FloatList list = entry.consumer.list;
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
                renderer.renderBuffer(event.getMvp(), getGlTexture(texture.getTexture()).glId(), entry.cull);
            }

            renderer.end(
                    config.outlineColor().getRed() / 255f,
                    config.outlineColor().getGreen() / 255f,
                    config.outlineColor().getBlue() / 255f,
                    config.outlineColor().getAlpha() / 255f);
        }

        outlineVertexConsumers.clear();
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

    private static class BufferVertexConsumer implements VertexConsumer {

        private final FloatList list;

        public BufferVertexConsumer() {
            this.list = new FloatList();
        }

        @Override
        public @NotNull VertexConsumer addVertex(float x, float y, float z) {
            list.add(x);
            list.add(y);
            list.add(z);
            return this;
        }

        @Override
        public @NotNull VertexConsumer setColor(int i) {
            return this;
        }

        @Override
        public @NotNull VertexConsumer setColor(int i, int j, int k, int l) {
            return this;
        }

        @Override
        public @NotNull VertexConsumer setUv(float u, float v) {
            list.add(u);
            list.add(v);
            return this;
        }

        @Override
        public @NotNull VertexConsumer setUv1(int i, int j) {
            return this;
        }

        @Override
        public @NotNull VertexConsumer setUv2(int i, int j) {
            return this;
        }

        @Override
        public @NotNull VertexConsumer setNormal(float f, float g, float h) {
            return this;
        }

        @Override
        public @NotNull VertexConsumer setLineWidth(float f) {
            return this;
        }
    }

    public record EntityRenderParameters(EntityEspEntry outlineConfig, EntityEspEntry overlayConfig) {
        public static final EntityRenderParameters EMPTY = new EntityRenderParameters(null, null);
    }

    public record EntityTypeVertexConsumerEntry(Identifier texture, boolean cull, BufferVertexConsumer consumer) {}
}