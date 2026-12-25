package com.zergatul.cheatutils.modules.esp.block;

import com.mojang.blaze3d.platform.GlStateManager;
import com.zergatul.cheatutils.Constants;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.concurrent.ClientThread;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.SettingNotificationReason;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.BlockEspConfig;
import com.zergatul.cheatutils.configs.modules.BlockEspEntry;
import com.zergatul.cheatutils.modules.esp.EspGlobal;
import com.zergatul.cheatutils.modules.esp.block.web.*;
import com.zergatul.cheatutils.modules.utilities.RenderUtilities;
import com.zergatul.cheatutils.render.*;
import com.zergatul.cheatutils.common.events.RenderWorldLastEvent;
import com.zergatul.cheatutils.scripting.events.BlockEspConsumer;
import com.zergatul.cheatutils.scripting.ScriptActivation;
import com.zergatul.cheatutils.scripting.ScriptType;
import com.zergatul.cheatutils.scripting.workspace.ScriptRef;
import com.zergatul.cheatutils.scripting.modules.BlockEspEvent;
import com.zergatul.cheatutils.scripting.types.BlockPosWrapper;
import com.zergatul.cheatutils.utils.ColorUtils;
import com.zergatul.cheatutils.web.WebApiRegistry;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.phys.Vec3;

import java.awt.*;
import java.util.*;
import java.util.List;

public class BlockEsp {

    public static final BlockEsp INSTANCE = new BlockEsp();

    private final SettingHandle<BlockEspConfig> settings = Settings.get(BlockEspConfig.class);
    private final List<CustomBlockPosEntry> customEntries = new ArrayList<>();
    private final LongArrayList bbList = new LongArrayList();
    private final LongArrayList tracerList = new LongArrayList();
    private final LongArrayList overlayList = new LongArrayList();
    private final Map<Block, ScriptActivation<BlockEspConsumer>> scripts = new IdentityHashMap<>(); // client thread

    private boolean enabled = true;

    private BlockEsp() {
        Events.AfterRenderWorld.add(this::render);
        settings.observe(this::onConfigChanged);

        WebApiRegistry.INSTANCE.register(new ConfigWebApi());
        WebApiRegistry.INSTANCE.register(new RescanWebApi());
        WebApiRegistry.INSTANCE.register(new BlockInfoWebApi());
        WebApiRegistry.INSTANCE.register(new BlockModelWebApi());
        WebApiRegistry.INSTANCE.register(new CodeWebApi());
    }

