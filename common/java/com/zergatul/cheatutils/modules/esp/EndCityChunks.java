package com.zergatul.cheatutils.modules.esp;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.EndCityChunksConfig;
import com.zergatul.cheatutils.controllers.BlockEventsProcessor;
import com.zergatul.cheatutils.modules.utilities.RenderUtilities;
import com.zergatul.cheatutils.render.Color3dRenderer;
import com.zergatul.cheatutils.common.events.RenderWorldLastEvent;
import com.zergatul.cheatutils.web.WebApiRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

import java.util.concurrent.atomic.AtomicReferenceArray;

public class EndCityChunks {

    public static final EndCityChunks INSTANCE = new EndCityChunks();

    private final SettingHandle<EndCityChunksConfig> settings = Settings.get(EndCityChunksConfig.class);
    private final Minecraft mc = Minecraft.getInstance();

    private EndCityChunks() {
        Events.AfterRenderWorld.add(this::render);

        WebApiRegistry.INSTANCE.register("end-city-chunks", settings, EndCityChunksConfig.class);
    }

    public SettingHandle<EndCityChunksConfig> getSettings() {
        return settings;
    }

    private void render(RenderWorldLastEvent event) {
        EndCityChunksConfig config = settings.get();
        if (!EspGlobal.enabled || !config.enabled()) {
            return;
        }

        if (mc.player == null) {
            return;
        }

        if (mc.player.level().dimension() != Level.END) {
            return;
        }

        Color3dRenderer renderer = RenderUtilities.INSTANCE.getColor3dRenderer();
        renderer.begin();

        Vec3 view = event.getCamera().getPosition();

        AtomicReferenceArray<LevelChunk> chunks = BlockEventsProcessor.INSTANCE.getRawChunks();
        for (int i = 0; i < chunks.length(); i++) {
            LevelChunk chunk = chunks.get(i);
            if (chunk == null) {
                continue;
            }

            int sx = Math.floorMod(chunk.getPos().x, 20);
            int sz = Math.floorMod(chunk.getPos().z, 20);
            boolean isEndCityChunk = 0 <= sx && sx <= 8 && 0 <= sz && sz <= 8;
            if (isEndCityChunk) {
                int x1 = chunk.getPos().x * 16;
                int z1 = chunk.getPos().z * 16;
                int x2 = x1 + 16;
                int z2 = z1 + 16;
                float r = sx == 4 || sz == 4 ? 1f : 0f;
                float g = 1f;
                float b = 0f;
                for (float y = 32.1f; y < 100; y += 32) {
                    renderer.quad(
                            (float) (x1 - view.x), (float) (y - view.y), (float) (z1 - view.z),
                            (float) (x1 - view.x), (float) (y - view.y), (float) (z2 - view.z),
                            (float) (x2 - view.x), (float) (y - view.y), (float) (z2 - view.z),
                            (float) (x2 - view.x), (float) (y - view.y), (float) (z1 - view.z),
                            r, g, b, 0.1f);
                }
            }
        }

        renderer.end(event.getMvp());
    }
}