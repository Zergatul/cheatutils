package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.PhantomServerConfig;
import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.esp.phantom.PhantomMinecraftServer;
import com.zergatul.cheatutils.modules.esp.phantom.PhantomServer;
import com.zergatul.cheatutils.modules.esp.phantom.PhantomServerThread;
import com.zergatul.cheatutils.modules.esp.phantom.PhantomStructure;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.gui.components.debug.DebugScreenEntryStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;

import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Phantom server gets the seed of the integrated server, so it should generate the same structures.
 * It works in background and doesn't depend on client ticks, so all waits use real time.
 * Screenshots: "village" should show white, green and blue boxes around village buildings,
 * and Phantom Server group with State = RUNNING. "village-hidden-structures" and "disabled" should not have boxes.
 */
public class PhantomServerGameTest implements ClientGameTest {

    static final String SEED = "123456789";
    private static final ResourceKey<DebugScreenEntry> DEBUG_ENTRY = ResourceKey.create(
            BuiltInClientRegistries.DEBUG_SCREEN_ENTRY.key(), Identifier.fromNamespaceAndPath("cheatutils", "phantom_server"));

    static TestSingleplayerContext createWorld(ClientGameTestContext context) {
        return context.worldBuilder().preset(WorldPresets.NORMAL).seed(Long.parseLong(SEED)).generateStructures().create();
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<PhantomServerConfig> settings = PhantomServer.INSTANCE.getSettings();
        context.restoreAfterTest(settings);
        DebugScreenEntryStatus previousStatus = context.computeOnClient(mc -> mc.debugEntries.getStatus(DEBUG_ENTRY));

        try (TestSingleplayerContext world = createWorld(context)) {
            context.runOnClient(mc -> mc.debugEntries.setStatus(DEBUG_ENTRY, DebugScreenEntryStatus.ALWAYS_ON));
            run(context, diagnostics, world, settings);
        } finally {
            context.runOnClient(mc -> mc.debugEntries.setStatus(DEBUG_ENTRY, previousStatus));
        }
    }

