package com.zergatul.cheatutils.modules.hacks;

import com.zergatul.cheatutils.blocks.itemuse.ItemSelector;
import com.zergatul.cheatutils.blocks.itemuse.ItemSource;
import com.zergatul.cheatutils.blocks.itemuse.ItemUseRequest;
import com.zergatul.cheatutils.calculators.*;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.concurrent.ClientTickEndExecutor;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.CrystalAuraConfig;
import com.zergatul.cheatutils.configs.utility.AimMode;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.mixins.common.accessors.MultiPlayerGameModeAccessor;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.utils.CrystalAuraDamageCalculator;
import com.zergatul.cheatutils.utils.CrystalAuraPositionCalculator;
import com.zergatul.cheatutils.utils.FastCrystalAuraDamageCalculator;
import com.zergatul.cheatutils.utils.FutureUtils;
import com.zergatul.cheatutils.web.WebApiBase;
import com.zergatul.cheatutils.web.WebApiRegistry;
import it.unimi.dsi.fastutil.ints.Int2FloatMap;
import it.unimi.dsi.fastutil.ints.Int2FloatOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.concurrent.Future;

/**
 * Places end crystals near targets and breaks them. Crystals are broken with {@link AttackTargetCalculator} using
 * {@code attack} interaction settings, crystals and support obsidian are placed with {@link ItemUseCalculator} using
 * {@code place} interaction settings. Module ranks crystals and positions by damage, calculators check if they can be
 * reached and aimed at.
 * <p>
 * Both calculators share server rotation, which can be claimed once per tick. Break ticks first, placement gets
 * positions only when break has nothing to do, and rotation returns to client rotation only after both ticked,
 * otherwise idle calculator would claim rotation before the other one.
 * <p>
 * Fast-Break attacks crystals right after they spawn, during packet processing, so it works only without rotation.
 */
public class CrystalAura implements Module {

    public static final CrystalAura INSTANCE = new CrystalAura();

    private static final ItemSource END_CRYSTAL = ItemSource.item(Items.END_CRYSTAL);
    private static final ItemUseRequest PLACE_CRYSTAL = new ItemUseRequest.UseOnBlock(END_CRYSTAL);
    private static final ItemUseRequest PLACE_SUPPORT = ItemUseRequest.PlaceBlock.of(Blocks.OBSIDIAN.defaultBlockState());

    private final SettingHandle<CrystalAuraConfig> settings = Settings.get(CrystalAuraConfig.class);
    private final Minecraft mc = Minecraft.getInstance();
    private final List<LivingEntity> targets = new ArrayList<>();
    private final List<EndCrystal> spawnedCrystals = new ArrayList<>();
    /** Player at the start of a Fast-Break batch, null outside the batch or when we should ignore spawns. */
    private @Nullable LocalPlayer fastBreakPlayer;
    // 1.20.1: entries of Int2IntArrayMap in fastutil 8.5.9 do not support setValue
    private final Int2IntMap recentlyAttackedCrystals = new Int2IntOpenHashMap();
    /** Damage of crystals in attack reach, calculated on first request in the current tick or packet batch */
    private final Int2FloatMap crystalDamage = new Int2FloatOpenHashMap();
    /** Placement positions, only while place calculator ticks */
    private final CrystalAuraPositionCalculator positionCalculator = new CrystalAuraPositionCalculator();
    /** Only for availability checks, calculator has its own selector for item use */
    private final ItemSelector itemSelector = new ItemSelector();
    private final CrystalAuraDamageCalculator calculator = new FastCrystalAuraDamageCalculator();
    private CrystalAuraConfig config; // config captured for the current packet batch or tick
    // captured together with config
    private Vec3 eyePos = Vec3.ZERO;
    private double placeReach;
    private double attackReach;
    /** Break calculator gets targets only when this is set */
    private boolean breakActive;
    private int breakCountdown;
    private @Nullable Future<Entity> breakFuture;
    private @Nullable CachedCalculator<AttackTargetCalculator> breakCalculator;
    private @Nullable CachedCalculator<ItemUseCalculator> placeCalculator;
    private boolean shouldResetState;