    public SettingHandle<BlockEspConfig> getSettings() {
        return settings;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void toggle() {
        enabled = !enabled;
    }

    public void addCustom(BlockPos pos, int color) {
        customEntries.removeIf(e -> e.pos.equals(pos));
        customEntries.add(new CustomBlockPosEntry(pos.immutable(), color));
    }

    public void clearCustom() {
        customEntries.clear();
    }

    public void removeCustom(BlockPos pos) {
        customEntries.removeIf(e -> e.pos.equals(pos));
    }

    public void setScript(BlockGroupKey key, @Nullable BlockEspConsumer script) {
        ClientThread.assertCurrent();

        List<Block> blocks = key.getBlocks();
        List<ScriptActivation<BlockEspConsumer>> previous = new ArrayList<>();
        for (Block block : blocks) {
            ScriptActivation<BlockEspConsumer> activation = scripts.remove(block);
            if (activation != null && !previous.contains(activation)) {
                previous.add(activation);
                activation.deactivate();
            }
        }
        if (script != null) {
            ScriptActivation<BlockEspConsumer> activation = new ScriptActivation<>(new ScriptRef(ScriptType.BLOCK_ESP, key.toString()), script);
            for (Block block : blocks) {
                scripts.put(block, activation);
            }
        }
    }

    public void clearScripts() {
        ClientThread.assertCurrent();

        scripts.values().forEach(ScriptActivation::deactivate);
        scripts.clear();
    }

    public void moveScript(BlockGroupKey oldKey, BlockGroupKey newKey) {
        ClientThread.assertCurrent();

        // all blocks should point to the same ScriptActivation instance
        List<Block> oldBlocks = oldKey.getBlocks();
        ScriptActivation<BlockEspConsumer> activation = scripts.get(oldBlocks.getFirst());
        for (Block block : oldBlocks) {
            scripts.remove(block);
        }
        if (activation != null) {
            activation = activation.withRef(new ScriptRef(ScriptType.BLOCK_ESP, newKey.toString()));
            for (Block block : newKey.getBlocks()) {
                scripts.put(block, activation);
            }
        }
    }

    private void onConfigChanged(SettingNotificationReason reason, BlockEspConfig prev, BlockEspConfig curr) {
        // Runs under the store lock, so calls are ordered. trackBlocks() only queues work for the block scanner.
        Set<Block> blocks = new HashSet<>();
        for (BlockEspEntry config : curr.entries()) {
            for (Block block : config.blocks()) {
                blocks.add(block);
            }
        }

        BlockFinder.INSTANCE.trackBlocks(blocks);
    }

    private void render(RenderWorldLastEvent event) {
        if (!enabled || !EspGlobal.enabled) {
            return;
        }

        ProfilerFiller profiler = Minecraft.getInstance().getProfiler();
        profiler.push(Constants.MOD_ID + " : BlockEspRender");

        MainFrameBuffer.bind();

        renderCustomEntries(event);
        renderConfiguredEntries(event);

        profiler.pop();
    }

    private void renderConfiguredEntries(RenderWorldLastEvent event) {
        BlockEspConfig currentConfig = settings.get();
        if (currentConfig.entries().isEmpty()) {
            return;
        }

        Map<Block, BlockPositions> snapshot = BlockFinder.INSTANCE.getSnapshot();
        Vec3 playerPos = event.getPlayerPos();
        double playerX = playerPos.x;
        double playerY = playerPos.y;
        double playerZ = playerPos.z;

        GroupLineRenderer lineRenderer = RenderUtilities.INSTANCE.getGroupLineRenderer();
        GroupThickLineRenderer thickLineRenderer = RenderUtilities.INSTANCE.getGroupThickLineRenderer();
        BlockOverlayRenderer overlayRenderer = RenderUtilities.INSTANCE.getBlockOverlayRenderer();

        for (BlockEspEntry config : currentConfig.entries()) {
            if (!config.enabled()) {
                continue;
            }

            double tracerMaxDistanceSqr = config.getTracerMaxDistanceSqr();
            double boundingBoxMaxDistanceSqr = config.getBoundingBoxMaxDistanceSqr();
            double overlayMaxDistanceSqr = config.getOverlayMaxDistanceSqr();

            bbList.clear();
            tracerList.clear();
            overlayList.clear();

            for (Block block : config.blocks()) {
                BlockPositions positions = snapshot.get(block);
                if (positions == null || positions.size() == 0) {
                    continue;
                }

                ScriptActivation<BlockEspConsumer> script = scripts.get(block);
                if (config.scriptEnabled() && script != null && script.isActive()) {
                    // Scripts can enable any visual, including ones disabled in the config.
                    BlockScriptResult result = new BlockScriptResult();
                    BlockEspEvent blockEspEvent = new BlockEspEvent(result);
                    positions.visit(new BlockRange(playerX, playerY, playerZ,
                            boundingBoxMaxDistanceSqr, tracerMaxDistanceSqr, overlayMaxDistanceSqr,
                            (x, y, z, visuals) -> {
                                result.reset();
                                if (!script.run("block rendering", () -> script.program.accept(new BlockPosWrapper(x, y, z), blockEspEvent))) {
                                    // Discard partial scripted output; normal configured visuals resume next frame.
                                    bbList.clear();
                                    tracerList.clear();
                                    overlayList.clear();
                                    return false;
                                }
                                if (!result.shouldDrawOutline(config.drawBoundingBox())) {
                                    visuals &= ~BlockRange.OUTLINE;
                                }
                                if (!result.shouldDrawTracer(config.drawTracers())) {
                                    visuals &= ~BlockRange.TRACER;
                                }
                                if (!result.shouldDrawOverlay(config.drawOverlay())) {
                                    visuals &= ~BlockRange.OVERLAY;
                                }
                                return collect(x, y, z, visuals);
                            }));
                } else if (config.drawBoundingBox() || config.drawTracers() || config.drawOverlay()) {
                    positions.visit(new BlockRange(playerX, playerY, playerZ,
                            config.drawBoundingBox() ? boundingBoxMaxDistanceSqr : 0,
                            config.drawTracers() ? tracerMaxDistanceSqr : 0,
                            config.drawOverlay() ? overlayMaxDistanceSqr : 0,
                            this::collect));
                }
            }

            if (!bbList.isEmpty()) {
                renderBoundingBoxes(lineRenderer, thickLineRenderer, (float) config.boundingBoxWidth(), config.boundingBoxColor(), event);
            }

            if (!tracerList.isEmpty()) {
                renderTracers(lineRenderer, thickLineRenderer, (float) config.tracerWidth(), config.tracerColor(), event);
            }

            if (!overlayList.isEmpty()) {
                renderOverlay(overlayRenderer, config.overlayColor(), event);
            }
        }
    }

    private boolean collect(int x, int y, int z, int visuals) {
        long pos = BlockPos.asLong(x, y, z);
        if ((visuals & BlockRange.OUTLINE) != 0) {
            bbList.add(pos);
        }
        if ((visuals & BlockRange.TRACER) != 0) {
            tracerList.add(pos);
        }
        if ((visuals & BlockRange.OVERLAY) != 0) {
            overlayList.add(pos);
        }
        return true;
    }

    private void renderBoundingBoxes(GroupLineRenderer lineRenderer, GroupThickLineRenderer thickLineRenderer, float width, Color color, RenderWorldLastEvent event) {
        CuboidRenderer renderer;
        if (width == 1) {
            lineRenderer.begin(event);
            renderer = lineRenderer;
        } else {
            thickLineRenderer.begin(event, width);
            renderer = thickLineRenderer;
        }

        for (int i = 0; i < bbList.size(); i++) {
            long pos = bbList.getLong(i);
            double x = BlockPos.getX(pos);
            double y = BlockPos.getY(pos);
            double z = BlockPos.getZ(pos);
            renderer.cuboid(x, y, z, x + 1, y + 1, z + 1);
        }

        if (width == 1) {
            lineRenderer.end(color);
        } else {
            thickLineRenderer.end(color);
        }
    }

    private void renderTracers(GroupLineRenderer lineRenderer, GroupThickLineRenderer thickLineRenderer, float width, Color color, RenderWorldLastEvent event) {
        Vec3 tracerCenter = event.getTracerCenter();
        double tracerX = tracerCenter.x;
        double tracerY = tracerCenter.y;
        double tracerZ = tracerCenter.z;

        SimpleLineRenderer renderer;
        if (width == 1) {
            lineRenderer.begin(event);
            renderer = lineRenderer;
        } else {
            thickLineRenderer.begin(event, width);
            renderer = thickLineRenderer;
        }

        for (int i = 0; i < tracerList.size(); i++) {
            long pos = tracerList.getLong(i);
            renderer.line(
                    tracerX, tracerY, tracerZ,
                    BlockPos.getX(pos) + 0.5, BlockPos.getY(pos) + 0.5, BlockPos.getZ(pos) + 0.5);
        }

        if (width == 1) {
            lineRenderer.end(color);
        } else {
            thickLineRenderer.end(color);
        }
    }

    private void renderOverlay(BlockOverlayRenderer renderer, Color color, RenderWorldLastEvent event) {
        renderer.begin(event);
        for (int i = 0; i < overlayList.size(); i++) {
            renderOverlay(renderer, overlayList.getLong(i));
        }
        renderer.end(
                color.getRed() / 255f,
                color.getGreen() / 255f,
                color.getBlue() / 255f,
                color.getAlpha() / 255f);
    }

    private void renderOverlay(BlockOverlayRenderer renderer, long pos) {
        int x1 = BlockPos.getX(pos);
        int y1 = BlockPos.getY(pos);
        int z1 = BlockPos.getZ(pos);
        int x2 = x1 + 1;
        int y2 = y1 + 1;
        int z2 = z1 + 1;

        // bottom
        renderer.quad(
                x2, y1, z2,
                x1, y1, z2,
                x1, y1, z1,
                x2, y1, z1);

        // top
        renderer.quad(
                x2, y2, z2,
                x2, y2, z1,
                x1, y2, z1,
                x1, y2, z2);

        // west
        renderer.quad(
                x1, y1, z1,
                x1, y1, z2,
                x1, y2, z2,
                x1, y2, z1);

        // east
        renderer.quad(
                x2, y1, z1,
                x2, y2, z1,
                x2, y2, z2,
                x2, y1, z2);

        // north
        renderer.quad(
                x2, y1, z1,
                x1, y1, z1,
                x1, y2, z1,
                x2, y2, z1);

        // south
        renderer.quad(
                x2, y1, z2,
                x2, y2, z2,
                x1, y2, z2,
                x1, y1, z2);
    }

    private void renderCustomEntries(RenderWorldLastEvent event) {
        if (!customEntries.isEmpty()) {
            final float shift = 0.01f;
            Vec3 cameraPos = event.getCamera().getPosition();
            Color3dRenderer renderer = RenderUtilities.INSTANCE.getColor3dRenderer();
            renderer.begin();
            for (CustomBlockPosEntry entry : customEntries) {
                renderer.cuboid(
                        (float) (entry.pos.getX() - cameraPos.x - shift),
                        (float) (entry.pos.getY() - cameraPos.y - shift),
                        (float) (entry.pos.getZ() - cameraPos.z - shift),
                        (float) (entry.pos.getX() - cameraPos.x + 1 + shift),
                        (float) (entry.pos.getY() - cameraPos.y + 1 + shift),
                        (float) (entry.pos.getZ() - cameraPos.z + 1 + shift),
                        ColorUtils.r(entry.color), ColorUtils.g(entry.color), ColorUtils.b(entry.color), ColorUtils.a(entry.color));
            }
            GlStateManager._depthMask(false);
            renderer.end(event.getMvp());
            GlStateManager._depthMask(true);
        }
    }

    public static class BlockScriptResult {

        public int tracer;
        public int outline;
        public int overlay;

        public void reset() {
            tracer = -1;
            outline = -1;
            overlay = -1;
        }

        public boolean shouldDrawTracer(boolean setting) {
            if (tracer == -1) {
                return setting;
            }
            return tracer != 0;
        }

        public boolean shouldDrawOutline(boolean setting) {
            if (outline == -1) {
                return setting;
            }
            return outline != 0;
        }

        public boolean shouldDrawOverlay(boolean setting) {
            if (overlay == -1) {
                return setting;
            }
            return overlay != 0;
        }
    }

    private record CustomBlockPosEntry(BlockPos pos, int color) {}
}