package com.zergatul.cheatutils.clienttest.modules;

import com.zergatul.cheatutils.clienttest.ClientSession;
import com.zergatul.cheatutils.clienttest.ClientWorld;
import com.zergatul.cheatutils.concurrent.ProfilerSingleThreadExecutor;
import com.zergatul.cheatutils.controllers.BlockEventsProcessor;
import com.zergatul.cheatutils.modules.esp.block.BlockFinder;
import com.zergatul.cheatutils.modules.esp.block.BlockPositions;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

public class BlockFinderTests {

    @AutoClose
    private final ClientSession session = new ClientSession();

    @AfterEach
    public void cleanup() throws Exception {
        BlockFinder.INSTANCE.clearBlackList();
        session.endFrame();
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
        assertPositions(finder.getSnapshot().get(Blocks.OBSIDIAN), new BlockPos(1, 64, 1));

        session.changeDimension(Level.NETHER);
        session.endFrame();
        awaitBlockTasks();
        assertPositions(finder.getSnapshot().get(Blocks.OBSIDIAN));

        // The initial chunk scan is finished. Only the incoming packet can add this position.
        BlockPos pos = new BlockPos(2, 64, 2);
        session.receive(new ClientboundBlockUpdatePacket(pos, Blocks.OBSIDIAN.defaultBlockState()));
        session.endFrame();
        awaitBlockTasks();
        assertPositions(finder.getSnapshot().get(Blocks.OBSIDIAN), pos);

        session.disconnect();
        session.join(0);
        session.endFrame();
        awaitBlockTasks();
        assertPositions(finder.getSnapshot().get(Blocks.OBSIDIAN));
    }

    @Test
    public void batchedChangesPublishTogetherAndLeavePreviousSnapshotIntact() throws Exception {
        BlockFinder finder = BlockFinder.INSTANCE;
        finder.trackBlocks(Set.of(Blocks.OBSIDIAN, Blocks.GOLD_BLOCK));
        awaitBlockTasks();
        ClientWorld world = session.join(0);
        world.setBlock(1, 64, 1, Blocks.OBSIDIAN);
        session.endFrame();
        awaitBlockTasks();

        var before = finder.getSnapshot();
        BlockPos first = new BlockPos(1, 64, 1);
        BlockPos second = new BlockPos(2, 65, 2);
        session.receive(new ClientboundBlockUpdatePacket(first, Blocks.AIR.defaultBlockState()));
        session.receive(new ClientboundBlockUpdatePacket(second, Blocks.GOLD_BLOCK.defaultBlockState()));
        session.receive(new ClientboundBlockUpdatePacket(first, Blocks.GOLD_BLOCK.defaultBlockState()));
        session.receive(new ClientboundBlockUpdatePacket(second, Blocks.OBSIDIAN.defaultBlockState()));
        session.endFrame();
        awaitBlockTasks();

        var after = finder.getSnapshot();
        assertPositions(before.get(Blocks.OBSIDIAN), first);
        assertPositions(before.get(Blocks.GOLD_BLOCK));
        assertPositions(after.get(Blocks.OBSIDIAN), second);
        assertPositions(after.get(Blocks.GOLD_BLOCK), first);
    }

    @Test
    public void chunksLoadedBeforeTrackingAreScanned() throws Exception {
        ClientWorld world = session.join(0);
        world.setBlock(1, 64, 1, Blocks.OBSIDIAN);
        // nothing is tracked, chunk is not copied
        session.endFrame();
        awaitBlockTasks();

        BlockFinder finder = BlockFinder.INSTANCE;
        finder.trackBlocks(Set.of(Blocks.OBSIDIAN));
        // tracking -> scan request on the client thread -> scan queue -> chunk copy
        for (int i = 0; i < 3; i++) {
            awaitBlockTasks();
            session.endFrame();
        }
        awaitBlockTasks();
        assertPositions(finder.getSnapshot().get(Blocks.OBSIDIAN), new BlockPos(1, 64, 1));
    }

    @Test
    public void massBlackListingDoesNotOverflowExecutor() throws Exception {
        BlockFinder finder = BlockFinder.INSTANCE;
        finder.trackBlocks(Set.of(Blocks.OBSIDIAN));
        awaitBlockTasks();
        ClientWorld world = session.join(0);
        // more positions than the executor queue can hold
        int height = 50;
        for (int i = 0; i < height * 256; i++) {
            world.setBlock(i & 15, i >> 8, i >> 4 & 15, Blocks.OBSIDIAN);
        }
        BlockPos other = new BlockPos(0, height, 0);
        world.setBlock(0, height, 0, Blocks.OBSIDIAN);
        session.endFrame();
        awaitBlockTasks();
        assertEquals(height * 256 + 1, finder.getSnapshot().get(Blocks.OBSIDIAN).size());

        ProfilerSingleThreadExecutor executor = BlockEventsProcessor.INSTANCE.getExecutor();
        int rejected = executor.getRejected();
        // hold the worker, so nothing leaves the queue while positions are added and submitted
        CountDownLatch latch = new CountDownLatch(1);
        executor.execute(() -> {
            try {
                latch.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        try {
            for (int i = 0; i < height * 256; i++) {
                finder.addBlackList(new BlockPos(i & 15, i >> 8, i >> 4 & 15));
            }
            session.endFrame();
        } finally {
            latch.countDown();
        }
        awaitBlockTasks();
        assertEquals(rejected, executor.getRejected());
        assertPositions(finder.getSnapshot().get(Blocks.OBSIDIAN), other);

        // blacklisted position is ignored, until blacklist is cleared
        BlockPos pos = new BlockPos(1, 2, 3);
        session.receive(new ClientboundBlockUpdatePacket(pos, Blocks.OBSIDIAN.defaultBlockState()));
        session.endFrame();
        awaitBlockTasks();
        assertPositions(finder.getSnapshot().get(Blocks.OBSIDIAN), other);

        finder.clearBlackList();
        session.receive(new ClientboundBlockUpdatePacket(pos, Blocks.OBSIDIAN.defaultBlockState()));
        session.endFrame();
        awaitBlockTasks();
        assertPositions(finder.getSnapshot().get(Blocks.OBSIDIAN), other, pos);
    }

    private static void assertPositions(BlockPositions positions, BlockPos... expected) {
        assertNotNull(positions);
        assertEquals(expected.length, positions.size());
        for (BlockPos pos : expected) {
            assertTrue(positions.contains(pos));
        }
    }

    private static void awaitBlockTasks() throws Exception {
        // A marker in the single worker's FIFO queue completes after all previously submitted work.
        BlockEventsProcessor.INSTANCE.getExecutor().submit(() -> {}).get(5, TimeUnit.SECONDS);
    }
}