    private CrystalAura() {
        settings.onChanged(this::onConfigChanged);

        Events.BeforeProcessQueuedPackets.add(this::onBeforeProcessQueuedPackets);
        Events.EntityAdded.add(this::onEntityAdded);
        Events.AfterProcessQueuedPackets.add(this::onAfterProcessQueuedPackets);
        Events.InGameTickStart.add(this::onTickStart);
        Events.AfterPlayerAiStep.add(this::onAfterPlayerAiStep);
        Events.InGameTickEnd.add(this::onTickEnd);
        Events.ClientPlayerLoggingOut.add(this::onPlayerLoggingOut);

        WebApiRegistry.INSTANCE.register("crystal-aura", settings, CrystalAuraConfig.class);
        WebApiRegistry.INSTANCE.register(new EntityTypesWebApi());
    }

    public SettingHandle<CrystalAuraConfig> getSettings() {
        return settings;
    }

    /**
     * Existing crystal should be broken before placing another one, otherwise module places multiple crystals.
     * Crystal which break calculator can't attack, because of line of sight, crosshair limits or manual aim, doesn't
     * block placement once break is ready.
     * @param breakBusy break calculator attacked or is aiming at crystal in this tick
     * @param goodCrystalExists crystal in attack reach which deals damage, not attacked recently
     * @param youngGoodCrystalExists such crystal is younger than {@code crystalAge}
     */
    public static boolean canPlace(boolean breakBusy, boolean autoBreak, boolean breakReady, boolean goodCrystalExists, boolean youngGoodCrystalExists) {
        if (breakBusy) {
            return false;
        }
        if (!goodCrystalExists) {
            return true;
        }
        // with Auto-Break disabled crystal is left for the player, otherwise wait for break delay or crystal age
        return autoBreak && breakReady && !youngGoodCrystalExists;
    }

    private void onConfigChanged(CrystalAuraConfig prev, CrystalAuraConfig curr) {
        ClientTickEndExecutor.INSTANCE.execute(() -> {
            if (prev.enabled() != curr.enabled()) {
                shouldResetState = true;
            }
        });
    }

    private void onBeforeProcessQueuedPackets() {
        resetStateIfRequired();
        config = settings.get();
        spawnedCrystals.clear();

        // Login and crystal spawns can arrive in the same batch. A batch that starts without a level
        // can end with a player, a target and a crystal already in reach. Ignore those spawns until
        // we have a player who was present for the whole batch.
        fastBreakPlayer = mc.level != null && isFastBreakEnabled() ? mc.player : null;
    }

    private void onEntityAdded(Entity entity) {
        if (fastBreakPlayer != null && entity instanceof EndCrystal crystal) {
            spawnedCrystals.add(crystal);
        }
    }

    private void onAfterProcessQueuedPackets() {
        LocalPlayer player = fastBreakPlayer;
        fastBreakPlayer = null;
        // A dimension change replaces the level and player. Respawn can replace just the player.
        // Skip either transition so we never evaluate new crystals against the previous player's state.
        if (player == null || player != mc.player || mc.level == null || player.level() != mc.level ||
                mc.gameMode == null || spawnedCrystals.isEmpty()) {
            return;
        }

        // Keep begin() and end() in this callback. Starting before packet processing used to skip begin()
        // on relog, then stale eye position and reach let us query damage with a null level.
        beginCalculations(mc.level, player);
        findTargets(mc.level, player, mc.gameMode);
        if (targets.isEmpty()) {
            calculator.end();
            return;
        }

        // same checks as SimpleAttackTargetCalculator, aim mode is NONE
        RotationLimits limits = RotationLimits.from(config.attack());
        Vec3 direction = player.calculateViewVector(player.getXRot(), player.getYHeadRot());
        for (EndCrystal crystal : spawnedCrystals) {
            if (recentlyAttackedCrystals.containsKey(crystal.getId())) {
                // should not happen
                continue;
            }

            if (getCrystalDamage(player, crystal) <= 0) {
                continue;
            }

            if (limits != null && DeltaRotationCalculator.calculate(eyePos, direction, crystal.getBoundingBox(), limits) == null) {
                continue;
            }

            EntityAction.ATTACK.perform(mc.gameMode, player, crystal);
            recentlyAttackedCrystals.put(crystal.getId(), 0);
            break;
        }

        targets.clear();
        calculator.end();
    }

