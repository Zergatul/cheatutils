package com.zergatul.cheatutils.configs;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.configs.modules.SchematicaConfig;
import com.zergatul.cheatutils.configs.utility.AimMode;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.configs.utility.RangeMode;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class SchematicaConfigMigrationTests {

    @BeforeAll
    public static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void convertsLegacyConfigAndPreservesSettings() {
        // format of the record based config, right before placement settings were moved
        JsonObject root = migrate("""
                {"schematicaConfig":{"enabled":true,"maxRange":4.0,"autoSelectSlots":[3,8,9],"attachToAir":true,
                    "useShift":true,"placementRate":2.5,"autoRotate":true,"renderBlocks":false,"shadeBlocks":true,
                    "showMissingBlockTracers":true,"missingBlockTracersMaxDistance":40.0,"showMissingBlockCubes":true,
                    "missingBlockCubesMaxDistance":100.0,"showWrongBlockTracers":false,"wrongBlockTracersMaxDistance":10.0,
                    "showWrongBlockCubes":true,"wrongBlockCubesMaxDistance":20.0,"replaceableAsAir":true,
                    "airAlwaysValid":false,"autoBuild":true}}
                """);

        JsonObject json = root.getAsJsonObject("schematicaConfig");
        for (String field : new String[] { "maxRange", "autoSelectSlots", "attachToAir", "useShift", "placementRate", "autoRotate" }) {
            assertFalse(json.has(field), field);
        }

        SchematicaConfig config = ConfigStore.INSTANCE.gson.fromJson(json, SchematicaConfig.class);
        assertTrue(config.enabled());
        assertFalse(config.renderBlocks());
        assertTrue(config.showMissingBlockTracers());
        assertEquals(40, config.missingBlockTracersMaxDistance());
        assertTrue(config.showWrongBlockCubes());
        assertEquals(20, config.wrongBlockCubesMaxDistance());
        assertTrue(config.replaceableAsAir());
        assertTrue(config.autoBuild());

        InteractionConfig place = config.place();
        assertEquals(AimMode.INSTANT, place.aimMode());
        assertEquals(RangeMode.STATIC, place.rangeMode());
        assertEquals(4, place.staticRange());
        assertEquals(ImmutableList.<Integer>empty().add(3).add(8).add(9), place.inventoryTransferSlots());
        assertTrue(place.attachToAir());
        assertEquals(2.5, place.actionIntervalTicks());

        assertEquals(root, migrate(root.deepCopy()));
    }

    @Test
    public void convertsLegacyDefaults() {
        JsonObject root = migrate("""
                {"schematicaConfig":{"enabled":false,"maxRange":5.0,"autoSelectSlots":[9],"attachToAir":false,
                    "useShift":false,"placementRate":1.0,"autoRotate":false}}
                """);

        InteractionConfig place = ConfigStore.INSTANCE.gson.fromJson(root.get("schematicaConfig"), SchematicaConfig.class).place();
        assertEquals(AimMode.NONE, place.aimMode());
        assertEquals(RangeMode.STATIC, place.rangeMode());
        assertEquals(5, place.staticRange());
        assertEquals(ImmutableList.<Integer>empty().add(9), place.inventoryTransferSlots());
        assertFalse(place.attachToAir());
        assertEquals(1, place.actionIntervalTicks());
    }

    @Test
    public void currentFormatIsUnchanged() {
        JsonObject root = JsonParser.parseString("""
                {"schematicaConfig":{"enabled":true,"place":{"aimMode":"CONTINUOUS_SILENT","rangeMode":"VANILLA",
                    "inventoryTransferSlots":[1],"actionIntervalTicks":3.0},"autoBuild":true}}
                """).getAsJsonObject();

        assertEquals(root, migrate(root.deepCopy()));
    }

    @Test
    public void unexpectedLegacyValuesFallBackToDefaults() {
        JsonObject root = migrate("""
                {"schematicaConfig":{"maxRange":"far","autoSelectSlots":"9","attachToAir":1,"placementRate":null,
                    "autoRotate":"yes"}}
                """);

        InteractionConfig place = ConfigStore.INSTANCE.gson.fromJson(root.get("schematicaConfig"), SchematicaConfig.class).place();
        assertEquals(AimMode.NONE, place.aimMode());
        assertEquals(RangeMode.STATIC, place.rangeMode());
        assertEquals(5, place.staticRange());
        assertEquals(InteractionConfig.defaults().inventoryTransferSlots(), place.inventoryTransferSlots());
        assertFalse(place.attachToAir());
        assertEquals(1, place.actionIntervalTicks());

        assertEquals(JsonParser.parseString("{}"), migrate("{}"));
        assertEquals(JsonParser.parseString("{\"schematicaConfig\":null}"), migrate("{\"schematicaConfig\":null}"));
    }

    private JsonObject migrate(String json) {
        return migrate(JsonParser.parseString(json).getAsJsonObject());
    }

    private JsonObject migrate(JsonObject root) {
        Migrations.run(root);
        return root;
    }
}