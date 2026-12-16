package com.zergatul.cheatutils.configs;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.configs.modules.CrystalAuraConfig;
import com.zergatul.cheatutils.configs.utility.AimMode;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.configs.utility.RangeMode;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class CrystalAuraConfigMigrationTests {

    private static final String[] OLD_FIELDS = { "autoRotate", "placeRange", "placeDelay", "airPlace", "hotbarSwitchMode", "placeSupportDelay", "breakRange" };

    @BeforeAll
    public static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void convertsOldConfigAndPreservesOtherValues() {
        JsonObject root = migrate("""
                {"crystalAuraConfig":{
                    "enabled":true,"minTargetDamage":7.0,"maxSelfDamage":5.0,"hotbarSwitchMode":"NORMAL",
                    "pauseOnItemUse":false,"pauseOnMining":false,"autoRotate":true,"autoPlace":true,"placeRange":5.5,
                    "placeDelay":3,"autoPlaceSupport":false,"airPlace":true,"placeSupportDelay":4,"autoBreak":true,
                    "breakRange":3.5,"breakDelay":2,"fastBreak":false,"crystalAge":3}}
                """);

        JsonObject json = root.getAsJsonObject("crystalAuraConfig");
        for (String field : OLD_FIELDS) {
            assertFalse(json.has(field), field);
        }

        CrystalAuraConfig config = parse(root);
        assertTrue(config.enabled());
        assertEquals(7, config.minTargetDamage());
        assertEquals(5, config.maxSelfDamage());
        assertFalse(config.pauseOnItemUse());
        assertFalse(config.pauseOnMining());
        assertTrue(config.autoPlace());
        assertFalse(config.autoPlaceSupport());
        assertTrue(config.autoBreak());
        assertEquals(2, config.breakDelay());
        assertFalse(config.fastBreak());
        assertEquals(3, config.crystalAge());

        InteractionConfig place = config.place();
        assertEquals(AimMode.INSTANT, place.aimMode());
        assertEquals(RangeMode.STATIC, place.rangeMode());
        assertEquals(5.5, place.staticRange());
        assertEquals(3, place.actionIntervalTicks());
        assertTrue(place.attachToAir());
        assertFalse(place.keepSelectedSlot());
        assertEquals(ImmutableList.<Integer>empty(), place.inventoryTransferSlots());

        InteractionConfig attack = config.attack();
        assertEquals(AimMode.INSTANT, attack.aimMode());
        assertEquals(RangeMode.STATIC, attack.rangeMode());
        assertEquals(3.5, attack.staticRange());

        assertEquals(root, migrate(root.deepCopy()));
    }

    @Test
    public void missingFieldsUseOldDefaults() {
        CrystalAuraConfig config = parse(migrate("""
                {"crystalAuraConfig":{"enabled":true}}
                """));

        assertTrue(config.enabled());
        InteractionConfig place = config.place();
        assertEquals(AimMode.NONE, place.aimMode());
        assertEquals(RangeMode.STATIC, place.rangeMode());
        assertEquals(4.5, place.staticRange());
        assertEquals(1, place.actionIntervalTicks());
        assertFalse(place.attachToAir());
        assertTrue(place.keepSelectedSlot());
        assertEquals(ImmutableList.<Integer>empty(), place.inventoryTransferSlots());

        InteractionConfig attack = config.attack();
        assertEquals(AimMode.NONE, attack.aimMode());
        assertEquals(RangeMode.STATIC, attack.rangeMode());
        assertEquals(4.5, attack.staticRange());
    }

    @Test
    public void placeDelayBecomesActionInterval() {
        // old countdown was decremented before placement in the same tick, so 0 and 1 both placed every tick
        assertEquals(1, migratePlaceDelay(0));
        assertEquals(1, migratePlaceDelay(1));
        assertEquals(5, migratePlaceDelay(5));
        // old config clamped delay to 20
        assertEquals(20, migratePlaceDelay(50));
        assertEquals(1, migratePlaceDelay(-3));
    }

    @Test
    public void hotbarSwitchModeBecomesKeepSelectedSlot() {
        assertTrue(migrateKeepSelectedSlot("\"SILENT\""));
        assertFalse(migrateKeepSelectedSlot("\"NORMAL\""));
        // old config replaced unknown mode with silent
        assertTrue(migrateKeepSelectedSlot("\"FAST\""));
        assertTrue(migrateKeepSelectedSlot("null"));
    }

    @Test
    public void unexpectedValuesFallBackToOldDefaults() {
        CrystalAuraConfig config = parse(migrate("""
                {"crystalAuraConfig":{"autoRotate":"yes","placeRange":"far","breakRange":[],"placeDelay":"slow","airPlace":1}}
                """));

        assertEquals(AimMode.NONE, config.place().aimMode());
        assertEquals(4.5, config.place().staticRange());
        assertEquals(1, config.place().actionIntervalTicks());
        assertFalse(config.place().attachToAir());
        assertEquals(AimMode.NONE, config.attack().aimMode());
        assertEquals(4.5, config.attack().staticRange());

        assertEquals(JsonParser.parseString("{\"crystalAuraConfig\":null}"), migrate("{\"crystalAuraConfig\":null}"));
    }

    @Test
    public void currentFormatIsUnchanged() {
        JsonObject root = JsonParser.parseString("""
                {"crystalAuraConfig":{"enabled":true,"place":{"aimMode":"CONTINUOUS_SILENT","keepSelectedSlot":true},"attack":{"rangeMode":"VANILLA"},"breakDelay":1}}
                """).getAsJsonObject();

        assertEquals(root, migrate(root.deepCopy()));
    }

    @Test
    public void newConfigDefaults() {
        CrystalAuraConfig config = CrystalAuraConfig.defaults();
        assertEquals(InteractionConfig.defaults(), config.place());
        assertEquals(InteractionConfig.defaults(), config.attack());
        assertFalse(config.place().keepSelectedSlot());
    }

    private double migratePlaceDelay(int delay) {
        return parse(migrate("{\"crystalAuraConfig\":{\"placeDelay\":" + delay + "}}")).place().actionIntervalTicks();
    }

    private boolean migrateKeepSelectedSlot(String mode) {
        return parse(migrate("{\"crystalAuraConfig\":{\"hotbarSwitchMode\":" + mode + "}}")).place().keepSelectedSlot();
    }

    private CrystalAuraConfig parse(JsonObject root) {
        return ConfigStore.INSTANCE.gson.fromJson(root.get("crystalAuraConfig"), CrystalAuraConfig.class);
    }

    private JsonObject migrate(String json) {
        return migrate(JsonParser.parseString(json).getAsJsonObject());
    }

    private JsonObject migrate(JsonObject root) {
        Migrations.run(root);
        return root;
    }
}