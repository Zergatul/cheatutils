package com.zergatul.cheatutils.modules.esp.block;

import com.mojang.blaze3d.platform.InputConstants;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.common.IKeyBindingRegistry;
import com.zergatul.cheatutils.concurrent.ClientThread;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.SettingNotificationReason;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.BaseFinderConfig;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.modules.PanicModeState;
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
            "hopper", "dispenser", "dropper"
    );
    private static final Set<String> WORKSTATION_BLOCK_IDS = Set.of(
            "furnace", "blast_furnace", "smoker", "brewing_stand", "lectern"
    );

    private final Minecraft mc = Minecraft.getInstance();
    private final KeyMapping key;
    private final SettingHandle<BaseFinderConfig> settings = Settings.get(BaseFinderConfig.class);
    private final Set<Block> containerBlocks = new HashSet<>();
    private final Set<Block> workstationBlocks = new HashSet<>();
    private final Set<Block> shulkerBlocks = new HashSet<>();
    private List<Cluster> clusters = List.of();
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
        ClientThread.post(() -> applyConfig(current));
    }

    private void applyConfig(BaseFinderConfig config) {
        ClientThread.assertCurrent();
        enabled = config.enabled();
        Set<Block> requested = getTrackedBlocks(config);
        BlockFinder.INSTANCE.trackBlocks("base-finder", requested);
        if (enabled) {
            refreshClusters(config);
        } else {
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
        if (PanicModeState.isActive()) {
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
        if (!enabled || PanicModeState.isActive()) {
            return;
        }

        if (mc.level == null || mc.player == null) {
            clusters = List.of();
            return;
        }

        BaseFinderConfig config = settings.get();
        if (++ticks >= config.rescanInterval()) {
            ticks = 0;
            refreshClusters(config);
        }
    }

    private void refreshClusters(BaseFinderConfig config) {
        if (mc.level == null) {
            clusters = List.of();
            return;
        }

        Set<BlockPos> positions = new HashSet<>();
        for (Block block : getTrackedBlocks(config)) {
            Set<BlockPos> found = BlockFinder.INSTANCE.getPositons(block);
            if (found != null) {
                positions.addAll(found);
            }
        }

        clusters = findClusters(positions, config);
    }

    private List<Cluster> findClusters(Set<BlockPos> positions, BaseFinderConfig config) {
        int cellSize = Math.max(4, config.clusterDistance() / 2);
        Map<Cell, List<BlockPos>> grid = new HashMap<>();
        for (BlockPos pos : positions) {
            grid.computeIfAbsent(cell(pos, cellSize), _ -> new ArrayList<>()).add(pos);
        }

        Set<BlockPos> remaining = new HashSet<>(positions);
        List<Cluster> result = new ArrayList<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        long maxDistanceSqr = (long) config.clusterDistance() * config.clusterDistance();

        while (!remaining.isEmpty()) {
            BlockPos seed = remaining.iterator().next();
            remaining.remove(seed);
            queue.add(seed);

            int minX = seed.getX(), minY = seed.getY(), minZ = seed.getZ();
            int maxX = minX, maxY = minY, maxZ = minZ;
            int count = 0;

            while (!queue.isEmpty()) {
                BlockPos current = queue.removeFirst();
                count++;
                minX = Math.min(minX, current.getX());
                minY = Math.min(minY, current.getY());
                minZ = Math.min(minZ, current.getZ());
                maxX = Math.max(maxX, current.getX());
                maxY = Math.max(maxY, current.getY());
                maxZ = Math.max(maxZ, current.getZ());

                Cell center = cell(current, cellSize);
                int cellRadius = (config.clusterDistance() + cellSize - 1) / cellSize;
                for (int dx = -cellRadius; dx <= cellRadius; dx++) {
                    for (int dy = -cellRadius; dy <= cellRadius; dy++) {
                        for (int dz = -cellRadius; dz <= cellRadius; dz++) {
                            List<BlockPos> nearby = grid.get(new Cell(center.x + dx, center.y + dy, center.z + dz));
                            if (nearby == null) {
                                continue;
                            }

                            for (BlockPos candidate : nearby) {
                                if (!remaining.contains(candidate)) {
                                    continue;
                                }

                                long x = (long) candidate.getX() - current.getX();
                                long y = (long) candidate.getY() - current.getY();
                                long z = (long) candidate.getZ() - current.getZ();
                                if (x * x + y * y + z * z <= maxDistanceSqr) {
                                    remaining.remove(candidate);
                                    queue.addLast(candidate);
                                }
                            }
                        }
                    }
                }
            }

            if (count >= config.minClusterSize() &&
                    maxX - minX <= config.maxWidth() &&
                    maxY - minY <= config.maxHeight() &&
                    maxZ - minZ <= config.maxDepth()) {
                result.add(new Cluster(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1, count));
            }
        }

        return List.copyOf(result);
    }

    private static Cell cell(BlockPos pos, int cellSize) {
        return new Cell(
                Math.floorDiv(pos.getX(), cellSize),
                Math.floorDiv(pos.getY(), cellSize),
                Math.floorDiv(pos.getZ(), cellSize));
    }

    private void render(com.zergatul.cheatutils.common.events.RenderWorldLastEvent event) {
        if (!enabled || PanicModeState.isActive() || !EspGlobal.enabled || clusters.isEmpty()) {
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
