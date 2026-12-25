package com.zergatul.cheatutils.clienttest.modules;

import com.zergatul.cheatutils.clienttest.ClientSession;
import com.zergatul.cheatutils.clienttest.ClientWorld;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.common.events.BlockUpdateEvent;
import com.zergatul.cheatutils.configs.modules.LightLevelConfig;
import com.zergatul.cheatutils.modules.esp.LightLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class LightLevelTests {

    @AutoClose
    private final ClientSession session = new ClientSession();

    @Test
    public void scansLoadedAndIncomingChunksOnlyWhileEnabled() {
        ClientWorld world = session.join(0);
        LightLevel module = LightLevel.INSTANCE;
        var settings = module.getSettings();
        LightLevelConfig original = settings.get();
        LevelChunk chunk = world.level().getChunk(0, 0);
        world.setBlock(2, 64, 3, Blocks.STONE);
        BlockPos above = new BlockPos(2, 65, 3);

        try {
            settings.set(original.withEnabled(false));
            session.tick(1);
            Events.RawChunkLoaded.trigger(chunk);
            assertTrue(module.getBlockForRendering().isEmpty());

            settings.set(original.withEnabled(true));
            session.tick(1);
            assertEquals(List.of(above), module.getBlockForRendering());

            Events.RawChunkUnloaded.trigger(chunk);
            assertTrue(module.getBlockForRendering().isEmpty());
            Events.RawChunkLoaded.trigger(chunk);
            assertEquals(List.of(above), module.getBlockForRendering());

            settings.set(original.withEnabled(false));
            session.tick(1);
            assertTrue(module.getBlockForRendering().isEmpty());
        } finally {
            settings.set(original);
            session.tick(1);
        }
    }

    @Test
    public void blockChangesUpdateOnlyAffectedPositions() {
        ClientWorld world = session.join(0);
        LightLevel module = LightLevel.INSTANCE;
        var settings = module.getSettings();
        LightLevelConfig original = settings.get();
        world.setBlock(2, 64, 3, Blocks.STONE);
        List<BlockPos> above = List.of(new BlockPos(2, 65, 3));

        try {
            settings.set(original.withEnabled(true));
            session.tick(1);
            assertEquals(above, module.getBlockForRendering());

            // ceiling of 2 blocks high tunnel
            changeBlock(world, new BlockPos(2, 67, 3), Blocks.STONE);
            assertEquals(Set.of(above.getFirst(), new BlockPos(2, 68, 3)), Set.copyOf(module.getBlockForRendering()));
            changeBlock(world, new BlockPos(2, 67, 3), Blocks.AIR);
            assertEquals(above, module.getBlockForRendering());

            // not enough space
            changeBlock(world, new BlockPos(2, 66, 3), Blocks.STONE);
            assertEquals(List.of(new BlockPos(2, 67, 3)), module.getBlockForRendering());
            changeBlock(world, new BlockPos(2, 66, 3), Blocks.AIR);
            assertEquals(above, module.getBlockForRendering());

            changeBlock(world, new BlockPos(2, 64, 3), Blocks.AIR);
            assertTrue(module.getBlockForRendering().isEmpty());
        } finally {
            settings.set(original);
            session.tick(1);
        }
    }

    private static void changeBlock(ClientWorld world, BlockPos pos, Block block) {
        world.setBlock(pos.getX(), pos.getY(), pos.getZ(), block);
        LevelChunk chunk = world.level().getChunkAt(pos);
        Events.RawBlockUpdated.trigger(new BlockUpdateEvent(chunk, pos, block.defaultBlockState()));
    }
}
