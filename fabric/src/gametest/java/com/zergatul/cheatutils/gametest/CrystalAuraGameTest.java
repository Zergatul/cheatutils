package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.CrystalAuraConfig;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.hacks.CrystalAura;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Crystal Aura with default settings and a husk as target. The husk stands on an obsidian floor 4 blocks away, end
 * crystals are in the hotbar but not selected. Crystal Aura has to switch to crystals, place them, break them and kill
 * the husk. The player has Resistance V, so self damage doesn't matter.
 */
public class CrystalAuraGameTest implements FabricClientGameTest {

    private static final int CRYSTALS = 16;

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<CrystalAuraConfig> settings = CrystalAura.INSTANCE.getSettings();
        CrystalAuraConfig previous = settings.get();
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerConnection connection = world.getConnection();
            int huskId = world.getServer().computeOnServer(server -> {
                ServerLevel level = connection.getServerLevel();
                ServerPlayer player = connection.getServerPlayer();
                BlockPos feet = player.blockPosition();
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = 2; dz <= 6; dz++) {
                        level.setBlock(feet.offset(dx, -1, dz), Blocks.OBSIDIAN.defaultBlockState(), Block.UPDATE_ALL);
                    }
                }
                player.getInventory().setItem(1, new ItemStack(Items.END_CRYSTAL, CRYSTALS));
                player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 20 * 60, 4));

                Husk husk = EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
                husk.setNoAi(true);
                husk.setPersistenceRequired();
                husk.setPos(Vec3.atBottomCenterOf(feet.south(4)));
                level.addFreshEntity(husk);
                return husk.getId();
            });
            context.waitFor(mc -> mc.level.getEntity(huskId) != null && mc.player.getInventory().getItem(1).is(Items.END_CRYSTAL));
            connection.waitForChunksRender();

            diagnostics.step("Crystal Aura kills the husk", () -> {
                settings.set(CrystalAuraConfig.defaults().withEnabled(true).withTargets(ImmutableList.from(EntityTypes.HUSK)));
                try (var recording = diagnostics.startPacketRecording()) {
                    world.getServer().waitFor(server -> {
                        var husk = connection.getServerLevel().getEntity(huskId);
                        return husk == null || !husk.isAlive();
                    }, 400);
                }
                settings.set(previous);

                int left = world.getServer().computeOnServer(server -> connection.getServerPlayer().getInventory().countItem(Items.END_CRYSTAL));
                diagnostics.record("crystalsUsed", CRYSTALS - left);
                diagnostics.screenshot("after-kill");
                if (left == CRYSTALS) {
                    throw new AssertionError("No crystals were placed");
                }
                if (!context.computeOnClient(mc -> mc.player.isAlive())) {
                    throw new AssertionError("Player died");
                }
            });
        } finally {
            settings.set(previous);
        }
    }
}