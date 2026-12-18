package com.zergatul.cheatutils.configs;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.configs.modules.BlockAutomationConfig;
import com.zergatul.cheatutils.configs.utility.AimMode;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.configs.utility.RangeMode;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class BlockAutomationConfigMigrationTests {

    @BeforeAll
    public static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void convertsLegacyConfigAndPreservesSettings() {
        // format of the record based config, right before settings were moved into InteractionConfig
        JsonObject root = migrate("""
                {"blockAutomationConfig":{"enabled":true,"maxRange":4.0,"autoSelectSlots":[3,8,9],"attachToAir":true,
                    "useShift":true,"placementRate":2.5,"autoRotate":true,"debugMode":true,
                    "code":"blockAutomation.breakBlock();"}}
                """);

        JsonObject json = root.getAsJsonObject("blockAutomationConfig");
        for (String field : new String[] { "maxRange", "autoSelectSlots", "attachToAir", "useShift", "placementRate", "autoRotate", "debugMode" }) {
            assertFalse(json.has(field), field);
        }

        BlockAutomationConfig config = ConfigStore.INSTANCE.gson.fromJson(json, BlockAutomationConfig.class);
        assertTrue(config.enabled());
        assertEquals("blockAutomation.breakBlock();", config.code());

        InteractionConfig interaction = config.interaction();
        assertEquals(AimMode.INSTANT, interaction.aimMode());
        assertEquals(RangeMode.STATIC, interaction.rangeMode());
        assertEquals(4, interaction.staticRange());
        assertEquals(ImmutableList.<Integer>empty().add(3).add(8).add(9), interaction.inventoryTransferSlots());
        assertTrue(interaction.attachToAir());
        assertEquals(2.5, interaction.actionIntervalTicks());

        assertEquals(root, migrate(root.deepCopy()));
    }

    @Test
    public void convertsLegacyDefaults() {
        JsonObject root = migrate("""
                {"blockAutomationConfig":{"enabled":false,"maxRange":5.0,"autoSelectSlots":[9],"attachToAir":false,
                    "useShift":false,"placementRate":1.0,"autoRotate":false,"debugMode":false}}
                """);

        BlockAutomationConfig config = ConfigStore.INSTANCE.gson.fromJson(root.get("blockAutomationConfig"), BlockAutomationConfig.class);
        assertFalse(config.enabled());
        assertNull(config.code());

        InteractionConfig interaction = config.interaction();
        assertEquals(AimMode.NONE, interaction.aimMode());
        assertEquals(RangeMode.STATIC, interaction.rangeMode());
        assertEquals(5, interaction.staticRange());
        assertEquals(ImmutableList.<Integer>empty().add(9), interaction.inventoryTransferSlots());
        assertFalse(interaction.attachToAir());
        assertEquals(1, interaction.actionIntervalTicks());
    }

    @Test
    public void currentFormatIsUnchanged() {
        JsonObject root = JsonParser.parseString("""
                {"blockAutomationConfig":{"enabled":true,"interaction":{"aimMode":"CONTINUOUS_SILENT","rangeMode":"VANILLA",
                    "inventoryTransferSlots":[1],"actionIntervalTicks":3.0},"code":"x"}}
                """).getAsJsonObject();

        assertEquals(root, migrate(root.deepCopy()));
    }

    @Test
    public void unexpectedLegacyValuesFallBackToDefaults() {
        JsonObject root = migrate("""
                {"blockAutomationConfig":{"maxRange":"far","autoSelectSlots":"9","attachToAir":1,"placementRate":null,
                    "autoRotate":"yes"}}
                """);

        InteractionConfig interaction = ConfigStore.INSTANCE.gson.fromJson(root.get("blockAutomationConfig"), BlockAutomationConfig.class).interaction();
        assertEquals(AimMode.NONE, interaction.aimMode());
        assertEquals(RangeMode.STATIC, interaction.rangeMode());
        assertEquals(5, interaction.staticRange());
        assertEquals(InteractionConfig.defaults().inventoryTransferSlots(), interaction.inventoryTransferSlots());
        assertFalse(interaction.attachToAir());
        assertEquals(1, interaction.actionIntervalTicks());

        assertEquals(JsonParser.parseString("{\"blockAutomationConfig\":null}"), migrate("{\"blockAutomationConfig\":null}"));
    }

    @Test
    public void migratesFromPreRecordKey() {
        // migration2 renames the key, then this migration converts the fields
        JsonObject root = migrate("""
                {"scriptedBlockPlacerConfig":{"enabled":true,"maxRange":6.0,"autoRotate":true}}
                """);

        assertFalse(root.has("scriptedBlockPlacerConfig"));
        InteractionConfig interaction = ConfigStore.INSTANCE.gson.fromJson(root.get("blockAutomationConfig"), BlockAutomationConfig.class).interaction();
        assertEquals(AimMode.INSTANT, interaction.aimMode());
        assertEquals(6, interaction.staticRange());
    }

    private JsonObject migrate(String json) {
        return migrate(JsonParser.parseString(json).getAsJsonObject());
    }

    private JsonObject migrate(JsonObject root) {
        Migrations.run(root);
        return root;
    }
}