package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.ConfigStore;
import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.automation.schematica.PlacingSettings;
import com.zergatul.cheatutils.modules.automation.schematica.Schematica;
import com.zergatul.cheatutils.modules.automation.schematica.formats.InvalidFormatException;
import com.zergatul.cheatutils.modules.automation.schematica.formats.LitematicaOutputFile;
import com.zergatul.cheatutils.modules.automation.schematica.formats.SchematicaOutputData;
import com.zergatul.cheatutils.modules.automation.schematica.web.PlaceWebApi;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.util.Base64;
import java.util.List;

/** Palette edits from the web UI apply to all entries, including the first one. */
public class SchematicaPaletteGameTest implements ClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            diagnostics.step("Replace palette", () -> {
                BlockState stone = Blocks.STONE.defaultBlockState();
                BlockState dirt = Blocks.DIRT.defaultBlockState();
                BlockState gold = Blocks.GOLD_BLOCK.defaultBlockState();
                BlockState iron = Blocks.IRON_BLOCK.defaultBlockState();
                byte[] file = LitematicaOutputFile.create(new SchematicaOutputData(2, 1, 1, List.of(stone, dirt), new int[] { 0, 1 })).data();

                BlockPos pos = context.computeOnClient(mc -> mc.player.blockPosition().offset(0, 0, 3));
                PlacingSettings placing = new PlacingSettings();
                placing.x = pos.getX();
                placing.y = pos.getY();
                placing.z = pos.getZ();
                placing.transforms = new String[] { "" };
                String request = ConfigStore.INSTANCE.gson.toJson(new PlaceWebApi.Request(
                        Base64.getEncoder().encodeToString(file),
                        "test.litematic",
                        placing,
                        new PlaceWebApi.PaletteEntry[] { new PlaceWebApi.PaletteEntry(0, gold), new PlaceWebApi.PaletteEntry(1, iron) }));
                try {
                    new PlaceWebApi().post(request);
                } catch (IOException | InvalidFormatException e) {
                    throw new AssertionError(e);
                }
                context.waitTicks(2);

                context.runOnClient(mc -> {
                    BlockState first = Schematica.INSTANCE.getBlockState(pos);
                    BlockState second = Schematica.INSTANCE.getBlockState(pos.east());
                    if (first != gold || second != iron) {
                        throw new AssertionError("first=" + first + ", second=" + second);
                    }
                });
            });
        } finally {
            context.runOnClient(mc -> Schematica.INSTANCE.clear());
            context.waitTick();
        }
    }
}
