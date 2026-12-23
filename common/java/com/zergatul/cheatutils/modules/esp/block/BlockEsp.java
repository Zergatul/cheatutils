package com.zergatul.cheatutils.modules.esp.block;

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
import com.zergatul.cheatutils.modules.esp.phantom.PhantomBlockFinder;
import com.zergatul.cheatutils.render.*;
import com.zergatul.cheatutils.common.events.RenderWorldLastEvent;
import com.zergatul.cheatutils.scripting.events.BlockEspConsumer;
import com.zergatul.cheatutils.scripting.ScriptActivation;
import com.zergatul.cheatutils.scripting.ScriptType;
import com.zergatul.cheatutils.scripting.workspace.ScriptRef;
import com.zergatul.cheatutils.scripting.modules.BlockEspEvent;
import com.zergatul.cheatutils.scripting.types.BlockPosWrapper;
import com.zergatul.cheatutils.web.WebApiRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.phys.Vec3;

import java.awt.*;
import java.util.*;
import java.util.List;

public class BlockEsp {

    public static final BlockEsp INSTANCE = new BlockEsp();

    private final SettingHandle<BlockEspConfig> settings = Settings.get(BlockEspConfig.class);
    private final List<CustomBlockPosEntry> customEntries = new ArrayList<>();
    private final List<BlockPos> bbList = new ArrayList<>();
    private final List<BlockPos> tracerList = new ArrayList<>();
    private final List<BlockPos> overlayList = new ArrayList<>();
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

    /** Total for all blocks in the entry. */
    public int getPositionsCount(BlockEspEntry entry) {
        BlockPositionSource source = getPositionSource(entry.source());
        int total = 0;
        for (Block block : entry.blocks()) {
            Set<BlockPos> positions = source.getPositions(block);
            if (positions != null) {
                total += positions.size();
            }
        }
        return total;
    }

    public void rescan() {
        for (BlockEspEntry.Source source : BlockEspEntry.Source.values()) {
            getPositionSource(source).rescan();
        }
    }

    public void addBlackList(BlockPos pos) {
        for (BlockEspEntry.Source source : BlockEspEntry.Source.values()) {
            getPositionSource(source).addBlackList(pos);
        }
    }

    public void clearBlackList() {
        for (BlockEspEntry.Source source : BlockEspEntry.Source.values()) {
            getPositionSource(source).clearBlackList();
        }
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
        for (BlockEspEntry.Source source : BlockEspEntry.Source.values()) {
            Set<Block> blocks = new HashSet<>();
            for (BlockEspEntry config : curr.entries()) {
                if (config.source() == source) {
                    for (Block block : config.blocks()) {
                        blocks.add(block);
                    }
                }
            }

            getPositionSource(source).trackBlocks(blocks);
        }
    }

    private static BlockPositionSource getPositionSource(BlockEspEntry.Source source) {
        return switch (source) {
            case LEVEL -> BlockFinder.INSTANCE;
            case PHANTOM_SERVER -> PhantomBlockFinder.INSTANCE;
        };
    }

    private void render(RenderWorldLastEvent event) {
        if (!enabled || !EspGlobal.enabled) {
            return;
        }

        ProfilerFiller profiler = Profiler.get();
        profiler.push(Constants.MOD_ID + " : BlockEspRender");

        renderCustomEntries(event);
        renderConfiguredEntries(event);

        profiler.pop();
    }