    private void onTickStart() {
        resetStateIfRequired();
        config = settings.get();
        if (!config.enabled()) {
            dropCalculators();
            return;
        }

        assert mc.level != null;
        assert mc.player != null;

        beginCalculations(mc.level, mc.player);
        targets.clear();

        if (breakCountdown > 0) {
            breakCountdown--;
        }
    }

    private void onAfterPlayerAiStep() {
        if (!config.enabled()) {
            return;
        }

        assert mc.level != null;
        assert mc.player != null;
        assert mc.gameMode != null;

        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        MultiPlayerGameMode gameMode = mc.gameMode;

        tickRecentlyAttackedCrystals();
        // position changed during aiStep
        eyePos = player.getEyePosition();
        crystalDamage.clear();
        findTargets(level, player, gameMode);

        AttackTargetCalculator breakCalculator = getBreakCalculator(level, gameMode, player, config.attack());
        breakActive = config.autoBreak() && !targets.isEmpty();
        Future<Entity> future = breakCalculator.tick(breakActive && breakCountdown == 0);
        if (future != null) {
            breakCountdown = config.breakDelay();
            breakFuture = future;
        }

        ItemUseCalculator placeCalculator = getPlaceCalculator(level, gameMode, player, config.place());
        boolean breakBusy = future != null || breakCalculator.hasTarget();
        if (shouldFindPlacePositions(level, player, placeCalculator, breakBusy)) {
            findPlacePositions(level, player);
        }
        placeCalculator.tick(true);
        positionCalculator.end();

        // only calculator with nothing to do has rotation to return, and only when nobody claimed rotation in this tick
        breakCalculator.returnToClient();
        placeCalculator.returnToClient();
    }

    private void onTickEnd() {
        if (breakFuture != null && breakFuture.isDone()) {
            Entity crystal = FutureUtils.getResultOrNull(breakFuture);
            if (crystal != null) {
                recentlyAttackedCrystals.put(crystal.getId(), 0);
            }
            breakFuture = null;
        }

        if (config.enabled()) {
            calculator.end();
        }
    }

    private void onPlayerLoggingOut() {
        // calculators hold references to level and player
        dropCalculators();
        targets.clear();
        spawnedCrystals.clear();
        recentlyAttackedCrystals.clear();
        breakCountdown = 0;
        breakFuture = null;
    }

    private void beginCalculations(ClientLevel level, LocalPlayer player) {
        eyePos = player.getEyePosition();
        placeReach = RangeCalculator.getBlockInteractionRange(player, config.place());
        attackReach = EntityAction.ATTACK.getMaxReach(player, config.attack());
        crystalDamage.clear();
        calculator.begin(level, config, eyePos, Math.max(placeReach, attackReach));
    }

