package com.zergatul.cheatutils.gametest;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.modules.EntityEspConfig;
import com.zergatul.cheatutils.configs.modules.EntityEspEntry;
import com.zergatul.cheatutils.gametest.framework.ClientGameTest;
import com.zergatul.cheatutils.gametest.framework.ClientGameTestContext;
import com.zergatul.cheatutils.gametest.framework.TestServerConnection;
import com.zergatul.cheatutils.gametest.framework.TestSingleplayerContext;
import com.zergatul.cheatutils.gametest.utility.GameTestDiagnostics;
import com.zergatul.cheatutils.modules.esp.entity.EntityEsp;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;

import java.awt.*;
import java.util.List;
import java.util.Objects;

/**
 * Entity ESP turned off from a script should not hide vanilla name tags or change the color of glowing entities.
 * Glowing color comes from the first entry with matching type and distance.
 */
public class EntityEspToggleGameTest implements ClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        GameTestDiagnostics diagnostics = new GameTestDiagnostics(context, this);
        SettingHandle<EntityEspConfig> settings = EntityEsp.INSTANCE.getSettings();
        context.restoreAfterTest(settings);
        boolean originalEnabled = context.computeOnClient(mc -> EntityEsp.INSTANCE.isEnabled());
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerConnection connection = world.getConnection();
            connection.waitForChunksRender();
            world.getServer().runOnServer(server -> {
                ServerLevel level = connection.getServerLevel();
                BlockPos pos = connection.getServerPlayer().blockPosition().offset(0, 0, 10);
                Zombie zombie = EntityType.ZOMBIE.create(level);
                zombie.setNoAi(true);
                zombie.setCustomName(Component.literal("test"));
                zombie.setCustomNameVisible(true);
                zombie.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                level.addFreshEntity(zombie);
            });
            context.waitFor(mc -> !zombies(mc).isEmpty());

            settings.set(EntityEspConfig.defaults().withEntries(ImmutableList.from(
                    entry(Zombie.class, Color.RED).withOutlineMaxDistance(5d),
                    entry(LivingEntity.class, Color.BLUE).withOutlineMaxDistance(50d))));

            diagnostics.step("Enabled", () -> {
                setEnabled(context, true);
                check(context, true, Color.BLUE.getRGB(), false);
            });
            diagnostics.step("Disabled", () -> {
                setEnabled(context, false);
                check(context, false, null, true);
            });
        } finally {
            setEnabled(context, originalEnabled);
        }
    }

    private static EntityEspEntry entry(Class<?> type, Color color) {
        return EntityEspEntry.defaults(type)
                .withEnabled(true)
                .withDrawTracers(false)
                .withDrawOutline(true)
                .withOutlineColor(color)
                .withDrawTitles(true);
    }

    private static void setEnabled(ClientGameTestContext context, boolean enabled) {
        context.runOnClient(mc -> {
            if (EntityEsp.INSTANCE.isEnabled() != enabled) {
                EntityEsp.INSTANCE.toggle();
            }
        });
        context.waitTicks(2);
    }

    private static void check(ClientGameTestContext context, boolean outline, Integer color, boolean nameTag) {
        context.runOnClient(mc -> {
            Zombie zombie = zombies(mc).get(0);
            boolean actualOutline = EntityEsp.INSTANCE.shouldEntityHaveOutline(zombie);
            Integer actualColor = EntityEsp.INSTANCE.getOutlineColor(zombie);
            boolean actualNameTag = hasNameTag(mc, zombie);
            if (actualOutline != outline || !Objects.equals(actualColor, color) || actualNameTag != nameTag) {
                throw new AssertionError("outline=" + actualOutline + ", color=" + actualColor + ", nameTag=" + actualNameTag);
            }
        });
    }

    /** 1.20.1 has no entity render state, but name tag is the only text drawn by entity renderer */
    private static boolean hasNameTag(Minecraft mc, Entity entity) {
        boolean[] hasText = new boolean[1];
        mc.getEntityRenderDispatcher().getRenderer(entity).render(entity, 0, 1, new PoseStack(), type -> {
            // Forge and NeoForge have their own types: forge_text, neoforge_text
            hasText[0] |= type.toString().matches("RenderType\\[(forge_|neoforge_)?text.*");
            return new EmptyVertexConsumer();
        }, LightTexture.FULL_BRIGHT);
        return hasText[0];
    }

    private static List<Zombie> zombies(Minecraft mc) {
        return mc.level.getEntitiesOfClass(Zombie.class, mc.player.getBoundingBox().inflate(20));
    }

    private static class EmptyVertexConsumer implements VertexConsumer {

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return this;
        }

        @Override
        public void endVertex() {}

        @Override
        public void defaultColor(int red, int green, int blue, int alpha) {}

        @Override
        public void unsetDefaultColor() {}
    }
}