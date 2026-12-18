package com.zergatul.cheatutils.configs;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.zergatul.cheatutils.configs.modules.VillagerRollerConfig;
import com.zergatul.cheatutils.configs.utility.AimMode;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.configs.utility.RangeMode;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class VillagerRollerConfigMigrationTests {

    @BeforeAll
    public static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void convertsAutoRotateAndPreservesCode() {
        JsonObject root = migrate("""
                {"villagerRollerConfig":{"autoRotate":true,"code":"villagerRoller.stop();"}}
                """);

        JsonObject json = root.getAsJsonObject("villagerRollerConfig");
        assertFalse(json.has("autoRotate"));

        VillagerRollerConfig config = ConfigStore.INSTANCE.gson.fromJson(json, VillagerRollerConfig.class);
        assertEquals("villagerRoller.stop();", config.code());

        InteractionConfig interaction = config.interaction();
        assertEquals(AimMode.INSTANT, interaction.aimMode());
        assertEquals(RangeMode.VANILLA, interaction.rangeMode());
        assertEquals(InteractionConfig.defaults().inventoryTransferSlots(), interaction.inventoryTransferSlots());
        assertEquals(1, interaction.actionIntervalTicks());

        assertEquals(root, migrate(root.deepCopy()));
    }

    @Test
    public void convertsDisabledAutoRotate() {
        JsonObject root = migrate("""
                {"villagerRollerConfig":{"autoRotate":false,"code":null}}
                """);

        VillagerRollerConfig config = ConfigStore.INSTANCE.gson.fromJson(root.get("villagerRollerConfig"), VillagerRollerConfig.class);
        assertNull(config.code());
        assertEquals(AimMode.NONE, config.interaction().aimMode());
    }

    @Test
    public void unexpectedValueFallsBackToDefault() {
        JsonObject root = migrate("""
                {"villagerRollerConfig":{"autoRotate":"yes"}}
                """);

        VillagerRollerConfig config = ConfigStore.INSTANCE.gson.fromJson(root.get("villagerRollerConfig"), VillagerRollerConfig.class);
        assertEquals(AimMode.NONE, config.interaction().aimMode());

        assertEquals(JsonParser.parseString("{\"villagerRollerConfig\":null}"), migrate("{\"villagerRollerConfig\":null}"));
    }

    @Test
    public void currentFormatIsUnchanged() {
        JsonObject root = JsonParser.parseString("""
                {"villagerRollerConfig":{"interaction":{"aimMode":"CONTINUOUS_VISIBLE","rangeMode":"STATIC","staticRange":3.0},"code":"x"}}
                """).getAsJsonObject();

        assertEquals(root, migrate(root.deepCopy()));
    }

    @Test
    public void configWithoutAutoRotateUsesDefaults() {
        // before Auto Rotate was added, config had only code
        JsonObject root = JsonParser.parseString("""
                {"villagerRollerConfig":{"code":"x"}}
                """).getAsJsonObject();

        assertEquals(root, migrate(root.deepCopy()));
        VillagerRollerConfig config = ConfigStore.INSTANCE.gson.fromJson(root.get("villagerRollerConfig"), VillagerRollerConfig.class);
        assertEquals(InteractionConfig.defaults(), config.interaction());
    }

    private JsonObject migrate(String json) {
        return migrate(JsonParser.parseString(json).getAsJsonObject());
    }

    private JsonObject migrate(JsonObject root) {
        Migrations.run(root);
        return root;
    }
}