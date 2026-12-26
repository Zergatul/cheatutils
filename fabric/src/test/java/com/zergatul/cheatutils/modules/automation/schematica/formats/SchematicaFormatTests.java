package com.zergatul.cheatutils.modules.automation.schematica.formats;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.zergatul.cheatutils.configs.adapters.BlockStateTypeAdapter;
import com.zergatul.cheatutils.modules.automation.schematica.Schematica;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

public class SchematicaFormatTests {

    @BeforeAll
    public static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void litematicaRoundTrip() throws Exception {
        assertRoundTrip("test.litematic", LitematicaOutputFile::create);
    }

    @Test
    public void spongeSchematicRoundTrip() throws Exception {
        assertRoundTrip("test.schem", SpongeSchematicaVersion1OutputFile::create);
    }

    @Test
    public void legacySchematicUsesNumericIds() throws Exception {
        CompoundTag root = new CompoundTag();
        root.putShort("Width", (short) 2);
        root.putShort("Height", (short) 1);
        root.putShort("Length", (short) 1);
        root.putByteArray("Blocks", new byte[] { 1, 4 });
        root.putByteArray("Data", new byte[] { 0, 0 });
        root.putString("Materials", "Alpha");

        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        NbtIo.writeCompressed(root, stream);
        SchemaFile file = SchemaFormatFactory.parse(stream.toByteArray(), "legacy.schematic");
        assertEquals(Blocks.STONE.defaultBlockState(), file.getBlockState(0, 0, 0));
        assertEquals(Blocks.COBBLESTONE.defaultBlockState(), file.getBlockState(1, 0, 0));
    }

    @Test
    public void malformedInputIsRejected() {
        assertThrows(InvalidFormatException.class, () -> SchemaFormatFactory.parse(new byte[0], "missing-extension"));
        assertThrows(InvalidFormatException.class, () -> VarIntFormat.decode(new byte[] { (byte) 0x80 }));
    }

    @Test
    public void blockStateJsonKeepsProperties() {
        Gson gson = new GsonBuilder()
                .registerTypeAdapter(BlockState.class, new BlockStateTypeAdapter())
                .create();

        BlockState stairs = Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.HALF, Half.TOP);
        assertEquals(stairs, gson.fromJson(gson.toJson(stairs, BlockState.class), BlockState.class));
    }

    private static void assertRoundTrip(String filename, Function<SchematicaOutputData, Schematica.DownloadInfo> writer) throws Exception {
        List<BlockState> palette = List.of(
                Blocks.AIR.defaultBlockState(),
                Blocks.STONE.defaultBlockState(),
                Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.HALF, Half.TOP));
        int[] blocks = { 0, 1, 2, 1 };

        Schematica.DownloadInfo result = writer.apply(new SchematicaOutputData(2, 1, 2, palette, blocks.clone()));
        assertNull(result.error());

        SchemaFile file = SchemaFormatFactory.parse(result.data(), filename);
        assertEquals(2, file.getWidth());
        assertEquals(1, file.getHeight());
        assertEquals(2, file.getLength());
        for (int i = 0; i < blocks.length; i++) {
            assertEquals(palette.get(blocks[i]), file.getBlockState(i % 2, 0, i / 2));
        }
    }
}
