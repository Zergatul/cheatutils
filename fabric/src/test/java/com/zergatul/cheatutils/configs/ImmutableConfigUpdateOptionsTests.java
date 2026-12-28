package com.zergatul.cheatutils.configs;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.zergatul.cheatutils.configs.adapters.ColorTypeAdapter;
import com.zergatul.cheatutils.configs.adapters.ImmutableConfigAdapterFactory;
import com.zergatul.cheatutils.configs.modules.EntityEspEntry;
import com.zergatul.cheatutils.configs.modules.EventsScriptingConfig;
import com.zergatul.cheatutils.configs.modules.VillagerRollerConfig;
import com.zergatul.cheatutils.configs.utility.AimMode;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import org.junit.jupiter.api.Test;

import java.awt.Color;

import static org.junit.jupiter.api.Assertions.*;

public class ImmutableConfigUpdateOptionsTests {

    @Test
    public void entityOutlineDefaultsAndOptionsPreserveScript() {
        Gson gson = new GsonBuilder()
                .registerTypeAdapterFactory(new ImmutableConfigAdapterFactory())
                .registerTypeAdapter(Color.class, new ColorTypeAdapter())
                .create();
        EntityEspEntry entry = gson.fromJson("""
                {"outlineMethod":1,"outlineMaxDistance":72,"code":"working script"}
                """, EntityEspEntry.class);
        assertEquals(1, entry.outlineWidth());
        assertEquals(EntityEspEntry.OutlineAlignment.INSIDE, entry.outlineAlignment());

        var json = gson.toJsonTree(entry).getAsJsonObject();
        json.addProperty("outlineWidth", 2.5);
        json.addProperty("outlineAlignment", "OUTSIDE");
        json.addProperty("code", "stale script");
        EntityEspEntry updated = entry.withOptions(gson.fromJson(json, EntityEspEntry.UpdateOptions.class));
        assertEquals(entry.withOutlineWidth(2.5).withOutlineAlignment(EntityEspEntry.OutlineAlignment.OUTSIDE), updated);
        assertEquals(updated, gson.fromJson(gson.toJson(updated), EntityEspEntry.class));
    }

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