    private void renderConfiguredEntries(RenderWorldLastEvent event) {
        BlockEspConfig currentConfig = settings.get();
        if (currentConfig.entries().isEmpty()) {
            return;
        }

        Vec3 playerPos = event.getPlayerPos();
        double playerX = playerPos.x;
        double playerY = playerPos.y;
        double playerZ = playerPos.z;

        InstancedTracerRenderer tracerRenderer = InstancedTracerRenderer.getInstance();
        tracerRenderer.begin();
        InstancedCubeLineRenderer cubeRenderer = InstancedCubeLineRenderer.getInstance();
        cubeRenderer.begin();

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

            BlockPositionSource source = getPositionSource(config.source());
            for (Block block : config.blocks()) {
                ScriptActivation<BlockEspConsumer> script = scripts.get(block);
                if (config.scriptEnabled() && script != null && script.isActive()) {
                    BlockScriptResult result = new BlockScriptResult();
                    BlockEspEvent blockEspEvent = new BlockEspEvent(result);
                    Set<BlockPos> positions = source.getPositions(block);
                    if (positions == null) {
                        continue;
                    }
                    for (BlockPos pos : positions) {
                        double dx = pos.getX() - playerX;
                        double dy = pos.getY() - playerY;
                        double dz = pos.getZ() - playerZ;
                        double distanceSqr = dx * dx + dy * dy + dz * dz;

                        if (distanceSqr >= boundingBoxMaxDistanceSqr && distanceSqr >= tracerMaxDistanceSqr && distanceSqr >= overlayMaxDistanceSqr) {
                            continue;
                        }

                        result.reset();
                        if (!script.run("block rendering", () -> script.program.accept(new BlockPosWrapper(pos), blockEspEvent))) {
                            // Discard partial scripted output; normal configured visuals resume next frame.
                            bbList.clear();
                            tracerList.clear();
                            overlayList.clear();
                            break;
                        }

                        if (distanceSqr < boundingBoxMaxDistanceSqr && result.shouldDrawOutline(config.drawBoundingBox())) {
                            bbList.add(pos);
                        }

                        if (distanceSqr < tracerMaxDistanceSqr && result.shouldDrawTracer(config.drawTracers())) {
                            tracerList.add(pos);
                        }

                        if (distanceSqr < overlayMaxDistanceSqr && result.shouldDrawOverlay(config.drawOverlay())) {
                            overlayList.add(pos);
                        }
                    }
                } else {
                    Set<BlockPos> positions = source.getPositions(block);
                    if (positions == null) {
                        continue;
                    }
                    for (BlockPos pos : positions) {
                        double dx = pos.getX() - playerX;
                        double dy = pos.getY() - playerY;
                        double dz = pos.getZ() - playerZ;
                        double distanceSqr = dx * dx + dy * dy + dz * dz;

                        if (config.drawBoundingBox() && distanceSqr < boundingBoxMaxDistanceSqr) {
                            bbList.add(pos);
                        }

                        if (config.drawTracers() && distanceSqr < tracerMaxDistanceSqr) {
                            tracerList.add(pos);
                        }

                        if (config.drawOverlay() && distanceSqr < overlayMaxDistanceSqr) {
                            overlayList.add(pos);
                        }
                    }
                }
            }

            if (!bbList.isEmpty()) {
                renderBoundingBoxes(cubeRenderer, (float) config.boundingBoxWidth(), config.boundingBoxColor().getRGB(), event);
            }

            if (!tracerList.isEmpty()) {
                renderTracers(tracerRenderer, (float) config.tracerWidth(), config.tracerColor().getRGB(), event);
            }

            if (!overlayList.isEmpty()) {
                renderOverlay(config.overlayColor(), event);
            }
        }

        tracerRenderer.end(event.getMvp());
        cubeRenderer.end(event.getMvp());
    }

    private void renderBoundingBoxes(InstancedCubeLineRenderer renderer, float width, int color, RenderWorldLastEvent event) {
        Vec3 cameraPos = event.getCameraPos();
        double cameraX = cameraPos.x;
        double cameraY = cameraPos.y;
        double cameraZ = cameraPos.z;

        for (BlockPos pos : bbList) {
            double x = pos.getX();
            double y = pos.getY();
            double z = pos.getZ();
            renderer.cube(
                    (float) (x - cameraX),
                    (float) (y - cameraY),
                    (float) (z - cameraZ),
                    color,
                    width);
        }
    }

    private void renderTracers(InstancedTracerRenderer renderer, float width, int color, RenderWorldLastEvent event) {
        Vec3 cameraPos = event.getCameraPos();
        double cameraX = cameraPos.x;
        double cameraY = cameraPos.y;
        double cameraZ = cameraPos.z;

        for (BlockPos pos : tracerList) {
            renderer.tracer(
                    (float) (pos.getX() + 0.5 - cameraX),
                    (float) (pos.getY() + 0.5 - cameraY),
                    (float) (pos.getZ() + 0.5 - cameraZ),
                    color, width);
        }
    }

    private void renderOverlay(Color color, RenderWorldLastEvent event) {
        Vec3 cameraPos = event.getCameraPos();
        double cameraX = cameraPos.x;
        double cameraY = cameraPos.y;
        double cameraZ = cameraPos.z;

        BlockEspOverlayRenderer renderer = BlockEspOverlayRenderer.getInstance();
        renderer.begin();
        for (BlockPos pos : overlayList) {
            renderer.submitBlock(
                    (float) (pos.getX() - cameraX),
                    (float) (pos.getY() - cameraY),
                    (float) (pos.getZ() - cameraZ));
        }
        renderer.end(event.getMvp(), color);
    }

    private void renderCustomEntries(RenderWorldLastEvent event) {
        if (!customEntries.isEmpty()) {
            final float shift = 0.01f;
            Vec3 cameraPos = event.getCameraPos();
            Position3dColorRenderer renderer = Position3dColorRenderer.getInstance();
            renderer.begin();
            for (CustomBlockPosEntry entry : customEntries) {
                renderer.cuboid(
                        (float) (entry.pos.getX() - cameraPos.x - shift),
                        (float) (entry.pos.getY() - cameraPos.y - shift),
                        (float) (entry.pos.getZ() - cameraPos.z - shift),
                        (float) (entry.pos.getX() - cameraPos.x + 1 + shift),
                        (float) (entry.pos.getY() - cameraPos.y + 1 + shift),
                        (float) (entry.pos.getZ() - cameraPos.z + 1 + shift),
                        entry.color);
            }
            renderer.end(event.getMvp());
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