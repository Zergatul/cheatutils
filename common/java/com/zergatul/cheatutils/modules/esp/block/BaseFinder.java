package com.zergatul.cheatutils.modules.esp.block;

import com.mojang.blaze3d.platform.InputConstants;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.controllers.BlockEventsProcessor;
import com.zergatul.cheatutils.common.IKeyBindingRegistry;
import com.zergatul.cheatutils.concurrent.ClientThread;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.SettingNotificationReason;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.BaseFinderConfig;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.modules.PanicModeState;
import com.zergatul.cheatutils.modules.PanicModeCategory;
import com.zergatul.cheatutils.modules.esp.EspGlobal;
import com.zergatul.cheatutils.modules.scripting.keybindings.KeyBindings;
import com.zergatul.cheatutils.render.InstancedLineRenderer;
import com.zergatul.cheatutils.web.WebApiRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

import java.util.*;

public final class BaseFinder implements Module {

    public static final BaseFinder INSTANCE = new BaseFinder();

    private static final Set<String> CONTAINER_BLOCK_IDS = Set.of(
            "chest", "trapped_chest", "barrel", "ender_chest",
            "hopper", "dispenser", "dropper", "crafter",
            "chiseled_bookshelf", "decorated_pot",
            "copper_chest", "exposed_copper_chest", "weathered_copper_chest", "oxidized_copper_chest",
            "waxed_copper_chest", "waxed_exposed_copper_chest", "waxed_weathered_copper_chest", "waxed_oxidized_copper_chest"
    );
    private static final Set<String> WORKSTATION_BLOCK_IDS = Set.of(
            "crafting_table", "furnace", "blast_furnace", "smoker", "brewing_stand", "lectern",
            "smithing_table", "cartography_table", "fletching_table", "grindstone", "loom",
            "stonecutter", "anvil", "chipped_anvil", "damaged_anvil", "enchanting_table"
    );

    private final Minecraft mc = Minecraft.getInstance();
    private final KeyMapping key;
    private final SettingHandle<BaseFinderConfig> settings = Settings.get(BaseFinderConfig.class);
    private final Set<Block> containerBlocks = new HashSet<>();
    private final Set<Block> workstationBlocks = new HashSet<>();
    private final Set<Block> shulkerBlocks = new HashSet<>();
    private volatile List<Cluster> clusters = List.of();
    private volatile long buildGeneration;
    private volatile boolean buildInProgress;
    private boolean enabled;
    private int ticks;

    private BaseFinder() {
        key = new KeyMapping(
                "key.zergatul.cheatutils.base_finder",
                InputConstants.UNKNOWN.getValue(),
                KeyBindings.INSTANCE.getCategory());

        for (Block block : BuiltInRegistries.BLOCK) {
            Identifier id = BuiltInRegistries.BLOCK.getKey(block);
            if (CONTAINER_BLOCK_IDS.contains(id.getPath())) {
                containerBlocks.add(block);
            }
            if (WORKSTATION_BLOCK_IDS.contains(id.getPath())) {
                workstationBlocks.add(block);
            }
            if (id.getPath().endsWith("_shulker_box")) {
                shulkerBlocks.add(block);
            }
        }

        settings.observe(this::onConfigChanged);
        WebApiRegistry.INSTANCE.register("base-finder", settings, BaseFinderConfig.class);

        Events.ProfileLoaded.add(() -> applyConfig(settings.get()), 1000);
        Events.LevelUnload.add(this::clearClusters);
        Events.DimensionChange.add(this::clearClusters);
        Events.ClientTickEnd.add(this::tick);
        Events.AfterHandleKeyBindings.add(this::handleKeyBinding);
        Events.AfterRenderWorld.add(this::render);
    }

    public void registerKeyMapping(IKeyBindingRegistry registry) {
        registry.register(key);
    }

    public SettingHandle<BaseFinderConfig> getSettings() {
        return settings;
    }

    private void onConfigChanged(SettingNotificationReason reason, BaseFinderConfig previous, BaseFinderConfig current) {
        if (reason == SettingNotificationReason.UPDATE) {
            ClientThread.post(() -> applyConfig(current));
        }
    }

    private void clearClusters() {
        ClientThread.assertCurrent();
        buildGeneration++;
        buildInProgress = false;
        clusters = List.of();
        ticks = 0;
    }

