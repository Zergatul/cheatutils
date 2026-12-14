package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.KillAuraConfig;
import com.zergatul.cheatutils.configs.utility.AimMode;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.gametest.api.FabricClientGameTest;
import com.zergatul.cheatutils.gametest.api.context.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.api.context.TestServerConnection;
import com.zergatul.cheatutils.gametest.api.context.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.gametest.utility.PacketRecording;
import com.zergatul.cheatutils.modules.hacks.KillAura;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.zombie.Husk;

/**
 * Kill Aura attacks a husk with each aim mode, and the server applies the damage.
 * The husk stands east of the player, so the rotating modes must turn the player before attacking.
 * <p>
 * Inspect {@code packets.log}: every mode sends {@code INTERACT ... ATTACK} followed by a swing.
 * INSTANT sends one rotation packet before the attack.
 * CONTINUOUS_SILENT sends several rotation packets as the player turns step by step.
 */
public class KillAuraGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<KillAuraConfig> settings = KillAura.INSTANCE.getSettings();
        KillAuraConfig previous = settings.get();
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            BlockPos origin = world.getServer().computeOnServer(server -> world.getConnection().getServerPlayer().blockPosition());
            diagnostics.record("origin", origin);
            world.getConnection().waitForChunksRender();

            for (AimMode mode : new AimMode[] { AimMode.NONE, AimMode.INSTANT, AimMode.CONTINUOUS_SILENT }) {
                diagnostics.step("Attack with aim mode " + mode, () -> checkAttack(context, world, diagnostics, origin, mode));
            }
        } finally {
            settings.set(previous);
        }
    }

    private void checkAttack(ClientGameTestContext context, TestSingleplayerContext world, GameTestDiagnostics diagnostics, BlockPos origin, AimMode mode) {
        TestServerConnection connection = world.getConnection();
        int huskId = world.getServer().computeOnServer(server -> {
            ServerLevel level = connection.getServerLevel();
            Husk husk = EntityType.HUSK.create(level, EntitySpawnReason.COMMAND);
            husk.setNoAi(true);
            husk.setPersistenceRequired();
            husk.setPos(origin.getX() + 2.5, origin.getY(), origin.getZ() + 0.5);
            level.addFreshEntity(husk);
            return husk.getId();
        });
        context.waitFor(mc -> mc.level.getEntity(huskId) != null);

        SettingHandle<KillAuraConfig> settings = KillAura.INSTANCE.getSettings();
        InteractionConfig attack = InteractionConfig.defaults()
                .withAimMode(mode)
                .withRequiresLineOfSight(mode != AimMode.NONE);
        try (PacketRecording recording = diagnostics.startPacketRecording()) {
            settings.set(KillAuraConfig.defaults().withEnabled(true).withAttack(attack));
            world.getServer().waitFor(server -> {
                Entity entity = connection.getServerLevel().getEntity(huskId);
                return entity == null || (entity instanceof Husk husk && husk.getLastHurtByMob() == connection.getServerPlayer());
            }, 100);
            settings.set(settings.get().withEnabled(false));
            connection.waitForServerboundPackets();
        }

        float health = world.getServer().computeOnServer(server -> {
            Entity entity = connection.getServerLevel().getEntity(huskId);
            float value = entity instanceof Husk husk ? husk.getHealth() : 0;
            if (entity != null) {
                entity.discard();
            }
            return value;
        });
        diagnostics.record("huskHealth", health);
        if (health >= 20) {
            throw new AssertionError("Server did not damage the husk with aim mode " + mode);
        }
    }
}
