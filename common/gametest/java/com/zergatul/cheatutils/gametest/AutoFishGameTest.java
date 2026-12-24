package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.AutoFishConfig;
import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.automation.AutoFish;
import net.minecraft.world.item.Items;

/** Nothing bites on the ground, so Auto Fish should pull the bobber in after the idle timeout, and cast again after 0.5 seconds. */
public class AutoFishGameTest implements ClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<AutoFishConfig> settings = AutoFish.INSTANCE.getSettings();
        AutoFishConfig previous = settings.get();

        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            world.getServer().runCommand("give @a minecraft:fishing_rod");
            context.waitFor(mc -> mc.player.getMainHandItem().is(Items.FISHING_ROD));

            diagnostics.step("cast", () -> {
                context.getInput().lookAt(0, 0);
                context.getInput().pressKey(options -> options.keyUse);
                context.waitFor(mc -> mc.player.fishing != null);
            });

            diagnostics.step("pull in after idle timeout", () -> {
                context.runOnClient(mc -> settings.update(c -> c.withEnabled(true).withAutoRestartOnIdle(true).withIdleTimeout(5)));
                int ticks = context.waitFor(mc -> mc.player.fishing == null);
                diagnostics.record("idleTicks", ticks);
                // only full seconds above the timeout count, so it is 6 seconds
                check(ticks >= 120 && ticks <= 125, "bobber was pulled in after " + ticks + " ticks");
            });

            diagnostics.step("cast again", () -> {
                int ticks = context.waitFor(mc -> mc.player.fishing != null);
                diagnostics.record("delayTicks", ticks);
                check(ticks >= 9 && ticks <= 13, "rod was cast after " + ticks + " ticks");
            });
        } finally {
            context.runOnClient(mc -> settings.set(previous));
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}