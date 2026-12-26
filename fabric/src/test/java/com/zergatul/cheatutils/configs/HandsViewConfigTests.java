package com.zergatul.cheatutils.configs;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.zergatul.cheatutils.configs.adapters.ImmutableConfigAdapterFactory;
import com.zergatul.cheatutils.configs.adapters.Vec3TypeAdapter;
import com.zergatul.cheatutils.configs.modules.HandsViewConfig;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class HandsViewConfigTests {

    private final Gson gson = new GsonBuilder()
            .registerTypeAdapterFactory(new ImmutableConfigAdapterFactory())
            .registerTypeAdapter(Vec3.class, new Vec3TypeAdapter())
            .create();

    @Test
    public void vectorsUseXyzNames() {
        // web UI reads x, y and z, Fabric production would have intermediary field names without the adapter
        HandsViewConfig config = HandsViewConfig.defaults().withArmsShift(new Vec3(0.5, -0.25, 1));
        JsonObject json = JsonParser.parseString(gson.toJson(config)).getAsJsonObject();
        JsonObject shift = json.getAsJsonObject("armsShift");
        assertEquals(3, shift.size());
        assertEquals(0.5, shift.get("x").getAsDouble());
        assertEquals(-0.25, shift.get("y").getAsDouble());
        assertEquals(1, shift.get("z").getAsDouble());
        assertEquals(config, gson.fromJson(json, HandsViewConfig.class));
    }

    @Test
    public void missingAndPartialVectorsLoad() {
        // web UI number inputs can send strings
        HandsViewConfig config = gson.fromJson("""
                {"enabled":true,"armsScale":{"x":"2","y":1},"itemsShift":null}
                """, HandsViewConfig.class);
        assertTrue(config.enabled());
        assertEquals(new Vec3(2, 1, 0), config.armsScale());
        assertEquals(HandsViewConfig.defaults().itemsShift(), config.itemsShift());
        assertEquals(HandsViewConfig.defaults().armsShift(), config.armsShift());
    }
}