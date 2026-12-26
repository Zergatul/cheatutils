package com.zergatul.cheatutils.configs;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.zergatul.cheatutils.configs.modules.*;
import com.zergatul.cheatutils.configs.utility.FontConfig;
import com.zergatul.cheatutils.font.FontRendererType;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Fields from old versions for 1.20.1 */
public class LegacyConfigMigrationTests {

    @BeforeAll
    public static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void fontSettingsKeepOldRenderer() {
        JsonObject root = migrate("""
                {
                  "worldMarkersConfig": { "enabled": true, "entries": [], "fontSize": 20, "antiAliasing": true, "borderWidth": 2 },
                  "entityTitleConfig": { "fontSize": 14, "antiAliasing": false, "enchFontSize": 10, "enchAntiAliasing": true }
                }
                """);

        WorldMarkersConfig markers = read(root, "worldMarkersConfig", WorldMarkersConfig.class);
        assertTrue(markers.enabled());
        assertEquals(2, markers.borderWidth());
        assertFont(markers.font(), 20, true);

        EntityTitleConfig title = read(root, "entityTitleConfig", EntityTitleConfig.class);
        assertFont(title.titleFont(), 14, false);
        assertFont(title.enchantmentFont(), 10, true);
        assertEquals(EntityTitleConfig.defaults().hpPrefix(), title.hpPrefix());
    }

    @Test
    public void currentFontSettingsAreUnchanged() {
        WorldMarkersConfig config = WorldMarkersConfig.defaults().withFont(FontConfig.defaults());
        JsonObject root = new JsonObject();
        root.add("worldMarkersConfig", ConfigStore.INSTANCE.gson.toJsonTree(config));
        Migrations.run(root);
        assertEquals(config, read(root, "worldMarkersConfig", WorldMarkersConfig.class));
    }

    @Test
    public void autoAttackExtraTicksBecomeRange() {
        JsonObject root = migrate("{\"autoAttackConfig\":{\"enabled\":true,\"extraTicks\":3.6}}");
        AutoAttackConfig config = read(root, "autoAttackConfig", AutoAttackConfig.class);
        assertTrue(config.enabled());
        assertEquals(4, config.extraTicksMin());
        assertEquals(4, config.extraTicksMax());
    }

    @Test
    public void schematicaGhostBlocksSettingIsPreserved() {
        JsonObject root = migrate("""
                {"schematicaConfig":{"enabled":true,"showMissingBlockGhosts":false,"missingBlockGhostsMaxDistance":42,"autoBuild":true,"maxRange":8}}
                """);
        SchematicaConfig config = read(root, "schematicaConfig", SchematicaConfig.class);
        assertTrue(config.enabled());
        assertTrue(config.autoBuild());
        assertFalse(config.renderBlocks());
        assertEquals(8, config.place().staticRange());
    }

    @Test
    public void blockEspEntriesBecomeGroupsWithBoundingBox() {
        JsonObject root = migrate("""
                {
                  "blocks": {
                    "configs": [
                      {
                        "block": "minecraft:stone",
                        "enabled": true,
                        "drawTracers": true,
                        "tracerColor": -65536,
                        "drawOutline": true,
                        "outlineColor": -16711936,
                        "maxDistance": 123,
                        "tracerMaxDistance": 45,
                        "outlineMaxDistance": 67
                      },
                      { "blocks": [ "minecraft:stone", "minecraft:dirt" ], "maxDistance": 80 }
                    ]
                  }
                }
                """);

        BlockEspConfig config = read(root, "blockEspConfig", BlockEspConfig.class);
        assertEquals(2, config.entries().size());

        BlockEspEntry stone = config.entries().get(0);
        assertEquals(List.of(Blocks.STONE), stone.blocks().stream().toList());
        assertTrue(stone.enabled());
        assertTrue(stone.drawTracers());
        assertTrue(stone.drawBoundingBox());
        assertFalse(stone.drawOverlay());
        assertEquals(1, stone.tracerWidth());
        assertEquals(1, stone.boundingBoxWidth());
        assertEquals(Color.RED, stone.tracerColor());
        assertEquals(Color.GREEN, stone.boundingBoxColor());
        assertEquals(123, stone.maxDistance());
        assertEquals(45, stone.tracerMaxDistance());
        assertEquals(67, stone.boundingBoxMaxDistance());

        // block can be only in one group
        assertEquals(List.of(Blocks.DIRT), config.entries().get(1).blocks().stream().toList());
    }

    @Test
    public void entityEspGlowBecomesOutline() {
        JsonObject root = migrate("""
                {
                  "entities": {
                    "configs": [
                      {
                        "clazz": "net.minecraft.world.entity.monster.Zombie",
                        "enabled": true,
                        "drawTracers": true,
                        "tracerColor": -65536,
                        "drawOutline": true,
                        "outlineColor": -16711936,
                        "outlineMaxDistance": 67,
                        "glow": true,
                        "glowColor": -16776961,
                        "glowMaxDistance": 89,
                        "maxDistance": 123,
                        "tracerMaxDistance": 45,
                        "drawTitles": true,
                        "showHp": true
                      },
                      { "clazz": "missing.mod.RemovedEntity", "maxDistance": 100 }
                    ]
                  }
                }
                """);

        // class from removed mod is dropped
        EntityEspConfig config = read(root, "entityEspConfig", EntityEspConfig.class);
        assertEquals(1, config.entries().size());

        EntityEspEntry zombie = config.entries().get(0);
        assertEquals(Zombie.class, zombie.type());
        assertTrue(zombie.enabled());
        assertTrue(zombie.drawTracers());
        assertTrue(zombie.drawBoundingBox());
        assertTrue(zombie.drawOutline());
        assertFalse(zombie.drawOverlay());
        assertTrue(zombie.drawTitles());
        assertTrue(zombie.showHp());
        assertEquals(Color.RED, zombie.tracerColor());
        assertEquals(Color.GREEN, zombie.boundingBoxColor());
        assertEquals(Color.BLUE, zombie.outlineColor());
        assertEquals(123, zombie.maxDistance());
        assertEquals(45, zombie.tracerMaxDistance());
        assertEquals(67, zombie.boundingBoxMaxDistance());
        assertEquals(89, zombie.outlineMaxDistance());
    }

    private static void assertFont(FontConfig font, double size, boolean antiAliasing) {
        assertEquals(FontRendererType.AWT, font.renderer());
        assertEquals("Consolas", font.face());
        assertEquals(size, font.size());
        assertEquals(antiAliasing, font.antiAliasing());
        assertEquals(FontConfig.defaults().shadowOffsetX(), font.shadowOffsetX());
    }

    private static JsonObject migrate(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        Migrations.run(root);
        JsonObject copy = root.deepCopy();
        Migrations.run(root);
        assertEquals(copy, root);
        return root;
    }

    private static <T> T read(JsonObject root, String name, Class<T> type) {
        return ConfigStore.INSTANCE.gson.fromJson(root.get(name), type);
    }
}
