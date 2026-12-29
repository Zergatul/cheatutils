package com.zergatul.cheatutils.configs;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.zergatul.cheatutils.configs.modules.FlyHackConfig;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class FlyHackConfigMigrationTests {

    @BeforeAll
    public static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void convertsOnlyActiveSpeedOverrides() {
        var custom = migrate("{\"overrideFlyingSpeed\":true,\"flyingSpeed\":0.1}");
        assertEquals(21.77778, custom.speedBlocksPerSecond(), 0.0001);
        assertEquals(0.1f, custom.abilitySpeed(), 0.000001f);
        assertEquals(0.05f, migrate("{\"overrideFlyingSpeed\":false,\"flyingSpeed\":0.2}").abilitySpeed());
        assertEquals(0.05f, migrate("{}").abilitySpeed());
        assertEquals(0.1f, migrate("{\"flyingSpeed\":0.1}").abilitySpeed(), 0.000001f);
        assertEquals(15f, migrate("{\"speedBlocksPerSecond\":15,\"flyingSpeed\":0.1}").speedBlocksPerSecond());
    }

    @Test
    public void usesExtraMovementPacketsUnlessExplicitlyDisabled() {
        assertTrue(FlyHackConfig.defaults().sendExtraMovementPackets());
        assertTrue(migrate("{}").sendExtraMovementPackets());
        assertFalse(migrate("{\"sendExtraMovementPackets\":false}").sendExtraMovementPackets());
    }

    private FlyHackConfig migrate(String json) {
        JsonObject root = new JsonObject();
        JsonObject fly = JsonParser.parseString(json).getAsJsonObject();
        root.add("flyHackConfig", fly);
        Migrations.run(root);
        Migrations.run(root);
        assertFalse(fly.has("overrideFlyingSpeed"));
        assertFalse(fly.has("flyingSpeed"));
        return ConfigStore.INSTANCE.gson.fromJson(fly, FlyHackConfig.class);
    }

    @Test
    public void preservesLegacyBypassAndInterval() {
        JsonObject root = JsonParser.parseString("""
                {"flyHackConfig":{"vanillaAntiFlyBypass":true,"antiFlyInterval":57,"antiFlyDistance":0.08}}
                """).getAsJsonObject();
        Migrations.run(root);
        Migrations.run(root);
        JsonObject fly = root.getAsJsonObject("flyHackConfig");
        assertFalse(fly.has("vanillaAntiFlyBypass"));
        FlyHackConfig config = ConfigStore.INSTANCE.gson.fromJson(fly, FlyHackConfig.class);
        assertTrue(config.bypassesEnabled());
        assertTrue(config.sendExtraMovementPackets());
        assertEquals(FlyHackConfig.BypassMode.VANILLA_ANTI_FLY, config.bypassMode());
        assertEquals(57, config.antiFlyInterval());
        assertEquals(0.08, config.antiFlyDistance());
        assertEquals(10, config.serverJumpInterval());
    }
}