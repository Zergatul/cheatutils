package com.zergatul.cheatutils.utils;

import com.zergatul.cheatutils.Constants;
import com.zergatul.cheatutils.concurrent.ProfilerSingleThreadExecutor;
import com.zergatul.cheatutils.controllers.BlockEventsProcessor;
import com.zergatul.cheatutils.modules.esp.block.BlockPositions;
import com.zergatul.cheatutils.modules.esp.phantom.PhantomServer;
import com.zergatul.cheatutils.modules.esp.phantom.PhantomServerThread;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;

public class DebugScreenExtensions {

    private static final Identifier PHANTOM_SERVER = Identifier.fromNamespaceAndPath(Constants.MOD_ID, "phantom_server");
    private static final Identifier COMMON = Identifier.fromNamespaceAndPath(Constants.MOD_ID, Constants.MOD_ID);

    /** Takes the loader's registration, so it can run before the debug profile is loaded. */
    public static void register(BiConsumer<Identifier, DebugScreenEntry> registry) {
        registry.accept(COMMON, new CommonDebugScreenEntry());
        registry.accept(PHANTOM_SERVER, new PhantomServerDebugScreenEntry());
    }

    private static class CommonDebugScreenEntry implements DebugScreenEntry {

        private final DecimalFormat format = new DecimalFormat("0.00");

        @Override
        public void display(DebugScreenDisplayer displayer, @Nullable Level level, @Nullable LevelChunk chunk1, @Nullable LevelChunk chunk2) {
            ProfilerSingleThreadExecutor executor = BlockEventsProcessor.INSTANCE.getExecutor();

            List<String> list = new ArrayList<>();
            list.add(String.format("CheatUtils BlockEvents thread: queue size=%s; successful=%d; failed=%d; rejected=%d; busy=%s;",
                    executor.getQueueSize(),
                    executor.getSuccessful(),
                    executor.getFailed(),
                    executor.getRejected(),
                    format.format(executor.getBusyPercentage()) + "%"));

            displayer.addToGroup(COMMON, list);
        }
    }

    private static class PhantomServerDebugScreenEntry implements DebugScreenEntry {

        @Override
        public void display(DebugScreenDisplayer displayer, @Nullable Level level, @Nullable LevelChunk chunk1, @Nullable LevelChunk chunk2) {
            displayer.addToGroup(PHANTOM_SERVER, Constants.MOD_NAME + " Phantom Server");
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
            displayer.addToGroup(PHANTOM_SERVER, name + ": " + value);
        }
    }
}