package com.zergatul.cheatutils.gametest;

import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.EntityEspConfig;
import com.zergatul.cheatutils.configs.modules.EntityEspEntry;
import com.zergatul.cheatutils.configs.modules.EntityTitleConfig;
import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.esp.EntityTitle;
import com.zergatul.cheatutils.modules.esp.entity.EntityEsp;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/**
 * Entity Title equipment icons with different Item Scale values.
 * On 1.20.1 GUI items are rendered as models, so {@code RenderingContext} only scales the pose
 * (1.21.11 renders scaled items to a texture through a picture-in-picture renderer).
 * <p>
 * The second zombie has one item without decorations. It checks that vanilla can draw the first item of
 * a title after our text (health) changed OpenGL state, otherwise the test fails because of OpenGL errors.
 * <p>
 * Inspect the screenshots. The zombie on the right has a title with the enchanted sword ("Sh5"), helmet and shield,
 * the zombie on the left has only the iron sword:
 * <ul>
 *     <li>{@code item-scale-default}: Item Scale 0 uses the GUI scale (2 in the game test client), icons are normal GUI size.</li>
 *     <li>{@code item-scale-8}: icons four times larger and sharp (no blurry upscaling), spaced by their size,
 *     the "Sh5" text keeps its size.</li>
 *     <li>{@code item-scale-1}: icons half the normal size.</li>
 * </ul>
 */
public class EntityTitleItemScaleGameTest implements ClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<EntityEspConfig> espSettings = EntityEsp.INSTANCE.getSettings();
        SettingHandle<EntityTitleConfig> titleSettings = EntityTitle.INSTANCE.getSettings();
        context.restoreAfterTest(espSettings);
        context.restoreAfterTest(titleSettings);

        try (TestSingleplayerContext world = context.worldBuilder().allowCommands().create()) {
            world.getConnection().waitForChunksRender();
            run(context, diagnostics, world, espSettings, titleSettings);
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
                            "HandItems:[{id:\"minecraft:diamond_sword\",Count:1b,tag:{Enchantments:[{id:\"minecraft:sharpness\",lvl:5s}]}},{id:\"minecraft:shield\",Count:1b}]," +
                            "ArmorItems:[{},{},{},{id:\"minecraft:iron_helmet\",Count:1b}]}",
                    pos.x + 2.5, pos.y, pos.z - 5));
            world.getServer().runCommand(String.format(Locale.ROOT,
                    "summon minecraft:zombie %.3f %.3f %.3f {NoAI:1b,Silent:1b,PersistenceRequired:1b,Rotation:[180f,0f]," +
                            "HandItems:[{id:\"minecraft:iron_sword\",Count:1b},{}]}",
                    pos.x - 2.5, pos.y, pos.z - 5));
            context.waitFor(mc -> mc.level.getEntitiesOfClass(Zombie.class, mc.player.getBoundingBox().inflate(10)).stream()
                    .anyMatch(zombie -> zombie.getMainHandItem().is(Items.IRON_SWORD)));
            context.waitFor(mc -> mc.level.getEntitiesOfClass(Zombie.class, mc.player.getBoundingBox().inflate(10)).stream()
                    .anyMatch(zombie -> zombie.getMainHandItem().isEnchanted() && !zombie.getOffhandItem().isEmpty() && zombie.hasItemInSlot(EquipmentSlot.HEAD)));
            context.runOnClient(mc -> {
                espSettings.set(EntityEspConfig.defaults().withEntries(ImmutableList.from(
                        EntityEspEntry.defaults(Zombie.class)
                                .withEnabled(true)
                                .withDrawTracers(false)
                                .withDrawTitles(true)
                                .withShowHp(true)
                                .withShowEquippedItems(true))));
                titleSettings.update(c -> c.withItemScale(0));
            });
            context.getInput().lookAt(180, 10);
            world.getConnection().waitForChunksRender();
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
