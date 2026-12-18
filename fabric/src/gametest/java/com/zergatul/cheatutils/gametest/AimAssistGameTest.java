package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.Config;
import com.zergatul.cheatutils.configs.ConfigStore;
import com.zergatul.cheatutils.gametest.api.FabricClientGameTest;
import com.zergatul.cheatutils.gametest.api.context.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.api.context.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.automation.AimAssist;
import com.zergatul.cheatutils.scripting.ScriptType;
import com.zergatul.cheatutils.scripting.workspace.ScriptSaveResult;
import com.zergatul.cheatutils.scripting.workspace.ScriptWorkspace;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.util.Locale;

/**
 * Checks Aim Assist target selection through the target lock.
 * By default only players are targets, so a zombie and a cow in front of the player are ignored.
 * An events script filter from {@code events.modules.aimAssist.addTargetFilter} replaces the default,
 * and saving an empty events script removes it again.
 */
public class AimAssistGameTest implements FabricClientGameTest {

    private static final String FILTER_SCRIPT =
            "events.modules.aimAssist.addTargetFilter(id => game.entities.getType(id) == \"minecraft:zombie\");";

    private ClientGameTestContext context;

    @Override
    public void runTest(ClientGameTestContext context) {
        this.context = context;
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        Config config = context.computeOnClient(mc -> ConfigStore.instance.getConfig());
        String previousEvents = context.computeOnClient(mc -> config.eventsScriptingConfig.code);

        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();

            diagnostics.step("spawn targets", () -> {
                Vec3 pos = world.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().get(0).position());
                world.getServer().runCommand(String.format(Locale.ROOT, "summon cow %.2f %.2f %.2f {NoAI:1b}", pos.x + 1, pos.y, pos.z + 5));
                world.getServer().runCommand(String.format(Locale.ROOT, "summon zombie %.2f %.2f %.2f {NoAI:1b}", pos.x - 4, pos.y, pos.z + 5));
                context.waitFor(mc -> mc.level.getEntitiesOfClass(Zombie.class, mc.player.getBoundingBox().inflate(10)).size() == 1
                        && mc.level.getEntitiesOfClass(Cow.class, mc.player.getBoundingBox().inflate(10)).size() == 1, 100);
                context.getInput().lookAt(0, 0);
            });

            diagnostics.step("default targets only players", () -> {
                Entity target = lockTarget();
                diagnostics.record("defaultTarget", String.valueOf(target));
                if (target != null) {
                    throw new AssertionError("Default Aim Assist targeted " + target);
                }
            });

            diagnostics.step("events script filter selects zombie", () -> {
                ScriptSaveResult result = context.computeOnClient(mc -> ScriptWorkspace.INSTANCE.get(ScriptType.EVENTS).save(null, FILTER_SCRIPT));
                if (!result.isSuccess()) {
                    throw new AssertionError("Events script failed to compile: " + result.getDiagnostics());
                }
                context.waitTicks(2);
                Entity target = lockTarget();
                diagnostics.record("filteredTarget", String.valueOf(target));
                if (!(target instanceof Zombie)) {
                    throw new AssertionError("Expected zombie target, got " + target);
                }
            });

            diagnostics.step("empty events script clears filter", () -> {
                context.runOnClient(mc -> ScriptWorkspace.INSTANCE.get(ScriptType.EVENTS).save(null, ""));
                context.waitTicks(2);
                Entity target = lockTarget();
                diagnostics.record("clearedTarget", String.valueOf(target));
                if (target != null) {
                    throw new AssertionError("Filter was not cleared, target " + target);
                }
            });
        } finally {
            context.runOnClient(mc -> {
                AimAssist.instance.disableTargetLock();
                ScriptWorkspace.INSTANCE.get(ScriptType.EVENTS).save(null, previousEvents);
            });
        }
    }

    private Entity lockTarget() {
        context.runOnClient(mc -> AimAssist.instance.enableTargetLock());
        context.waitTicks(3);
        Entity target = context.computeOnClient(mc -> readTargetLockEntity());
        context.runOnClient(mc -> AimAssist.instance.disableTargetLock());
        return target;
    }

    private static Entity readTargetLockEntity() {
        try {
            Field field = AimAssist.class.getDeclaredField("targetLockEntity");
            field.setAccessible(true);
            return (Entity) field.get(AimAssist.instance);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }
}
