package com.zergatul.cheatutils.clienttest;

import com.zergatul.cheatutils.modules.automation.schematica.formats.LitematicaFile;
import com.zergatul.cheatutils.modules.automation.schematica.formats.LitematicaOutputFile;
import com.zergatul.cheatutils.modules.automation.schematica.formats.SchematicaOutputData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.ByteArrayInputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class LitematicaFormatTests {

    private static final int SIZE = 4;

    @AutoClose
    private final ClientSession session = new ClientSession();

    @ParameterizedTest
    @CsvSource({
            // palette size, bits per block used by Litematica
            "1, 2",
            "2, 2",
            "3, 2",
            "4, 2",
            "5, 3",
            "8, 3",
            "9, 4",
            "16, 4",
            "17, 5"
    })
    public void usesSameBlockSizeAsLitematica(int paletteSize, int bits) throws Exception {
        List<BlockState> palette = BuiltInRegistries.BLOCK.stream().limit(paletteSize).map(Block::defaultBlockState).toList();
        int[] blocks = new int[SIZE * SIZE * SIZE];
        for (int i = 0; i < blocks.length; i++) {
            blocks[i] = i % paletteSize;
        }

        byte[] data = LitematicaOutputFile.create(new SchematicaOutputData(SIZE, SIZE, SIZE, palette, blocks)).data();

        // 64 blocks, so amount of longs = bits per block
        CompoundTag root = NbtIo.readCompressed(new ByteArrayInputStream(data), NbtAccounter.unlimitedHeap());
        CompoundTag region = root.getCompoundOrEmpty("Regions").getCompoundOrEmpty("Region1");
        assertEquals(bits, region.getLongArray("BlockStates").orElseThrow().length);

        LitematicaFile file = LitematicaFile.parse(data);
        for (int i = 0; i < blocks.length; i++) {
            BlockState state = file.getBlockState(i % SIZE, i / (SIZE * SIZE), i / SIZE % SIZE);
            assertEquals(palette.get(blocks[i]), state);
        }
    }
}
