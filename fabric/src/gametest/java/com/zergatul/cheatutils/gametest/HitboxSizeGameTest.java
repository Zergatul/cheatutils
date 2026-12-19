package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.HitboxSizeConfig;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.hacks.HitboxSize;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Hitbox Size enlarges the hitbox used for picking the crosshair target, and the original hitbox returns when the module
 * is disabled. The husk stands to the side of the look ray, so only the enlarged hitbox is picked.
 */
public class HitboxSizeGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<HitboxSizeConfig> settings = HitboxSize.INSTANCE.getSettings();
        HitboxSizeConfig previous = settings.get();
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerConnection connection = world.getConnection();
            connection.waitForChunksRender();
            diagnostics.step("Pick the enlarged hitbox", () -> {
                int huskId = world.getServer().computeOnServer(server -> {
                    ServerLevel level = connection.getServerLevel();
                    BlockPos origin = connection.getServerPlayer().blockPosition();
                    Husk husk = EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
                    husk.setNoAi(true);
                    husk.setPersistenceRequired();
                    // south of the player, 1.2 blocks to the side of the look ray
                    husk.setPos(origin.getX() + 1.7, origin.getY(), origin.getZ() + 2.5);
                    level.addFreshEntity(husk);
                    return husk.getId();
                });
                context.waitFor(mc -> mc.level.getEntity(huskId) != null);
                context.runOnClient(mc -> {
                    mc.player.setYRot(0);
                    mc.player.setXRot(0);
                    mc.player.setOldRot();
                });
                context.waitTicks(2);
                String vanilla = context.computeOnClient(mc -> String.valueOf(mc.hitResult.getType()));
                diagnostics.record("vanillaHit", vanilla);
                if (vanilla.equals("ENTITY")) {
                    throw new AssertionError("Vanilla hitbox should not be picked");
                }

                settings.set(HitboxSizeConfig.defaults().withEnabled(true).withWidthMode(HitboxSizeConfig.MODE_ABSOLUTE).withWidthAbsolute(3));
                context.waitTicks(2);
                boolean picked = context.computeOnClient(mc -> mc.hitResult instanceof EntityHitResult hit && hit.getEntity().getId() == huskId);
                diagnostics.record("enlargedHit", picked);
                if (!picked) {
                    throw new AssertionError("Enlarged hitbox was not picked");
                }
                settings.set(previous);
                context.waitTicks(2);
                String restored = context.computeOnClient(mc -> String.valueOf(mc.hitResult.getType()));
                diagnostics.record("restoredHit", restored);
                if (restored.equals("ENTITY")) {
                    throw new AssertionError("Disabled Hitbox Size should use the original hitbox");
                }
            });
        } finally {
            settings.set(previous);
        }
    }
}