package com.zergatul.cheatutils.modules.hacks;

import com.zergatul.cheatutils.calculators.AttackTargetCalculator;
import com.zergatul.cheatutils.calculators.EntityAction;
import com.zergatul.cheatutils.calculators.AttackTracker;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.concurrent.ClientTickEndExecutor;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.KillAuraConfig;
import com.zergatul.cheatutils.configs.modules.KillAuraDelayMode;
import com.zergatul.cheatutils.configs.modules.KillAuraPredefinedPriority;
import com.zergatul.cheatutils.configs.modules.KillAuraPredefinedPriorityEntry;
import com.zergatul.cheatutils.configs.modules.KillAuraPriorityEntry;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.modules.scripting.EventsScripting;
import com.zergatul.cheatutils.utils.ClassUtils;
import com.zergatul.cheatutils.web.*;
import com.zergatul.cheatutils.wrappers.ClassRemapper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.Connection;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;

public class KillAura implements Module {

    public static final KillAura INSTANCE = new KillAura();

    private final SettingHandle<KillAuraConfig> settings = Settings.get(KillAuraConfig.class);
    private final Minecraft mc = Minecraft.getInstance();
    private long ticks;
    private long lastAttackTick;
    private TargetPredicate targetPredicate;
    private Future<?> currentAttackTask;
    private CachedCalculator cachedCalculator;

    private KillAura() {
        Events.InGameTickStart.add(this::onClientTickStart);
        Events.AfterPlayerAiStep.add(this::onAfterPlayerAiStep);
        Events.InGameTickEnd.add(this::onClientTickEnd);
        Events.ClientPlayerLoggingIn.add(this::onPlayerLoggingIn);
        Events.ClientPlayerLoggingOut.add(this::onPlayerLoggingOut);
        Events.DimensionChange.add(this::onDimensionChange);
        settings.onChanged(this::onConfigChanged);

        WebApiRegistry.INSTANCE.register("kill-aura", settings, KillAuraConfig.class);
        WebApiRegistry.INSTANCE.register(new PredefinedPrioritiesWebApi());
        WebApiRegistry.INSTANCE.register(new ClassNameWebApi());
    }

    public SettingHandle<KillAuraConfig> getSettings() {
        return settings;
    }

    public void clearTargetPredicate() {
        setTargetPredicate(null);
    }

    public void setTargetPredicate(TargetPredicate predicate) {
        targetPredicate = predicate;
    }

    private void onConfigChanged(KillAuraConfig prev, KillAuraConfig curr) {
        ClientTickEndExecutor.INSTANCE.execute(() -> {
            boolean justEnabled = !prev.enabled() && curr.enabled();
            boolean justDisabled = prev.enabled() && !curr.enabled();
            if (justEnabled) {
                lastAttackTick = 0;
            }
            if (justDisabled) {
                // don't remember target until next enable
                cachedCalculator = null;
            }
            if (justDisabled || !prev.attack().equals(curr.attack())) {
                if (currentAttackTask != null) {
                    currentAttackTask.cancel(false);
                    currentAttackTask = null;
                }
            }
        });
    }

    private void onClientTickStart() {
        ticks++;
    }

    private void onAfterPlayerAiStep() {
        assert mc.level != null;
        assert mc.gameMode != null;
        assert mc.player != null;

        KillAuraConfig config = settings.get();
        if (!config.enabled()) {
            return;
        }

        // calculator is ticked even when attack is not possible, so continuous rotation can aim in advance
        boolean allowAttack = currentAttackTask == null && shouldAttackNow(config);
        Future<Entity> future = getCalculator(config.attack()).tick(allowAttack);
        if (allowAttack) {
            currentAttackTask = future;
        }
    }

    // calculator is reused between ticks, so it can remember target
    private AttackTargetCalculator getCalculator(InteractionConfig config) {
        assert mc.level != null;
        assert mc.gameMode != null;
        assert mc.player != null;

        CachedCalculator cached = cachedCalculator;
        if (cached != null && cached.level() == mc.level && cached.gameMode() == mc.gameMode && cached.player() == mc.player && cached.config().equals(config)) {
            return cached.calculator();
        }

        // priority and filter read current state, so calculator doesn't need recreation when they change
        AttackTargetCalculator calculator = AttackTargetCalculator.create(
                mc.level, mc.gameMode, mc.player,
                entity -> getPriority(settings.get(), entity),
                this::matchesTargetPredicate,
                config,
                EntityAction.ATTACK);
        cachedCalculator = new CachedCalculator(mc.level, mc.gameMode, mc.player, config, calculator);
        return calculator;
    }