    private void applyConfig(BaseFinderConfig config) {
        ClientThread.assertCurrent();
        enabled = config.enabled();
        ticks = 0;
        buildGeneration++;
        buildInProgress = false;
        Set<Block> requested = config.enabled() ? getTrackedBlocks(config) : Set.of();
        BlockFinder.INSTANCE.trackBlocks("base-finder", requested);
        if (enabled) {
            refreshClusters(config);
        } else {
            buildGeneration++;
            clusters = List.of();
        }
    }

    private Set<Block> getTrackedBlocks(BaseFinderConfig config) {
        Set<Block> result = new HashSet<>();
        if (config.includeContainers()) {
            result.addAll(containerBlocks);
        }
        if (config.includeWorkstations()) {
            result.addAll(workstationBlocks);
        }
        if (config.includeShulkerBoxes()) {
            result.addAll(shulkerBlocks);
        }
        return result;
    }

    private void handleKeyBinding() {
        if (PanicModeState.isActive(PanicModeCategory.WORLD)) {
            return;
        }

        while (key.consumeClick()) {
            settings.update(config -> config.withEnabled(!config.enabled()));
            mc.gui.getChat().addMessage(Component.translatable(
                    settings.get().enabled()
                            ? "message.zergatul.cheatutils.base_finder.enabled"
                            : "message.zergatul.cheatutils.base_finder.disabled"));
        }
    }

    private void tick() {
        if (!enabled || PanicModeState.isActive(PanicModeCategory.WORLD)) {
            return;
        }

        if (mc.level == null || mc.player == null) {
            buildGeneration++;
            buildInProgress = false;
            clusters = List.of();
            ticks = 0;
            return;
        }

        BaseFinderConfig config = settings.get();
        if (!buildInProgress && ++ticks >= config.rescanInterval()) {
            ticks = 0;
            refreshClusters(config);
        }
    }

    private void refreshClusters(BaseFinderConfig config) {
        if (mc.level == null) {
            buildGeneration++;
            buildInProgress = false;
            clusters = List.of();
            ticks = 0;
            return;
        }

        long generation = ++buildGeneration;
        buildInProgress = true;
        Set<Block> trackedBlocks = getTrackedBlocks(config);
        BlockEventsProcessor.INSTANCE.getExecutor().execute(() ->
                continueClusterBuild(new ClusterBuild(trackedBlocks, config), generation));
    }

    // Clustering is sliced into short worker tasks so a large discovered area cannot monopolize
    // the scanner executor in one uninterrupted operation.
    private void continueClusterBuild(ClusterBuild build, long generation) {
        if (generation != buildGeneration || !enabled) {
            return;
        }
        if (!build.advance(1024)) {
            BlockEventsProcessor.INSTANCE.getExecutor().execute(() -> continueClusterBuild(build, generation));
            return;
        }

        List<Cluster> result = build.result();
        ClientThread.post(() -> {
            if (generation == buildGeneration) {
                if (enabled && settings.get().enabled()) {
                    clusters = result;
                }
                buildInProgress = false;
            }
        });
    }

    private static final class ClusterBuild {
        private final BaseFinderConfig config;
        private final int cellSize;
        private final int cellRadius;
        private final long maxDistanceSqr;
        private final Map<Cell, List<BlockPos>> grid = new HashMap<>();
        private final Set<BlockPos> remaining = new HashSet<>();
        private final Iterator<Block> blockIterator;
        private Iterator<BlockPos> blockPositionIterator;
        private boolean indexingComplete;
        private final ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        private final List<Cluster> result = new ArrayList<>();

        private BlockPos current;
        private List<BlockPos> nearby;
        private int candidateIndex;
        private int dx;
        private int dy;
        private int dz;
        private boolean componentStarted;
        private int minX, minY, minZ, maxX, maxY, maxZ, count;

        private ClusterBuild(Set<Block> blocks, BaseFinderConfig config) {
            this.config = config;
            this.cellSize = Math.max(4, config.clusterDistance() / 2);
            this.cellRadius = (config.clusterDistance() + cellSize - 1) / cellSize;
            this.maxDistanceSqr = (long) config.clusterDistance() * config.clusterDistance();
            this.blockIterator = blocks.iterator();
        }

