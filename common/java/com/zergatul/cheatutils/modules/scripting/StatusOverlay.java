package com.zergatul.cheatutils.modules.scripting;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.opengl.GlTextureView;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.zergatul.cheatutils.configs.FontConfig;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.common.events.RenderGuiEvent;
import com.zergatul.cheatutils.concurrent.ClientTickEndExecutor;
import com.zergatul.cheatutils.configs.ConfigStore;
import com.zergatul.cheatutils.scripting.ScriptActivation;
import com.zergatul.cheatutils.scripting.ScriptType;
import com.zergatul.cheatutils.scripting.workspace.ScriptRef;
import com.zergatul.cheatutils.configs.StatusOverlayConfig;
import com.zergatul.cheatutils.font.*;
import com.zergatul.cheatutils.mixins.common.accessors.GuiGraphicsAccessor;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.render.FrameBuffers;
import com.zergatul.cheatutils.scripting.workspace.ScriptSaveResult;
import com.zergatul.cheatutils.scripting.workspace.ScriptWorkspace;
import com.zergatul.cheatutils.ui.*;
import com.zergatul.cheatutils.web.SimpleModuleConfigWebApi;
import com.zergatul.cheatutils.web.WebApiBase;
import com.zergatul.cheatutils.web.WebApiRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.GuiElementRenderState;
import net.minecraft.client.renderer.RenderPipelines;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL30;

import java.util.*;
import java.util.concurrent.CompletableFuture;

public class StatusOverlay implements Module, FontBackendHolder {

    public static final StatusOverlay instance = new StatusOverlay();

    private static final int DEFAULT_BACKGROUND = 0x90505050;

    private static final Minecraft mc = Minecraft.getInstance();
    private final Map<Align, List<AlignedText>> texts = new HashMap<>();
    private final List<FreeText> freeTexts = new ArrayList<>();
    private volatile ScriptActivation<Runnable> script;
    private HorizontalAlign hAlign;
    private VerticalAlign vAlign;
    private int backgroundColor;

    private boolean fontChanged;
    private CompletableFuture<FontBackend> fontBackendFuture;
    private FontRenderer fontRenderer;

    private StatusOverlay() {
        Events.PostRenderGui.add(this::render);

        WebApiRegistry.INSTANCE.register(new ConfigWebApi());
        WebApiRegistry.INSTANCE.register(new CodeWebApi());

        FontBackendHolders.add(this);

        for (Align align: Align.values()) {
            texts.put(align, new ArrayList<>());
        }
    }

    @Override
    public boolean uses(FontBackend backend) {
        return fontRenderer != null && fontRenderer.uses(backend);
    }

    public void onFontChange() {
        ClientTickEndExecutor.instance.execute(() -> fontChanged = true);
    }

    public void setScript(Runnable script) {
        ScriptActivation<Runnable> previous = this.script;
        if (previous != null) {
            previous.deactivate();
        }
        this.script = script == null ? null : new ScriptActivation<>(new ScriptRef(ScriptType.OVERLAY), script);
    }

    public void addText(StylizedText message) {
        addText(backgroundColor, message);
    }

    public void addText(int background, StylizedText message) {
        texts.get(Align.get(vAlign, hAlign)).add(new AlignedText(background, message));
    }

    public void addFreeText(int x, int y, StylizedText message) {
        addFreeText(x, y, backgroundColor, message);
    }

    public void addFreeText(int x, int y, int background, StylizedText message) {
        freeTexts.add(new FreeText(x, y, background, message));
    }

    public void setHorizontalAlign(HorizontalAlign align) {
        hAlign = align;
    }

    public void setVerticalAlign(VerticalAlign align) {
        vAlign = align;
    }

    public void setDefaultBackgroundColor(int color) {
        backgroundColor = color;
    }

