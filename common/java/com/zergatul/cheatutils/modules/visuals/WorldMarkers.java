package com.zergatul.cheatutils.modules.visuals;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.concurrent.ClientTickEndExecutor;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.SettingNotificationReason;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.WorldMarkerEntry;
import com.zergatul.cheatutils.configs.modules.WorldMarkersConfig;
import com.zergatul.cheatutils.font.*;
import com.zergatul.cheatutils.modules.esp.EspGlobal;
import com.zergatul.cheatutils.ui.*;
import com.zergatul.cheatutils.utils.ColorUtils;
import com.zergatul.cheatutils.common.events.RenderGuiEvent;
import net.minecraft.client.Camera;
import com.zergatul.cheatutils.web.WebApiBase;
import com.zergatul.cheatutils.web.WebApiRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

public class WorldMarkers implements FontBackendHolder {

    public static final WorldMarkers INSTANCE = new WorldMarkers();

    private final SettingHandle<WorldMarkersConfig> settings = Settings.get(WorldMarkersConfig.class);
    private final Minecraft mc = Minecraft.getInstance();

    private boolean fontChanged;
    private CompletableFuture<FontBackend> fontBackendFuture;
    private FontRenderer fontRenderer;

    private WorldMarkers() {
        Events.PreRenderGui.add(this::onPreRenderGui);
        settings.observe(this::onConfigChanged);

        WebApiRegistry.INSTANCE.register("world-markers", settings, WorldMarkersConfig.class);
        WebApiRegistry.INSTANCE.register(new DimensionWebApi());
        WebApiRegistry.INSTANCE.register(new CoordinatesWebApi());

        FontBackendHolders.add(this);
    }

    public SettingHandle<WorldMarkersConfig> getSettings() {
        return settings;
    }

    @Override
    public boolean uses(FontBackend backend) {
        return fontRenderer != null && fontRenderer.uses(backend);
    }

    private void onConfigChanged(SettingNotificationReason reason, WorldMarkersConfig prev, WorldMarkersConfig curr) {
        ClientTickEndExecutor.INSTANCE.execute(() -> {
            switch (reason) {
                case INITIAL -> {
                    fontChanged = true;
                }
                case PROFILE_LOAD, UPDATE -> {
                    if (!prev.font().equals(curr.font())) {
                        fontChanged = true;
                    }
                }
            }
        });
    }

    private void onPreRenderGui(RenderGuiEvent event) {
        if (!EspGlobal.enabled) {
            return;
        }

        WorldMarkersConfig config = settings.get();
        if (!config.enabled()) {
            return;
        }

        if (fontChanged) {
            fontBackendFuture = FontLibrary.INSTANCE.createBackend(config.font().asFontParameters());
            // fontRenderer = null; // more smooth transition, but shows prev font for few frames?
            fontChanged = false;
        }

        if (fontBackendFuture != null) {
            if (fontBackendFuture.isDone()) {
                fontRenderer = fontBackendFuture.join().createFontRenderer(config.font().asFontRenderDetails());
                fontBackendFuture = null;
            }
        }

        if (mc.level == null) {
            return;
        }

        if (fontRenderer == null) {
            return;
        }

        /*GlStateTracker.save(GlStateTracker.PROGRAM | GlStateTracker.TEXTURE);
        MainFrameBuffer.enter();*/

        Camera camera = event.getCamera();
        Vec3 view = camera.getPosition();

        int scale = (int) mc.getWindow().getGuiScale(); // currently it is always integer
        int scrWidth = mc.getWindow().getWidth();
        int scrHeight = mc.getWindow().getHeight();
        int halfScrWidth = scrWidth / 2;
        int halfScrHeight = scrHeight / 2;

        Matrix4f matrix = new Matrix4f();
        matrix.ortho(-halfScrWidth, scrWidth - halfScrWidth, scrHeight - halfScrHeight, -halfScrHeight, -1, 1);

        RenderingContext context = new RenderingContext(event.graphics(), matrix, halfScrWidth, halfScrHeight, 0);

        String dimension = mc.level.dimension().location().toString();
        for (WorldMarkerEntry entry : config.entries()) {
            if (!entry.enabled()) {
                continue;
            }
            if (!dimension.equals(entry.dimension())) {
                continue;
            }

            double x = entry.x() - view.x;
            double y = entry.y() - view.y;
            double z = entry.z() - view.z;
            if (x * x + y * y + z * z < entry.minDistance() * entry.minDistance()) {
                continue;
            }

            Vector4f v1 = event.getWorldPoseMatrix().transform(new Vector4f((float)x, (float)y, (float)z, 1));
            Vector4f v2 = event.getWorldProjectionMatrix().transform(v1);
            if (v2.z <= 0) {
                continue; // behind
            }

            int xc = Math.round(v2.x / v2.w * halfScrWidth);
            int yc = Math.round(-v2.y / v2.w * halfScrHeight);

            int color = entry.color().getRGB();
            int inverse = ColorUtils.inverse(color);

            StylizedText text = StylizedText.of(entry.name(), entry.color().getRGB());
            FlexColumnElement flex = new FlexColumnElement();
            flex.append(
                    new DivisionElement()
                            .setBackgroundColor(inverse & 0x40FFFFFF)
                            .setBorderWidth(config.borderWidth())
                            .setBorderColor(entry.color().getRGB())
                            .setMargin(context.getScale())
                            .setContent(
                                    new TextElement(fontRenderer, text)
                                            .setCompactHeight(true)));
            flex.append(
                    new RectangleElement(config.borderWidth(), (int) fontRenderer.getLineHeight(), entry.color().getRGB()));

            context.render(flex, xc, yc - scale, HorizontalAlign.CENTER, VerticalAlign.BOTTOM);
        }

        /*MainFrameBuffer.exit();
        GlStateTracker.restore(GlStateTracker.PROGRAM | GlStateTracker.TEXTURE);*/
    }

    private static final class DimensionWebApi extends WebApiBase {

        @Override
        public String getRoute() {
            return "dimension";
        }

        @Override
        public String get() throws ExecutionException, InterruptedException {
            return gson.toJson(ClientTickEndExecutor.INSTANCE.submit(() -> {
                Minecraft mc = Minecraft.getInstance();
                if (mc.level == null) {
                    return null;
                }
                return mc.level.dimension().location().toString();
            }).get());
        }
    }

    private static final class CoordinatesWebApi extends WebApiBase {

        @Override
        public String getRoute() {
            return "coordinates";
        }

        @Override
        public String get() throws ExecutionException, InterruptedException {
            return gson.toJson(ClientTickEndExecutor.INSTANCE.submit(() -> {
                Minecraft mc = Minecraft.getInstance();
                if (mc.player == null) {
                    return null;
                }
                Vec3 pos = mc.player.getPosition(1.0f);
                return new Response(pos);
            }).get());
        }

        public static class Response {

            public double x;
            public double y;
            public double z;

            public Response(Vec3 pos) {
                this.x = pos.x;
                this.y = pos.y;
                this.z = pos.z;
            }
        }
    }
}