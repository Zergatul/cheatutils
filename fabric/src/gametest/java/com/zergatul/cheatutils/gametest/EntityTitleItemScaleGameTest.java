package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.EntityEspConfig;
import com.zergatul.cheatutils.configs.modules.EntityEspEntry;
import com.zergatul.cheatutils.configs.modules.EntityTitleConfig;
import com.zergatul.cheatutils.gametest.api.FabricClientGameTest;
import com.zergatul.cheatutils.gametest.api.context.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.api.context.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.esp.EntityTitle;
import com.zergatul.cheatutils.modules.esp.entity.EntityEsp;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/**
 * Entity Title equipment icons with different Item Scale values.
 * On 1.21.1 GUI items are rendered as models, so {@code RenderingContext} only scales the pose
 * (1.21.11 renders scaled items to a texture through a picture-in-picture renderer).
 * <p>
 * Inspect the screenshots. The zombie stands to the right and has a title with the enchanted sword ("Sh5"), shield and helmet:
 * <ul>
 *     <li>{@code item-scale-default}: Item Scale 0 uses the GUI scale (2 in the game test client), icons are normal GUI size.</li>
 *     <li>{@code item-scale-8}: icons four times larger and sharp (no blurry upscaling), spaced by their size,
 *     the "Sh5" text keeps its size.</li>
 *     <li>{@code item-scale-1}: icons half the normal size.</li>
 * </ul>
 */
public class EntityTitleItemScaleGameTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<EntityEspConfig> espSettings = EntityEsp.INSTANCE.getSettings();
        SettingHandle<EntityTitleConfig> titleSettings = EntityTitle.INSTANCE.getSettings();
        EntityEspConfig previousEsp = espSettings.get();
        EntityTitleConfig previousTitle = titleSettings.get();

        try (TestSingleplayerContext world = context.worldBuilder().adjustSettings(s -> s.setAllowCommands(true)).create()) {
            world.getClientWorld().waitForChunksRender();
            run(context, diagnostics, world, espSettings, titleSettings);
        } finally {
            context.runOnClient(mc -> {
                espSettings.set(previousEsp);
                titleSettings.set(previousTitle);
            });
        }
    }

    private void run(
            ClientGameTestContext context,
            GameTestDiagnostics diagnostics,
            TestSingleplayerContext world,
            SettingHandle<EntityEspConfig> espSettings,
            SettingHandle<EntityTitleConfig> titleSettings
    ) {
        diagnostics.step("setup", () -> {
            // zombies burn in daylight
            world.getServer().runCommand("time set midnight");
            Vec3 pos = world.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().get(0).position());
            world.getServer().runCommand(String.format(Locale.ROOT,
                    "summon minecraft:zombie %.3f %.3f %.3f {NoAI:1b,Silent:1b,PersistenceRequired:1b,Rotation:[180f,0f]," +
                            "HandItems:[{id:\"minecraft:diamond_sword\",count:1,components:{\"minecraft:enchantments\":{levels:{\"minecraft:sharpness\":5}}}},{id:\"minecraft:shield\",count:1}]," +
                            "ArmorItems:[{},{},{},{id:\"minecraft:iron_helmet\",count:1}]}",
                    pos.x + 2.5, pos.y, pos.z - 5));
            context.waitFor(mc -> !mc.level.getEntitiesOfClass(Zombie.class, mc.player.getBoundingBox().inflate(10)).isEmpty());
            context.runOnClient(mc -> {
                espSettings.set(EntityEspConfig.defaults().withEntries(ImmutableList.from(
                        EntityEspEntry.defaults(Zombie.class)
                                .withEnabled(true)
                                .withDrawTracers(false)
                                .withDrawTitles(true)
                                .withShowEquippedItems(true))));
                titleSettings.update(c -> c.withItemScale(0));
            });
            context.getInput().lookAt(180, 10);
            world.getClientWorld().waitForChunksRender();
            context.waitTicks(10);
            diagnostics.record("guiScale", context.computeOnClient(mc -> (int) mc.getWindow().getGuiScale()));
        });

        for (int itemScale : new int[] { 0, 8, 1 }) {
            diagnostics.step("item scale " + itemScale, () -> {
                context.runOnClient(mc -> titleSettings.update(c -> c.withItemScale(itemScale)));
                context.waitTicks(5);
                diagnostics.screenshot(itemScale == 0 ? "item-scale-default" : "item-scale-" + itemScale);
            });
        }
    }
}