    private boolean matchesTargetPredicate(Entity entity) {
        TargetPredicate predicate = targetPredicate;
        if (predicate != null && EventsScripting.INSTANCE.getSettings().get().enabled()) {
            return predicate.test(entity.getId());
        } else {
            return true;
        }
    }

    private void onClientTickEnd() {
        // any attack should happen between AfterPlayerAiStep and ClientTickEnd
        if (currentAttackTask != null) {
            switch (currentAttackTask.state()) {
                case RUNNING -> {}
                case SUCCESS -> {
                    currentAttackTask = null;
                    lastAttackTick = ticks;
                }
                case FAILED, CANCELLED -> {
                    // assume attack didn't happen
                    currentAttackTask = null;
                }
            }
        }
    }

    private void onPlayerLoggingIn(Connection connection) {
        ticks = 0;
        lastAttackTick = 0;
    }

    private void onPlayerLoggingOut() {
        // calculator holds references to level and player
        cachedCalculator = null;
    }

    private void onDimensionChange() {
        lastAttackTick = 0;
    }

    private int getPriority(KillAuraConfig config, Entity entity) {
        for (int i = 0; i < config.priorities().size(); i++) {
            KillAuraPriorityEntry entry = config.priorities().get(i);
            if (entry.enabled() && entry.matches(entity)) {
                return i;
            }
        }
        return -1;
    }

    private boolean shouldAttackNow(KillAuraConfig config) {
        assert mc.player != null;

        if (AttackTracker.INSTANCE.hasAttackedThisTick()) {
            return false;
        }

        ItemStack heldItem = mc.player.getItemInHand(InteractionHand.MAIN_HAND);
        if (heldItem.has(DataComponents.PIERCING_WEAPON)) {
            // from Minecraft.startAttack(), piercing weapons use another packet
            return false;
        }

        // but server uses threshold 5?
        if (mc.player.cannotAttackWithItem(heldItem, 0)) {
            return false;
        }

        if (config.doNotAttackOnItemUse() && mc.player.isUsingItem()) {
            return false;
        }

        if (config.delayMode() == KillAuraDelayMode.COOLDOWN) {
            return mc.player.getAttackStrengthScale((float) -config.extraTicks()) == 1;
        } else {
            return ticks - lastAttackTick >= config.attackTickInterval();
        }
    }

    @FunctionalInterface
    public interface TargetPredicate {
        boolean test(int entityId);
    }

    private record CachedCalculator(
            Level level,
            MultiPlayerGameMode gameMode,
            LocalPlayer player,
            InteractionConfig config,
            AttackTargetCalculator calculator) {}

    private static final class PredefinedPrioritiesWebApi extends WebApiBase {

        @Override
        public String getRoute() {
            return "kill-aura-predefined-priorities";
        }

        @Override
        public String get() {
            record PriorityInfo(String priority, String name, String description) {}

            List<PriorityInfo> priorities = new ArrayList<>();
            for (KillAuraPredefinedPriority priority : KillAuraPredefinedPriority.values()) {
                KillAuraPredefinedPriorityEntry entry = new KillAuraPredefinedPriorityEntry(priority, false);
                priorities.add(new PriorityInfo(priority.name(), entry.name(), entry.description()));
            }
            return gson.toJson(priorities);
        }
    }

    private static final class ClassNameWebApi extends WebApiBase {

        @Override
        public String getRoute() {
            return "class-name";
        }

        @Override
        public String get(String className) {
            className = ClassRemapper.toObf(className);
            if (className == null) {
                throw new ApiException("Class not found", HttpResponseCodes.NOT_FOUND);
            }

            try {
                ClassUtils.forName(className);
            } catch (ClassNotFoundException e) {
                throw new ApiException("Class not found", HttpResponseCodes.NOT_FOUND);
            }

            return "{ \"ok\": true }";
        }
    }
}