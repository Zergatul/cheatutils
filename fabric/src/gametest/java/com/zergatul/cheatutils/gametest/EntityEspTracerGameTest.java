package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.EntityEspConfig;
import com.zergatul.cheatutils.configs.modules.EntityEspEntry;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.esp.entity.EntityEsp;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.monster.zombie.Husk;

import java.awt.*;

/**
 * Entity ESP tracers start at the screen center, also when the far plane is closer than the tracer center.
 * Husks use 1px tracers, pigs use thick tracers. One of each is in front of the player, one is behind.
 * Inspect the screenshots: in both, all four tracers reach the crosshair without a gap.
 * With render distance 2 and cloud distance 2 the far plane is 128 blocks.
 */
public class EntityEspTracerGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<EntityEspConfig> settings = EntityEsp.INSTANCE.getSettings();
        EntityEspConfig previous = settings.get();
        int renderDistance = context.computeOnClient(mc -> mc.options.renderDistance().get());
        int cloudRange = context.computeOnClient(mc -> mc.options.cloudRange().get());
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerConnection connection = world.getConnection();
            connection.waitForChunksRender();
            diagnostics.step("Render tracers", () -> {
                world.getServer().runOnServer(server -> {
                    ServerLevel level = connection.getServerLevel();
                    BlockPos origin = connection.getServerPlayer().blockPosition();
                    spawn(level, EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND), origin.offset(6, 0, 10));
                    spawn(level, EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND), origin.offset(-8, 0, -6));
                    spawn(level, EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND), origin.offset(-6, 0, 10));
                    spawn(level, EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND), origin.offset(8, 0, -6));
                });
                context.waitFor(mc -> mc.level.getEntitiesOfClass(Mob.class, mc.player.getBoundingBox().inflate(16)).size() == 4);
                settings.set(EntityEspConfig.defaults().withEntries(ImmutableList.from(
                        EntityEspEntry.defaults(Husk.class).withEnabled(true).withTracerColor(Color.RED),
                        EntityEspEntry.defaults(Pig.class).withEnabled(true).withTracerWidth(4).withTracerColor(Color.YELLOW))));
                context.runOnClient(mc -> {
                    mc.player.setYRot(0);
                    mc.player.setXRot(20);
                    mc.player.setOldRot();
                });
                context.waitTicks(5);
                context.runOnClient(mc -> diagnostics.record("defaultDepthFar", mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState.depthFar));
                diagnostics.screenshot("default-far-plane");
            });

            diagnostics.step("Render tracers with close far plane", () -> {
                context.runOnClient(mc -> {
                    mc.options.renderDistance().set(2);
                    mc.options.cloudRange().set(2);
                });
                context.waitTicks(20);
                float depthFar = context.computeOnClient(mc -> mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState.depthFar);
                diagnostics.record("closeDepthFar", depthFar);
                if (depthFar >= 1024) {
                    throw new AssertionError("Far plane should be closer than 1024 blocks");
                }
                diagnostics.screenshot("close-far-plane");
            });
        } finally {
            settings.set(previous);
            context.runOnClient(mc -> {
                mc.options.renderDistance().set(renderDistance);
                mc.options.cloudRange().set(cloudRange);
            });
        }
    }

    private static void spawn(ServerLevel level, Mob mob, BlockPos pos) {
        mob.setNoAi(true);
        mob.setPersistenceRequired();
        mob.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        level.addFreshEntity(mob);
    }
}