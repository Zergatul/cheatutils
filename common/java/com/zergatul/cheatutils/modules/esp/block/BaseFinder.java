package com.zergatul.cheatutils.modules.esp.block;

import com.mojang.blaze3d.platform.InputConstants;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.common.IKeyBindingRegistry;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.modules.PanicModeState;
import com.zergatul.cheatutils.modules.esp.EspGlobal;
import com.zergatul.cheatutils.modules.scripting.keybindings.KeyBindings;
import com.zergatul.cheatutils.render.InstancedLineRenderer;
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

    private static final Set<String> STORAGE_BLOCK_IDS = Set.of(
            "chest", "trapped_chest", "barrel", "ender_chest",
            "furnace", "blast_furnace", "smoker", "hopper",
            "dispenser", "dropper", "brewing_stand", "lectern"
    );
    private static final int CLUSTER_DISTANCE = 12;
    private static final int MIN_CLUSTER_SIZE = 3;
    private static final int CELL_SIZE = 8;
    private static final int RESCAN_INTERVAL = 20;

    private final Minecraft mc = Minecraft.getInstance();
    private final KeyMapping key;
    private final Set<Block> trackedBlocks;
    private List<Cluster> clusters = List.of();
    private boolean enabled;
    private int ticks;

    private BaseFinder() {
        key = new KeyMapping(
                "key.zergatul.cheatutils.base_finder",
                InputConstants.UNKNOWN.getValue(),
                KeyBindings.INSTANCE.getCategory());

        trackedBlocks = new HashSet<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            Identifier id = BuiltInRegistries.BLOCK.getKey(block);
            if (STORAGE_BLOCK_IDS.contains(id.getPath()) || id.getPath().endsWith("_shulker_box")) {
                trackedBlocks.add(block);
            }
        }

        Events.ClientTickEnd.add(this::tick);
        Events.AfterHandleKeyBindings.add(this::handleKeyBinding);
        Events.AfterRenderWorld.add(this::render);
    }

    public void registerKeyMapping(IKeyBindingRegistry registry) {
        registry.register(key);
    }

    private void handleKeyBinding() {
        if (PanicModeState.isActive()) {
            return;
        }

        while (key.consumeClick()) {
            enabled = !enabled;
            if (enabled) {
                BlockFinder.INSTANCE.trackBlocks(trackedBlocks);
                refreshClusters();
            } else {
                clusters = List.of();
            }
            mc.gui.getChat().addMessage(Component.translatable(
                    enabled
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

        if (++ticks >= RESCAN_INTERVAL) {
            ticks = 0;
            refreshClusters();
        }
    }

    private void refreshClusters() {
        if (mc.level == null) {
            clusters = List.of();
            return;
        }

        Set<BlockPos> positions = new HashSet<>();
        for (Block block : trackedBlocks) {
            Set<BlockPos> found = BlockFinder.INSTANCE.getPositons(block);
            if (found != null) {
                positions.addAll(found);
            }
        }

        clusters = findClusters(positions);
    }

    private List<Cluster> findClusters(Set<BlockPos> positions) {
        Map<Cell, List<BlockPos>> grid = new HashMap<>();
        for (BlockPos pos : positions) {
            grid.computeIfAbsent(cell(pos), _ -> new ArrayList<>()).add(pos);
        }

        Set<BlockPos> remaining = new HashSet<>(positions);
        List<Cluster> result = new ArrayList<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        long maxDistanceSqr = (long) CLUSTER_DISTANCE * CLUSTER_DISTANCE;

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

                Cell center = cell(current);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dz = -1; dz <= 1; dz++) {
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

            if (count >= MIN_CLUSTER_SIZE &&
                    maxX - minX <= 48 && maxY - minY <= 32 && maxZ - minZ <= 48) {
                result.add(new Cluster(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1, count));
            }
        }

        return List.copyOf(result);
    }

    private static Cell cell(BlockPos pos) {
        return new Cell(
                Math.floorDiv(pos.getX(), CELL_SIZE),
                Math.floorDiv(pos.getY(), CELL_SIZE),
                Math.floorDiv(pos.getZ(), CELL_SIZE));
    }

    private void render(com.zergatul.cheatutils.common.events.RenderWorldLastEvent event) {
        if (!enabled || PanicModeState.isActive() || !EspGlobal.enabled || clusters.isEmpty()) {
            return;
        }

        Vec3 camera = event.getCameraPos();
        InstancedLineRenderer renderer = InstancedLineRenderer.getInstance();
        renderer.begin();

        for (Cluster cluster : clusters) {
            renderer.cuboid(
                    camera,
                    cluster.minX - 1, cluster.minY - 1, cluster.minZ - 1,
                    cluster.maxX + 1, cluster.maxY + 1, cluster.maxZ + 1,
                    0xFFFFA52A,
                    2.0f);
        }

        renderer.end(event.getMvp());
    }

    private record Cell(int x, int y, int z) {}
    private record Cluster(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int blocks) {}
}