    private void run(ClientGameTestContext context, GameTestDiagnostics diagnostics, TestSingleplayerContext world, SettingHandle<PhantomServerConfig> settings) {
        BlockPos village = world.getServer().computeOnServer(server -> {
            ServerLevel level = server.overworld();
            return level.findNearestMapStructure(
                    HolderSet.direct(level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(BuiltinStructures.VILLAGE_PLAINS)),
                    BlockPos.ZERO, 100, false);
        });
        world.getServer().runCommand("gamemode spectator @p");
        teleport(context, world, Level.OVERWORLD, village.getX(), village.getZ());

        DataComponentMap components = context.computeOnClient(mc -> Items.DIRT.components());

        diagnostics.step("does not start without seed", () -> {
            context.runOnClient(mc -> settings.set(PhantomServerConfig.defaults().withEnabled(true).withSeed(" ")));
            context.waitTicks(3);
            check(context.computeOnClient(mc -> PhantomServer.INSTANCE.getServer() == null), "started without seed");
        });

        diagnostics.step("generates chunks loaded by the client", () -> {
            long start = System.nanoTime();
            context.runOnClient(mc -> settings.set(PhantomServerConfig.defaults().withEnabled(true).withSeed(SEED)));
            waitForWindow(context);
            diagnostics.record("start-and-fill-ms", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
            record(context, diagnostics, "village");
        });

        diagnostics.step("structures are the same as in the real world", () -> {
            compareStructures(context, diagnostics, world, Level.OVERWORLD);
            check(!getVillages(context).isEmpty(), "no village");
            diagnostics.screenshot("village");
        });

        diagnostics.step("structures can be hidden", () -> {
            context.runOnClient(mc -> settings.update(c -> c.withShowStructures(false)));
            diagnostics.screenshot("village-hidden-structures");
            context.runOnClient(mc -> settings.update(c -> c.withShowStructures(true)));
        });

        Set<PhantomStructure> villages = getVillages(context);
        diagnostics.step("does not affect client registries", () -> context.runOnClient(mc -> {
            check(Items.DIRT.components() == components, "item components were replaced");
            check(Blocks.DIRT.defaultBlockState().is(BlockTags.DIRT), "tags were changed");
        }));

        diagnostics.step("releases old chunks after teleport", () -> {
            int holders = getSnapshot(context).holders();
            for (int i = 1; i <= 3; i++) {
                teleport(context, world, Level.OVERWORLD, village.getX() + i * 1000, village.getZ());
                waitForWindow(context);
            }
            record(context, diagnostics, "teleported");
            // the number depends on the shape of the area, but it should not grow with every teleport
            check(getSnapshot(context).holders() < holders * 1.5, "old chunks stay in memory");
            compareStructures(context, diagnostics, world, Level.OVERWORLD);
        });

        diagnostics.step("follows the player to another dimension", () -> {
            teleport(context, world, Level.NETHER, 0, 0);
            waitForWindow(context);
            record(context, diagnostics, "nether");
            compareStructures(context, diagnostics, world, Level.NETHER);
        });

        diagnostics.step("generates the same structures after return", () -> {
            teleport(context, world, Level.OVERWORLD, village.getX(), village.getZ());
            waitForWindow(context);
            // don't compare with the real world here: it could load these chunks from disk,
            // and vanilla doesn't restore extra height of village pieces, see PoolElementStructurePiece constructors
            check(getVillages(context).equals(villages), "village is different");
        });

        diagnostics.step("restarts when the seed changes", () -> {
            PhantomServerThread first = context.computeOnClient(mc -> PhantomServer.INSTANCE.getServer());
            context.runOnClient(mc -> settings.update(c -> c.withSeed("test")));
            waitFor(context, mc -> PhantomServer.INSTANCE.getServer() != null && PhantomServer.INSTANCE.getServer() != first);
            check(!first.isAlive(), "2 servers at the same time");
            check(context.computeOnClient(mc -> PhantomServer.INSTANCE.getServer().getSeed()) == "test".hashCode(), "wrong seed");
            waitForWindow(context);
            check(getSnapshot(context).structures().stream().noneMatch(s -> s.id().equals("minecraft:village_plains")
                    && s.box().intersects(new AABB(village).inflate(16, 400, 16))), "same village with another seed");
        });

        diagnostics.step("stops when disabled", () -> {
            PhantomServerThread last = context.computeOnClient(mc -> PhantomServer.INSTANCE.getServer());
            context.runOnClient(mc -> settings.update(c -> c.withEnabled(false)));
            waitFor(context, mc -> PhantomServer.INSTANCE.getServer() == null);
            check(!last.isAlive(), "thread is still running");
            diagnostics.screenshot("disabled");
        });

        diagnostics.step("does not write to disk", () -> check(
                !Files.exists(context.computeOnClient(mc -> mc.getLevelSource().getLevelPath(PhantomMinecraftServer.LEVEL_ID))),
                "world directory was created"));

        diagnostics.step("ordinary storage with the same name still works", () -> context.runOnClient(mc -> {
            try (var access = mc.getLevelSource().createAccess(PhantomMinecraftServer.LEVEL_ID)) {
                check(Files.exists(mc.getLevelSource().getLevelPath(PhantomMinecraftServer.LEVEL_ID).resolve("session.lock")), "missing lock");
                check(access.createPlayerStorage() != null, "missing player storage");
            } catch (java.io.IOException e) {
                throw new AssertionError(e);
            }
        }));
    }

    static void teleport(ClientGameTestContext context, TestSingleplayerContext world, ResourceKey<Level> dimension, int x, int z) {
        world.getServer().runCommand(String.format(
                Locale.ROOT, "execute in %s run tp @p %d %d %d 0 60", dimension.identifier(), x, dimension == Level.NETHER ? 80 : 130, z));
        waitFor(context, mc -> mc.level != null && mc.level.dimension() == dimension && mc.player != null
                && mc.player.getBlockX() == x && mc.player.getBlockZ() == z);
        world.getConnection().waitForChunksRender();
    }

    static PhantomServerThread.Snapshot getSnapshot(ClientGameTestContext context) {
        return context.computeOnClient(mc -> PhantomServer.INSTANCE.getServer().getSnapshot());
    }

    private static Set<PhantomStructure> getVillages(ClientGameTestContext context) {
        return getSnapshot(context).structures().stream().filter(s -> s.id().equals("minecraft:village_plains")).collect(Collectors.toSet());
    }

    private static void record(ClientGameTestContext context, GameTestDiagnostics diagnostics, String name) {
        PhantomServerThread.Snapshot snapshot = getSnapshot(context);
        diagnostics.record(name, String.format(Locale.ROOT, "chunks=%d holders=%d structures=%d chunkMs=%.1f",
                snapshot.chunks(), snapshot.holders(), snapshot.structures().size(), snapshot.averageChunkMillis()));
    }

    /** Waits until server has exactly the same chunks as the client. */
    static void waitForWindow(ClientGameTestContext context) {
        // window from the current position should reach the server
        context.waitTicks(2);
        waitFor(context, mc -> {
            PhantomServerThread server = PhantomServer.INSTANCE.getServer();
            if (server == null) {
                return false;
            }
            check(server.getServerState() != PhantomServerThread.State.FAILED, "server failed");
            // after teleport client doesn't have any chunks for some time
            boolean[] loaded = { true };
            ChunkTrackingView.of(mc.player.chunkPosition(), mc.options.getEffectiveRenderDistance())
                    .forEach(pos -> loaded[0] &= mc.level.getChunkSource().getChunkNow(pos.x(), pos.z()) != null);
            if (!loaded[0]) {
                return false;
            }
            PhantomServerThread.Snapshot snapshot = server.getSnapshot();
            return snapshot.dimension() == mc.level.dimension() && snapshot.queued() == 0 && snapshot.chunks() == getClientChunks(mc).size();
        });
    }

    static List<ChunkPos> getClientChunks(Minecraft mc) {
        int radius = mc.options.getEffectiveRenderDistance() + 3;
        return ChunkPos.rangeClosed(mc.player.chunkPosition(), radius)
                .filter(pos -> mc.level.getChunkSource().getChunkNow(pos.x(), pos.z()) != null)
                .toList();
    }

    private static void compareStructures(ClientGameTestContext context, GameTestDiagnostics diagnostics, TestSingleplayerContext world, ResourceKey<Level> dimension) {
        List<ChunkPos> chunks = context.computeOnClient(PhantomServerGameTest::getClientChunks);
        Set<PhantomStructure> actual = new HashSet<>(getSnapshot(context).structures());
        Set<PhantomStructure> expected = world.getServer().computeOnServer(server -> {
            ServerLevel level = server.getLevel(dimension);
            Set<PhantomStructure> structures = new HashSet<>();
            for (ChunkPos pos : chunks) {
                ChunkAccess chunk = level.getChunk(pos.x(), pos.z());
                chunk.getAllReferences().forEach((structure, references) -> references.forEach(reference -> {
                    StructureStart start = level.getChunk(ChunkPos.getX(reference), ChunkPos.getZ(reference), ChunkStatus.STRUCTURE_STARTS)
                            .getStartForStructure(structure);
                    if (start != null && !start.getPieces().isEmpty()) {
                        List<AABB> pieces = start.getPieces().stream().map(piece -> AABB.of(piece.getBoundingBox())).toList();
                        structures.add(new PhantomStructure(
                                level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey(structure).toString(),
                                pieces.stream().reduce(AABB::minmax).orElseThrow(),
                                pieces));
                    }
                }));
            }
            return structures;
        });
        diagnostics.record("structures", expected.stream().map(PhantomStructure::id).sorted().toList());
        check(actual.equals(expected), "structures are different: expected " + summary(expected) + ", actual " + summary(actual));
    }

    private static List<String> summary(Set<PhantomStructure> structures) {
        return structures.stream().map(s -> s.id() + " " + s.box() + " " + s.pieces().size()).sorted().toList();
    }

    static void waitFor(ClientGameTestContext context, Predicate<Minecraft> condition) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
        while (!context.computeOnClient(condition::test)) {
            check(System.nanoTime() < deadline, "timeout");
            context.waitTick();
        }
    }

    static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}