package com.zergatul.cheatutils.clienttest.modules;

import com.zergatul.cheatutils.clienttest.ClientSession;
import com.zergatul.cheatutils.clienttest.ClientWorld;
import com.zergatul.cheatutils.controllers.BlockEventsProcessor;
import com.zergatul.cheatutils.modules.esp.block.BlockFinder;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

public class BlockFinderTests {

    @AutoClose
    private final ClientSession session = new ClientSession();

    @AfterEach
    public void cleanup() throws Exception {
        BlockFinder.INSTANCE.trackBlocks(Set.of());
        awaitBlockTasks();
    }

    @Test
    public void trackedPositionsDoNotSurviveLevelChanges() throws Exception {
        BlockFinder finder = BlockFinder.INSTANCE;
        finder.trackBlocks(Set.of(Blocks.OBSIDIAN));
        awaitBlockTasks();

        ClientWorld world = session.join(0);
        world.setBlock(1, 64, 1, Blocks.OBSIDIAN);
        session.endFrame();
        awaitBlockTasks();
        assertEquals(Set.of(new BlockPos(1, 64, 1)), finder.getPositions(Blocks.OBSIDIAN));

        session.changeDimension(Level.NETHER);
        session.endFrame();
        awaitBlockTasks();
        assertEquals(Set.of(), finder.getPositions(Blocks.OBSIDIAN));

        // The initial chunk scan is finished. Only the incoming packet can add this position.
        BlockPos pos = new BlockPos(2, 64, 2);
        session.receive(new ClientboundBlockUpdatePacket(pos, Blocks.OBSIDIAN.defaultBlockState()));
        session.endFrame();
        awaitBlockTasks();
        assertEquals(Set.of(pos), finder.getPositions(Blocks.OBSIDIAN));

        session.disconnect();
        session.join(0);
        session.endFrame();
        awaitBlockTasks();
        assertEquals(Set.of(), finder.getPositions(Blocks.OBSIDIAN));
    }

    private static void awaitBlockTasks() throws Exception {
        // A marker in the single worker's FIFO queue completes after all previously submitted work.
        BlockEventsProcessor.INSTANCE.getExecutor().submit(() -> {}).get(5, TimeUnit.SECONDS);
    }
}