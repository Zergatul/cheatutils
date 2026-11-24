package com.zergatul.cheatutils.utils;

import com.zergatul.cheatutils.Constants;
import com.zergatul.cheatutils.concurrent.ProfilerSingleThreadExecutor;
import com.zergatul.cheatutils.controllers.BlockEventsProcessor;
import net.minecraft.client.gui.components.debug.DebugGroup;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

import java.text.DecimalFormat;
import java.util.function.BiConsumer;

public class DebugScreenExtensions {

    /** Takes the loader's registration, so it can run before the debug profile is loaded. */
    public static void register(BiConsumer<Identifier, DebugScreenEntry> registry) {
        registry.accept(
                Identifier.fromNamespaceAndPath(Constants.MOD_ID, "block_events"),
                new CommonDebugScreenEntry());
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
}