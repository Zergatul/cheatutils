package com.zergatul.cheatutils.utils;

import com.zergatul.cheatutils.Constants;
import com.zergatul.cheatutils.concurrent.ProfilerSingleThreadExecutor;
import com.zergatul.cheatutils.controllers.BlockEventsProcessor;
import com.zergatul.cheatutils.modules.esp.block.BlockPositions;
import com.zergatul.cheatutils.modules.esp.phantom.PhantomServer;
import com.zergatul.cheatutils.modules.esp.phantom.PhantomServerThread;
import net.minecraft.client.gui.components.debug.DebugGroup;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

import java.text.DecimalFormat;
import java.util.Locale;
import java.util.function.BiConsumer;

public class DebugScreenExtensions {

    /** Takes the loader's registration, so it can run before the debug profile is loaded. */
    public static void register(BiConsumer<Identifier, DebugScreenEntry> registry) {
        registry.accept(
                Identifier.fromNamespaceAndPath(Constants.MOD_ID, "block_events"),
                new CommonDebugScreenEntry());
        registry.accept(
                Identifier.fromNamespaceAndPath(Constants.MOD_ID, "phantom_server"),
                new PhantomServerDebugScreenEntry());
    }

    private static class CommonDebugScreenEntry implements DebugScreenEntry {

        private static final DebugGroup BLOCK_EVENTS_GROUP = DebugGroup.Builder.titled(Constants.MOD_NAME + " BlockEvents Thread").build();
        private static final DecimalFormat FORMATTER = new DecimalFormat("0.00");

        @Override
        public void display(DebugScreenDisplayer displayer, @Nullable Level level, @Nullable LevelChunk chunk1, @Nullable LevelChunk chunk2) {
            ProfilerSingleThreadExecutor executor = BlockEventsProcessor.INSTANCE.getExecutor();

            displayer.addFactToGroup(
                    BLOCK_EVENTS_GROUP,
                    "Queue Size",
                    fact -> fact.value(executor.getQueueSize()));
            displayer.addFactToGroup(
                    BLOCK_EVENTS_GROUP,
                    "Successful",
                    fact -> fact.value(executor.getSuccessful()));
            displayer.addFactToGroup(
                    BLOCK_EVENTS_GROUP,
                    "Failed",
                    fact -> fact.value(executor.getFailed()));
            displayer.addFactToGroup(
                    BLOCK_EVENTS_GROUP,
                    "Rejected",
                    fact -> fact.value(executor.getRejected()));
            displayer.addFactToGroup(
                    BLOCK_EVENTS_GROUP,
                    "Busy",
                    fact -> fact.value(FORMATTER.format(executor.getBusyPercentage()) + "%"));
        }
    }

    private static class PhantomServerDebugScreenEntry implements DebugScreenEntry {

        private static final DebugGroup PHANTOM_SERVER_GROUP = DebugGroup.Builder.titled(Constants.MOD_NAME + " Phantom Server").build();

        @Override
        public void display(DebugScreenDisplayer displayer, @Nullable Level level, @Nullable LevelChunk chunk1, @Nullable LevelChunk chunk2) {
            PhantomServerThread server = PhantomServer.INSTANCE.getServer();
            if (server == null) {
                add(displayer, "State", "STOPPED");
                return;
            }

            PhantomServerThread.Snapshot snapshot = server.getSnapshot();
            add(displayer, "State", server.getServerState().toString());
            add(displayer, "Seed", Long.toString(server.getSeed()));
            add(displayer, "Dimension", snapshot.dimension() == null ? "-" : snapshot.dimension().identifier().toString());
            add(displayer, "Chunks", Integer.toString(snapshot.chunks()));
            add(displayer, "Chunks Queue", Integer.toString(snapshot.queued()));
            add(displayer, "Chunks With Neighbors", Integer.toString(snapshot.holders()));
            add(displayer, "Chunk Time", String.format(Locale.ROOT, "%.1f ms", snapshot.averageChunkMillis()));
            add(displayer, "Server Tasks", Integer.toString(snapshot.tasks()));
            add(displayer, "Structures", Integer.toString(snapshot.structures().size()));
            add(displayer, "Containers", Integer.toString(snapshot.containers().size()));
            add(displayer, "Block ESP Positions", Integer.toString(snapshot.blocks().values().stream().mapToInt(BlockPositions::size).sum()));
            add(displayer, "Busy", String.format(Locale.ROOT, "%.2f%%", server.getBusyPercentage()));
        }

        private static void add(DebugScreenDisplayer displayer, String name, String value) {
            displayer.addFactToGroup(PHANTOM_SERVER_GROUP, name, fact -> fact.value(value));
        }
    }
}