    private void render(RenderGuiEvent event) {
        if (mc.player == null) {
            return;
        }

        StatusOverlayConfig config = ConfigStore.instance.getConfig().statusOverlayConfig;
        ScriptActivation<Runnable> script = this.script;
        if (!config.enabled || script == null || !script.isActive()) {
            return;
        }

        if (fontChanged) {
            fontBackendFuture = FontLibrary.instance.createBackend(config.font.asFontParameters());
            // fontRenderer = null; // more smooth transition, but shows prev font for few frames?
            fontChanged = false;
        }

        if (fontBackendFuture != null) {
            if (fontBackendFuture.isDone()) {
                fontRenderer = fontBackendFuture.join().createFontRenderer(config.font.asFontRenderDetails());
                fontBackendFuture = null;
            }
        }

        if (fontRenderer == null) {
            return;
        }

        for (Align align: Align.values()) {
            texts.get(align).clear();
        }

        freeTexts.clear();

        hAlign = HorizontalAlign.RIGHT;
        vAlign = VerticalAlign.BOTTOM;
        backgroundColor = DEFAULT_BACKGROUND;
        if (!script.run("overlay rendering", script.program)) {
            texts.values().forEach(List::clear);
            freeTexts.clear();
            return;
        }

        if (texts.values().stream().allMatch(List::isEmpty) && freeTexts.isEmpty()) {
            return;
        }

        GlStateManager._colorMask(true, true, true, true);
        FrameBuffers.get1().bind();
        GL30.glClearColor(0, 0, 0, 0);
        GL30.glClear(GL30.GL_COLOR_BUFFER_BIT);

        int scale = mc.getWindow().getGuiScale();
        int scrWidth = mc.getWindow().getWidth();
        int scrHeight = mc.getWindow().getHeight();
        int halfScrWidth = scrWidth / 2;
        int halfScrHeight = scrHeight / 2;

        Matrix4f matrix = new Matrix4f();
        matrix.ortho(0, scrWidth, scrHeight, 0, -1, 1);

        RenderingContext context = new RenderingContext(event.graphics(), matrix, halfScrWidth, halfScrHeight, 0, () -> {});

        for (Align align : Align.values()) {
            List<AlignedText> list = texts.get(align);
            if (list.isEmpty()) {
                continue;
            }

            FlexColumnElement flex = new FlexColumnElement().setAlign(align.hAlign);
            for (AlignedText item : list) {
                flex.append(new TextElement(fontRenderer, item.text).setBackgroundColor(item.background));
            }

            int x = switch (align.hAlign) {
                case LEFT -> 2 * scale;
                case CENTER -> halfScrWidth;
                case RIGHT -> scrWidth - 2 * scale;
            };
            int y = switch (align.vAlign) {
                case TOP -> 2 * scale;
                case MIDDLE -> halfScrHeight;
                case BOTTOM -> scrHeight - 2 * scale;
            };

            context.render(flex, x, y, align.hAlign, align.vAlign);
        }

        for (FreeText item : freeTexts) {
            context.render(
                    new TextElement(fontRenderer, item.text).setBackgroundColor(item.background),
                    item.x, item.y, HorizontalAlign.LEFT, VerticalAlign.TOP);
        }

        event.graphics().nextStratum();
        ((GuiGraphicsAccessor) event.graphics()).getGuiRenderState_CU().submitGuiElement(new FboGuiRenderElement());
    }

    private enum Align {
        TOP_LEFT(VerticalAlign.TOP, HorizontalAlign.LEFT),
        TOP_CENTER(VerticalAlign.TOP, HorizontalAlign.CENTER),
        TOP_RIGHT(VerticalAlign.TOP, HorizontalAlign.RIGHT),
        MIDDLE_LEFT(VerticalAlign.MIDDLE, HorizontalAlign.LEFT),
        MIDDLE_CENTER(VerticalAlign.MIDDLE, HorizontalAlign.CENTER),
        MIDDLE_RIGHT(VerticalAlign.MIDDLE, HorizontalAlign.RIGHT),
        BOTTOM_LEFT(VerticalAlign.BOTTOM, HorizontalAlign.LEFT),
        BOTTOM_CENTER(VerticalAlign.BOTTOM, HorizontalAlign.CENTER),
        BOTTOM_RIGHT(VerticalAlign.BOTTOM, HorizontalAlign.RIGHT);

        private final VerticalAlign vAlign;
        private final HorizontalAlign hAlign;

        Align(VerticalAlign vAlign, HorizontalAlign hAlign) {
            this.vAlign = vAlign;
            this.hAlign = hAlign;
        }