        private boolean advance(int budget) {
            while (budget-- > 0) {
                if (!indexingComplete) {
                    if (blockPositionIterator != null && blockPositionIterator.hasNext()) {
                        BlockPos pos = blockPositionIterator.next();
                        if (remaining.add(pos)) {
                            grid.computeIfAbsent(cell(pos, cellSize), _ -> new ArrayList<>()).add(pos);
                        }
                        continue;
                    }

                    if (blockIterator.hasNext()) {
                        Set<BlockPos> positions = BlockFinder.INSTANCE.getPositons(blockIterator.next());
                        blockPositionIterator = positions == null ? null : positions.iterator();
                        continue;
                    }

                    indexingComplete = true;
                    continue;
                }

                if (current == null) {
                    if (!queue.isEmpty()) {
                        current = queue.removeFirst();
                        if (count == 0) {
                            minX = maxX = current.getX();
                            minY = maxY = current.getY();
                            minZ = maxZ = current.getZ();
                        } else {
                            minX = Math.min(minX, current.getX());
                            minY = Math.min(minY, current.getY());
                            minZ = Math.min(minZ, current.getZ());
                            maxX = Math.max(maxX, current.getX());
                            maxY = Math.max(maxY, current.getY());
                            maxZ = Math.max(maxZ, current.getZ());
                        }
                        count++;
                        dx = -cellRadius;
                        dy = -cellRadius;
                        dz = -cellRadius;
                        nearby = null;
                        continue;
                    }

                    if (componentStarted) {
                        if (count >= config.minClusterSize() &&
                                maxX - minX <= config.maxWidth() &&
                                maxY - minY <= config.maxHeight() &&
                                maxZ - minZ <= config.maxDepth()) {
                            result.add(new Cluster(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1, count));
                        }
                        componentStarted = false;
                        count = 0;
                        continue;
                    }

                    if (remaining.isEmpty()) {
                        return true;
                    }

                    BlockPos seed = remaining.iterator().next();
                    remaining.remove(seed);
                    queue.addLast(seed);
                    componentStarted = true;
                    continue;
                }

                if (nearby == null) {
                    if (dx > cellRadius) {
                        current = null;
                        continue;
                    }
                    nearby = grid.get(new Cell(
                            cell(current, cellSize).x + dx,
                            cell(current, cellSize).y + dy,
                            cell(current, cellSize).z + dz));
                    candidateIndex = 0;
                    if (nearby == null) {
                        advanceCell();
                    }
                    continue;
                }

                if (candidateIndex < nearby.size()) {
                    BlockPos candidate = nearby.get(candidateIndex++);
                    if (remaining.contains(candidate)) {
                        long x = (long) candidate.getX() - current.getX();
                        long y = (long) candidate.getY() - current.getY();
                        long z = (long) candidate.getZ() - current.getZ();
                        if (x * x + y * y + z * z <= maxDistanceSqr) {
                            remaining.remove(candidate);
                            queue.addLast(candidate);
                        }
                    }
                } else {
                    nearby = null;
                    advanceCell();
                }
            }
            return false;
        }

        private void advanceCell() {
            dz++;
            if (dz > cellRadius) {
                dz = -cellRadius;
                dy++;
                if (dy > cellRadius) {
                    dy = -cellRadius;
                    dx++;
                }
            }
        }

        private List<Cluster> result() {
            return List.copyOf(result);
        }
    }

    private static Cell cell(BlockPos pos, int cellSize) {
        return new Cell(
                Math.floorDiv(pos.getX(), cellSize),
                Math.floorDiv(pos.getY(), cellSize),
                Math.floorDiv(pos.getZ(), cellSize));
    }

    private void render(com.zergatul.cheatutils.common.events.RenderWorldLastEvent event) {
        if (!enabled ||
                PanicModeState.isActive(PanicModeCategory.WORLD) ||
                PanicModeState.isActive(PanicModeCategory.VISUALS) ||
                !EspGlobal.enabled ||
                clusters.isEmpty()) {
            return;
        }

        Vec3 camera = event.getCameraPos();
        InstancedLineRenderer renderer = InstancedLineRenderer.getInstance();
        renderer.begin();

        float width = settings.get().lineWidth();
        for (Cluster cluster : clusters) {
            renderer.cuboid(
                    camera,
                    cluster.minX - 1, cluster.minY - 1, cluster.minZ - 1,
                    cluster.maxX + 1, cluster.maxY + 1, cluster.maxZ + 1,
                    0xFFFFA52A,
                    width);
        }

        renderer.end(event.getMvp());
    }

    private record Cell(int x, int y, int z) {}
    private record Cluster(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int blocks) {}
}
