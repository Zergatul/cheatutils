package com.zergatul.cheatutils.modules.visuals;

import com.google.common.collect.Ordering;
import com.mojang.blaze3d.systems.RenderSystem;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.StatusEffectsConfig;
import com.zergatul.cheatutils.mixins.common.accessors.GuiAccessor;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.web.WebApiRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.MobEffectTextureManager;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.entity.player.Player;

import java.util.Collection;
import java.util.List;

public class BetterStatusEffects implements Module {

    public static final BetterStatusEffects INSTANCE = new BetterStatusEffects();

    private final SettingHandle<StatusEffectsConfig> settings = Settings.get(StatusEffectsConfig.class);
    private final Minecraft mc = Minecraft.getInstance();

    private BetterStatusEffects() {
        WebApiRegistry.INSTANCE.register("status-effects", settings, StatusEffectsConfig.class);
    }

    public SettingHandle<StatusEffectsConfig> getSettings() {
        return settings;
    }

    public void render(GuiGraphics graphics, Player player, int y) {
        if (!settings.get().enabled()) {
            return;
        }

        Collection<MobEffectInstance> collection = player.getActiveEffects();
        if (collection.isEmpty()) {
            return;
        }

        MobEffectTextureManager manager = mc.getMobEffectTextures();

        int left = (graphics.guiWidth() - collection.size() * 25) / 2;

        List<MobEffectInstance> sorted = Ordering.natural().sortedCopy(collection);
        for (int i = 0; i < sorted.size(); i++) {
            MobEffectInstance effectInstance = sorted.get(i);

            if (effectInstance.isAmbient()) {
                graphics.blitSprite(GuiAccessor.getEffectBackgroundAmbientSprite_CU(), left, y, 24, 24);
            } else {
                graphics.blitSprite(GuiAccessor.getEffectBackgroundSprite_CU(), left, y, 24, 24);
            }

            TextureAtlasSprite textureatlassprite = manager.get(effectInstance.getEffect());
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            graphics.blit(left + 3, y + 3, 200, 18, 18, textureatlassprite);

            String duration = MobEffectUtil.formatDuration(effectInstance, 1, mc.level.tickRateManager().tickrate()).getString();
            if (duration.startsWith("00")) {
                duration = duration.substring(1);
            }
            if (!duration.startsWith("0:") && duration.startsWith("0")) {
                duration = duration.substring(1);
            }
            int width = mc.font.width(duration);
            int textLeft = left + (24 - width) / 2;
            int textTop = y + 25;

            graphics.fill(
                    textLeft - 1,
                    textTop,
                    textLeft - 1 + width + 2,
                    textTop + mc.font.lineHeight,
                    -1873784752);
            graphics.drawString(mc.font, duration, textLeft, textTop, -1);

            left += 25;
        }
    }
}