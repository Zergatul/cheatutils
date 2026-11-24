package com.zergatul.cheatutils.modules.scripting;

import com.zergatul.cheatutils.blocks.BlockPlacingMethod;
import com.zergatul.cheatutils.blocks.itemuse.ItemSource;
import com.zergatul.cheatutils.blocks.itemuse.ItemUseRequest;
import com.zergatul.cheatutils.blocks.itemuse.PlacementRules;
import com.zergatul.cheatutils.calculators.ItemUseCalculator;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.concurrent.ClientThread;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.BlockAutomationConfig;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.scripting.ScriptActivation;
import com.zergatul.cheatutils.scripting.ScriptType;
import com.zergatul.cheatutils.scripting.events.BlockPosConsumer;
import com.zergatul.cheatutils.scripting.workspace.ScriptRef;
import com.zergatul.cheatutils.web.CodeWebApiBase;
import com.zergatul.cheatutils.web.WebApiBase;
import com.zergatul.cheatutils.web.WebApiRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.function.Predicate;

/**
 * Runs user script for positions around the player, script tells what to do at the position through
 * {@link com.zergatul.cheatutils.scripting.modules.BlockAutomationApi}. Everything else (scan, aiming, item selection,
 * breaking) is done by {@link ItemUseCalculator}, the same way as Schematica.
 */
@NullMarked
public class BlockAutomation {

    public static final BlockAutomation INSTANCE = new BlockAutomation();

    private final SettingHandle<BlockAutomationConfig> settings = Settings.get(BlockAutomationConfig.class);
    private final Minecraft mc = Minecraft.getInstance();
    private @Nullable ScriptActivation<BlockPosConsumer> script; // client thread
    private @Nullable ItemUseRequest request; // set by script during position evaluation
    private @Nullable CachedCalculator cachedCalculator;

    private BlockAutomation() {
        Events.AfterPlayerAiStep.add(this::onAfterPlayerAiStep);
        Events.ClientPlayerLoggingOut.add(this::onPlayerLoggingOut);

        WebApiRegistry.INSTANCE.register(new ConfigWebApi());
        WebApiRegistry.INSTANCE.register(new CodeWebApi());
    }

    public SettingHandle<BlockAutomationConfig> getSettings() {
        return settings;
    }

    public void setScript(@Nullable BlockPosConsumer script) {
        ClientThread.assertCurrent();
        ScriptActivation<BlockPosConsumer> previous = this.script;
        if (previous != null) {
            previous.deactivate();
        }
        this.script = script == null ? null : new ScriptActivation<>(new ScriptRef(ScriptType.BLOCK_AUTOMATION), script);
    }

    // script API, the last call during position evaluation wins

    public void useItem(Predicate<ItemStack> predicate, BlockPlacingMethod method) {
        request = createUseRequest(matching(predicate), method);
    }

    public void useItem(ItemSource source, BlockPlacingMethod method) {
        request = createUseRequest(source, method);
    }

    public void placeBlock(BlockState state) {
        request = state.isAir() ? null : ItemUseRequest.PlaceBlock.of(state);
    }

    public void breakBlock(Predicate<ItemStack> predicate) {
        request = new ItemUseRequest.BreakBlock(matching(predicate));
    }

    public void breakBlock(ItemSource source) {
        request = new ItemUseRequest.BreakBlock(source);
    }

    private void onAfterPlayerAiStep() {
        BlockAutomationConfig config = settings.get();
        ScriptActivation<BlockPosConsumer> script = this.script;
        if (!config.enabled() || script == null || !script.isActive()) {
            stop();
            return;
        }

        if (mc.level == null || mc.player == null || mc.gameMode == null) {
            stop();
            return;
        }

        getCalculator(mc.level, mc.gameMode, mc.player, config.interaction()).tick(true);
    }

    private void onPlayerLoggingOut() {
        // calculator holds references to level and player, BlockBreaking clears its state on level unload
        cachedCalculator = null;
        request = null;
    }

    /** {@link com.zergatul.cheatutils.blocks.itemuse.ItemUseRequestProvider} for the calculator */
    private @Nullable ItemUseRequest getRequest(BlockPos pos) {
        ScriptActivation<BlockPosConsumer> script = this.script;
        if (script == null || !script.isActive()) {
            return null;
        }

        request = null;
        if (!script.run("block evaluation", () -> script.program.accept(pos.getX(), pos.getY(), pos.getZ()))) {
            // script is deactivated, calculator is stopped in the next tick
            request = null;
            return null;
        }

        ItemUseRequest result = request;
        request = null;
        return result;
    }

    private ItemSource matching(Predicate<ItemStack> predicate) {
        // predicate is user code, it can be called later during item selection
        ScriptActivation<BlockPosConsumer> activation = script;
        return new ItemSource.Matching(stack -> activation != null && activation.test("item selection", () -> predicate.test(stack)));
    }

    private static ItemUseRequest createUseRequest(ItemSource source, BlockPlacingMethod method) {
        if (method == BlockPlacingMethod.ITEM_USE) {
            return new ItemUseRequest.UseOnBlock(source);
        }
        return new ItemUseRequest.PlaceBlock(source, null, PlacementRules.forMethod(method));
    }

    // calculator is reused between ticks, so it can keep working on the same position
    private ItemUseCalculator getCalculator(ClientLevel level, MultiPlayerGameMode gameMode, LocalPlayer player, InteractionConfig config) {
        CachedCalculator cached = cachedCalculator;
        if (cached != null && cached.level() == level && cached.gameMode() == gameMode && cached.player() == player && cached.config().equals(config)) {
            return cached.calculator();
        }

        if (cached != null) {
            cached.calculator().stop();
        }

        ItemUseCalculator calculator = ItemUseCalculator.create(level, gameMode, player, this::getRequest, config);
        cachedCalculator = new CachedCalculator(level, gameMode, player, config, calculator);
        return calculator;
    }

    private void stop() {
        CachedCalculator cached = cachedCalculator;
        if (cached != null) {
            cached.calculator().stop();
            cachedCalculator = null;
        }
        request = null;
    }

    private record CachedCalculator(
            ClientLevel level,
            MultiPlayerGameMode gameMode,
            LocalPlayer player,
            InteractionConfig config,
            ItemUseCalculator calculator) {}

    private class ConfigWebApi extends WebApiBase {

        @Override
        public String getRoute() {
            return "block-automation";
        }

        @Override
        public String get() {
            return gson.toJson(settings.get());
        }

        @Override
        public String post(String body) {
            BlockAutomationConfig.UpdateOptions options = gson.fromJson(body, BlockAutomationConfig.UpdateOptions.class);
            if (options != null) {
                settings.update(config -> config.withOptions(options));
            }
            return get();
        }
    }

    private static final class CodeWebApi extends CodeWebApiBase {

        @Override
        public String getRoute() {
            return "block-automation-code";
        }

        @Override
        protected ScriptType getScriptType() {
            return ScriptType.BLOCK_AUTOMATION;
        }
    }
}