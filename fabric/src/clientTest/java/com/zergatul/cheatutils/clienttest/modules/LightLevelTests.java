package com.zergatul.cheatutils.clienttest.modules;

import com.zergatul.cheatutils.clienttest.ClientSession;
import com.zergatul.cheatutils.clienttest.ClientWorld;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.configs.modules.LightLevelConfig;
import com.zergatul.cheatutils.modules.esp.LightLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Test;

import java.util.List;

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
}