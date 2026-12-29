package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.configs.modules.FullBrightConfig;
import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.modules.visuals.FullBright;
import net.minecraft.client.gui.screens.TitleScreen;

/** Tests run in alphabetical order. {@link FrameworkGameTest} runs before this one and leaves temporary state behind. */
public class FrameworkIsolationGameTest implements ClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        context.runOnClient(mc -> {
            check(mc.level == null && mc.getSingleplayerServer() == null, "world is open");
            check(mc.gui.screen() instanceof TitleScreen, "not on the title screen");
            check(!mc.options.keyUp.isDown(), "key is still pressed");
            check(mc.options.fov().get() == 70, "FOV is " + mc.options.fov().get());
            check(FullBright.INSTANCE.getSettings().get().equals(FullBrightConfig.defaults()), "module settings are not restored");
        });
        context.waitTick();
        float deltaTicks = context.computeOnClient(mc -> mc.getDeltaTracker().getGameTimeDeltaTicks());
        check(deltaTicks == 1, "last frame took " + deltaTicks + " ticks");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}