    private boolean shouldFindPlacePositions(ClientLevel level, LocalPlayer player, ItemUseCalculator placeCalculator, boolean breakBusy) {
        // cheap checks first
        if (breakBusy || !config.autoPlace() || targets.isEmpty()) {
            return false;
        }

        InteractionConfig place = config.place();
        if (!itemSelector.isAvailable(player, END_CRYSTAL, place.inventoryTransferSlots(), true)) {
            return false;
        }

        // aim modes which prepare before item use need positions while waiting for action interval
        if (!placeCalculator.isIntervalReady() && (place.aimMode() == AimMode.NONE || place.aimMode() == AimMode.INSTANT)) {
            return false;
        }

        // crystal damage is calculated here, early exit when result is known
        boolean breakReady = breakCountdown == 0;
        boolean good = false;
        boolean young = false;
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof EndCrystal crystal) || recentlyAttackedCrystals.containsKey(crystal.getId())) {
                continue;
            }
            if (getCrystalDamage(player, crystal) <= 0) {
                continue;
            }

            good = true;
            if (crystal.tickCount < config.crystalAge()) {
                young = true;
                break;
            }
            if (!config.autoBreak() || !breakReady) {
                break;
            }
        }

        return canPlace(false, config.autoBreak(), breakReady, good, young);
    }

    private void findPlacePositions(ClientLevel level, LocalPlayer player) {
        InteractionConfig place = config.place();
        Double attackReach = config.autoBreak() ? this.attackReach : null;
        // support positions are scanned only when there is no crystal position, support damage is expensive
        boolean support = config.autoPlaceSupport() && itemSelector.isAvailable(player, PLACE_SUPPORT.item(), place.inventoryTransferSlots(), true);
        positionCalculator.begin(level, player, eyePos, placeReach, attackReach, support, place.attachToAir(), targets, calculator);
    }

    private @Nullable ItemUseRequest getPlaceRequest(BlockPos pos) {
        CrystalAuraPositionCalculator.Placement placement = positionCalculator.getPlacement(pos);
        if (placement == null) {
            return null;
        }
        return switch (placement) {
            case CRYSTAL -> PLACE_CRYSTAL;
            case SUPPORT -> PLACE_SUPPORT;
        };
    }

    private int getBreakPriority(Entity entity) {
        if (!breakActive || !(entity instanceof EndCrystal crystal)) {
            return -1;
        }
        if (recentlyAttackedCrystals.containsKey(crystal.getId())) {
            return -1;
        }

        assert mc.player != null;
        float damage = getCrystalDamage(mc.player, crystal);
        if (damage <= 0) {
            return -1;
        }

        // lower priority is better
        return Integer.MAX_VALUE - (int) (damage * 1000);
    }

    private boolean canBreak(Entity entity) {
        return entity.tickCount >= config.crystalAge();
    }

    /** @return 0 when crystal is out of attack reach or doesn't satisfy damage settings */
    private float getCrystalDamage(LocalPlayer player, EndCrystal crystal) {
        // calculators call priority function before checking distance, so reach is checked here before damage
        if (crystal.getBoundingBox().distanceToSqr(eyePos) > attackReach * attackReach) {
            return 0;
        }

        int id = crystal.getId();
        if (crystalDamage.containsKey(id)) {
            return crystalDamage.get(id);
        }

        float damage = calculator.calculatePossibleDamage(player, targets, crystal.position());
        crystalDamage.put(id, damage);
        return damage;
    }

    private void findTargets(ClientLevel level, LocalPlayer player, MultiPlayerGameMode gameMode) {
        targets.clear();
        if (isPaused(player, gameMode)) {
            return;
        }

        double maxRange = Math.max(placeReach, attackReach) + CrystalAuraDamageCalculator.TARGET_SEARCH_MARGIN;
        double maxRangeSqr = maxRange * maxRange;
        for (Entity entity : level.entitiesForRendering()) {
            if (entity == player) {
                continue;
            }

            if (!(entity instanceof LivingEntity living)) {
                continue;
            }

            if (entity instanceof Player other && other.isCreative()) {
                continue;
            }

            if (!living.isAlive()) {
                continue;
            }

            if (eyePos.distanceToSqr(entity.position()) > maxRangeSqr) {
                continue;
            }

            for (EntityType<?> type : config.targets()) {
                if (entity.getType() == type) {
                    targets.add(living);
                    break;
                }
            }
        }
    }

    private void tickRecentlyAttackedCrystals() {
        ObjectIterator<Int2IntMap.Entry> iterator = recentlyAttackedCrystals.int2IntEntrySet().iterator();
        while (iterator.hasNext()) {
            Int2IntMap.Entry entry = iterator.next();
            int ticks = entry.getIntValue();
            if (ticks > 3) {
                iterator.remove();
            } else {
                entry.setValue(ticks + 1);
            }
        }
    }

    private boolean isPaused(LocalPlayer player, MultiPlayerGameMode gameMode) {
        if (config.pauseOnItemUse() && player.isUsingItem()) {
            return true;
        }

        if (config.pauseOnMining()) {
            MultiPlayerGameModeAccessor mode = (MultiPlayerGameModeAccessor) gameMode;
            if (mode.getIsDestroying_CU()) {
                return true;
            }
        }

        return false;
    }

    private boolean isFastBreakEnabled() {
        // attack happens during packet processing, there is no rotation packet before it
        return config.enabled() && config.autoBreak() && config.fastBreak() && config.attack().aimMode() == AimMode.NONE;
    }

    // calculators are reused between ticks, so they can keep working on the same target
    private AttackTargetCalculator getBreakCalculator(ClientLevel level, MultiPlayerGameMode gameMode, LocalPlayer player, InteractionConfig config) {
        CachedCalculator<AttackTargetCalculator> cached = breakCalculator;
        if (cached != null && cached.matches(level, gameMode, player, config)) {
            return cached.calculator();
        }

        AttackTargetCalculator calculator = AttackTargetCalculator.create(
                level, gameMode, player,
                this::getBreakPriority,
                this::canBreak,
                config,
                EntityAction.ATTACK);
        calculator.setReturnsWhenIdle(false);
        breakCalculator = new CachedCalculator<>(level, gameMode, player, config, calculator);
        return calculator;
    }

    private ItemUseCalculator getPlaceCalculator(ClientLevel level, MultiPlayerGameMode gameMode, LocalPlayer player, InteractionConfig config) {
        CachedCalculator<ItemUseCalculator> cached = placeCalculator;
        if (cached != null && cached.matches(level, gameMode, player, config)) {
            return cached.calculator();
        }

        if (cached != null) {
            cached.calculator().stop();
        }
        ItemUseCalculator calculator = ItemUseCalculator.create(level, gameMode, player, this::getPlaceRequest, positionCalculator::getPositions, config);
        calculator.setReturnsWhenIdle(false);
        placeCalculator = new CachedCalculator<>(level, gameMode, player, config, calculator);
        return calculator;
    }

    private void dropCalculators() {
        CachedCalculator<ItemUseCalculator> cached = placeCalculator;
        if (cached != null) {
            cached.calculator().stop();
        }
        placeCalculator = null;
        breakCalculator = null;
    }

    private void resetStateIfRequired() {
        if (shouldResetState) {
            targets.clear();
            spawnedCrystals.clear();
            recentlyAttackedCrystals.clear();
            breakCountdown = 0;
            breakFuture = null;
            dropCalculators();

            shouldResetState = false;
        }
    }

    private record CachedCalculator<T>(
            ClientLevel level,
            MultiPlayerGameMode gameMode,
            LocalPlayer player,
            InteractionConfig config,
            T calculator
    ) {
        public boolean matches(ClientLevel level, MultiPlayerGameMode gameMode, LocalPlayer player, InteractionConfig config) {
            return this.level == level && this.gameMode == gameMode && this.player == player && this.config.equals(config);
        }
    }

    private static final class EntityTypesWebApi extends WebApiBase {

        @Override
        public String getRoute() {
            return "entity-types";
        }

        @Override
        public String get() {
            return gson.toJson(BuiltInRegistries.ENTITY_TYPE.keySet()
                    .stream()
                    .map(ResourceLocation::toString)
                    .toArray(String[]::new));
        }
    }
}