        public static Align get(VerticalAlign vAlign, HorizontalAlign hAlign) {
            return switch (vAlign) {
                case TOP -> switch (hAlign) {
                    case LEFT -> TOP_LEFT;
                    case CENTER -> TOP_CENTER;
                    case RIGHT -> TOP_RIGHT;
                };
                case MIDDLE -> switch (hAlign) {
                    case LEFT -> MIDDLE_LEFT;
                    case CENTER -> MIDDLE_CENTER;
                    case RIGHT -> MIDDLE_RIGHT;
                };
                case BOTTOM -> switch (hAlign) {
                    case LEFT -> BOTTOM_LEFT;
                    case CENTER -> BOTTOM_CENTER;
                    default -> BOTTOM_RIGHT;
                };
            };
        }
    }

    private record AlignedText(int background, StylizedText text) {}

    private record FreeText(int x, int y, int background, StylizedText text) {}

    private static class FboTextureView extends GlTextureView {
        protected FboTextureView(GlTexture glTexture) {
            super(glTexture, 0, 1);
        }
    }

    private static class FboTexture extends GlTexture {
        protected FboTexture(int usage, String label, TextureFormat format, int width, int height, int depthOrLayers, int mipLevels, int id) {
            super(usage, label, format, width, height, depthOrLayers, mipLevels, id);
        }
    }

    private static class FboGuiRenderElement implements GuiElementRenderState {
        @Override
        public void buildVertices(VertexConsumer vertexConsumer) {
            final float z = 0.1f;
            final Window window = mc.getWindow();
            final float w = 1f * window.getWidth() / window.getGuiScale();
            final float h = 1f * window.getHeight() / window.getGuiScale();
            vertexConsumer.addVertex(0, 0, z).setColor(-1).setUv(0, 1);
            vertexConsumer.addVertex(0, h, z).setColor(-1).setUv(0, 0);
            vertexConsumer.addVertex(w, h, z).setColor(-1).setUv(1, 0);
            vertexConsumer.addVertex(w, 0, z).setColor(-1).setUv(1, 1);
        }

        @Override
        public @NotNull RenderPipeline pipeline() {
            return RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA;
        }

        @Override
        public @NotNull TextureSetup textureSetup() {
            return TextureSetup.singleTexture(
                    new FboTextureView(
                            new FboTexture(
                                    15,
                                    "",
                                    TextureFormat.RGBA8,
                                    FrameBuffers.get1().getWidth(),
                                    FrameBuffers.get1().getHeight(),
                                    0,
                                    1,
                                    FrameBuffers.get1().getTextureId())),
                    RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST));
        }

        @Nullable
        @Override
        public ScreenRectangle scissorArea() {
            return null;
        }

        @Nullable
        @Override
        public ScreenRectangle bounds() {
            return new ScreenRectangle(0, 0, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
        }
    }

    private static final class ConfigWebApi extends SimpleModuleConfigWebApi<StatusOverlayConfig> {

        public ConfigWebApi() {
            super("status-overlay", StatusOverlayConfig.class);
        }

        @Override
        protected StatusOverlayConfig getConfig() {
            return ConfigStore.instance.getConfig().statusOverlayConfig;
        }

        @Override
        protected void setConfig(StatusOverlayConfig config) {
            StatusOverlayConfig existingConfig = ConfigStore.instance.getConfig().statusOverlayConfig;
            existingConfig.enabled = config.enabled;

            FontConfig oldFont = existingConfig.font;
            FontConfig newFont = config.font;

            if (!oldFont.equals(newFont)) {
                existingConfig.font = newFont;
                StatusOverlay.instance.onFontChange();
            }
        }
    }

    private static final class CodeWebApi extends WebApiBase {

        @Override
        public String getRoute() {
            return "status-overlay-code";
        }

        @Override
        public String post(String body) throws Throwable {
            String code = gson.fromJson(body, String.class);
            ScriptSaveResult result = ScriptWorkspace.INSTANCE.get(ScriptType.OVERLAY).save(code);
            if (result.isSuccess()) {
                return "{ \"ok\": true }";
            } else {
                return gson.toJson(result.getDiagnostics());
            }
        }
    }
}