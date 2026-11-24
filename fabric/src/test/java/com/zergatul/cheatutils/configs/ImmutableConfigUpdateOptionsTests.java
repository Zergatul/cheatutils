package com.zergatul.cheatutils.configs;

import com.google.gson.Gson;
import com.zergatul.cheatutils.configs.modules.EventsScriptingConfig;
import com.zergatul.cheatutils.configs.modules.VillagerRollerConfig;
import com.zergatul.cheatutils.configs.utility.AimMode;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class ImmutableConfigUpdateOptionsTests {

    @Test
    public void villagerOptionsPreserveTheLatestCode() {
        VillagerRollerConfig original = VillagerRollerConfig.defaults().withCode("old code");
        VillagerRollerConfig updated = original.withCode("new code")
                .withOptions(new VillagerRollerConfig.UpdateOptions(InteractionConfig.defaults().withAimMode(AimMode.INSTANT)));

        assertEquals(AimMode.INSTANT, updated.interaction().aimMode());
        assertEquals("new code", updated.code());
        assertEquals(AimMode.NONE, original.interaction().aimMode());
        assertEquals("old code", original.code());
    }

    @Test
    public void eventsOptionsAndCodePreserveEachOtherInEitherOrder() {
        EventsScriptingConfig original = EventsScriptingConfig.defaults().withCode("old code");
        EventsScriptingConfig.UpdateOptions options = new EventsScriptingConfig.UpdateOptions(true);

        EventsScriptingConfig first = original.withOptions(options).withCode("new code");
        EventsScriptingConfig second = original.withCode("new code").withOptions(options);

        assertEquals(first, second);
        assertTrue(first.enabled());
        assertEquals("new code", first.code());
    }

    @Test
    public void optionsJsonCannotSupplyCode() {
        VillagerRollerConfig.UpdateOptions options = new Gson().fromJson(
                "{\"interaction\":{\"aimMode\":\"INSTANT\"},\"code\":\"uncompiled code\"}",
                VillagerRollerConfig.UpdateOptions.class);
        VillagerRollerConfig updated = VillagerRollerConfig.defaults().withCode("compiled code").withOptions(options);

        assertEquals(AimMode.INSTANT, updated.interaction().aimMode());
        assertEquals("compiled code", updated.code());
    }
}