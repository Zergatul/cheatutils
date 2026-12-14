package com.zergatul.cheatutils.modules.automation;

import com.zergatul.cheatutils.blocks.itemuse.ItemSource;
import com.zergatul.cheatutils.blocks.itemuse.ItemUseRequest;
import com.zergatul.cheatutils.calculators.AttackTargetCalculator;
import com.zergatul.cheatutils.calculators.EntityAction;
import com.zergatul.cheatutils.calculators.ItemUseCalculator;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.common.events.BlockUpdateEvent;
import com.zergatul.cheatutils.concurrent.ClientThread;
import com.zergatul.cheatutils.configs.SettingHandle;
import com.zergatul.cheatutils.configs.Settings;
import com.zergatul.cheatutils.configs.modules.VillagerRollerConfig;
import com.zergatul.cheatutils.configs.utility.InteractionConfig;
import com.zergatul.cheatutils.controllers.BlockBreaking;
import com.zergatul.cheatutils.modules.Module;
import com.zergatul.cheatutils.scripting.ScriptActivation;
import com.zergatul.cheatutils.scripting.ScriptType;
import com.zergatul.cheatutils.scripting.workspace.ScriptRef;
import com.zergatul.cheatutils.utils.PacketUtils;
import com.zergatul.cheatutils.web.CodeWebApiBase;
import com.zergatul.cheatutils.web.WebApiBase;
import com.zergatul.cheatutils.web.WebApiRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundMerchantOffersPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.concurrent.Future;

/**
 * Lectern placing and breaking goes through {@link ItemUseCalculator}, villager interaction through
 * {@link AttackTargetCalculator}, both with {@link VillagerRollerConfig#interaction()}. Calculators are ticked in
 * {@code AfterPlayerAiStep}, so rotation is sent in the position packet of the same tick, state machine runs at the
 * end of the tick.
 */
public class VillagerRoller implements Module {

    public static final VillagerRoller INSTANCE = new VillagerRoller();

    private static final ItemUseRequest PLACE_LECTERN = ItemUseRequest.PlaceBlock.of(Blocks.LECTERN.defaultBlockState());
    private static final ItemUseRequest BREAK_LECTERN = new ItemUseRequest.BreakBlock(new ItemSource.AutoTool());

    private final SettingHandle<VillagerRollerConfig> settings = Settings.get(VillagerRollerConfig.class);
    private final Minecraft mc = Minecraft.getInstance();
    // all state below belongs to the client thread
    private ScriptActivation<Runnable> script;
    private boolean active;
    private State state = State.STOPPED;
    private BlockPos pos;
    private boolean lecternPlaced;
    private boolean lecternDestroyed;
    private MerchantOffers offers;
    private @Nullable Future<Entity> interactFuture;
    private @Nullable CachedCalculator<ItemUseCalculator> lecternCalculator;
    private @Nullable CachedCalculator<AttackTargetCalculator> villagerCalculator;
    private int villagerId;
    private String stopReason;
    private String enchantmentId;
    private String enchantmentName;
    private int level;
    private int price;
    private boolean curse;
    private int maxLevel;
    private int minPrice;
    private int maxPrice;

    private VillagerRoller() {
        Events.InGameTickEnd.add(this::onClientTickEnd);
        Events.AfterPlayerAiStep.add(this::onAfterPlayerAiStep);
        Events.RawBlockUpdated.add(this::onBlockChanged);
        Events.EntityInteract.add(this::onEntityInteract);
        Events.BeforeHandlePacketClientThread.add(this::onServerPacket);
        Events.ClientPlayerLoggingOut.add(this::onPlayerLoggingOut);

        WebApiRegistry.INSTANCE.register(new ConfigWebApi());
        WebApiRegistry.INSTANCE.register(new StatusWebApi());
        WebApiRegistry.INSTANCE.register(new CodeWebApi());
    }

    public SettingHandle<VillagerRollerConfig> getSettings() {
        return settings;
    }

    public boolean isActive() {
        return active;
    }

    public void start() {
        ScriptActivation<Runnable> script = this.script;
        if (script != null && !script.isActive()) {
            stopReason = "Script failed; save it to re-enable";
            return;
        }
        if (!active) {
            active = true;
            state = State.SETUP_WAITING_FOR_LECTERN_PLACE;
            pos = null;
            lecternPlaced = false;
            lecternDestroyed = false;
            interactFuture = null;
            offers = null;
            stopReason = null;
        }
    }

    public void stop() {
        stop("Requested by user");
    }

    public void toggle() {
        if (active) {
            stop();
        } else {
            start();
        }
    }

    public String getStopReason() {
        return stopReason;
    }

    public void resetStopReason() {
        stopReason = null;
    }

    public String getState() {
        return state.toString();
    }

    public void setScript(Runnable script) {
        ClientThread.assertCurrent();
        ScriptActivation<Runnable> previous = this.script;
        if (previous != null) {
            previous.deactivate();
        }
        this.script = script == null ? null : new ScriptActivation<>(new ScriptRef(ScriptType.VILLAGER_ROLLER), script);
    }

    public String getEnchantmentId() {
        return enchantmentId;
    }

    public String getEnchantmentName() {
        return enchantmentName;
    }

    public int getLevel() {
        return level;
    }

    public int getPrice() {
        return price;
    }

    public int getMaxLevel() {
        return maxLevel;
    }

    public int getMinPrice() {
        return minPrice;
    }

    public int getMaxPrice() {
        return maxPrice;
    }

    public boolean isCurse() {
        return curse;
    }

    private void onClientTickEnd() {
        if (!active) {
            return;
        }

        if (mc.level == null) {
            return;
        }

        if (mc.player == null) {
            return;
        }

        if (mc.gameMode == null) {
            return;
        }

        while (true) {
            switch (state) {
                case STOPPED, SETUP_WAITING_FOR_VILLAGER_INTERACT -> {
                    return;
                }

                case SETUP_WAITING_FOR_LECTERN_PLACE -> {
                    if (lecternPlaced) {
                        lecternPlaced = false;
                        state = State.SETUP_WAITING_FOR_VILLAGER_INTERACT;
                    }
                    return;
                }

                case SETUP_WAITING_FOR_LECTERN_BREAK -> {
                    if (lecternDestroyed) {
                        lecternDestroyed = false;
                        state = State.WAITING_FOR_PROFESSION_LOSE;
                    }
                    return;
                }

                case WAITING_FOR_PROFESSION_LOSE -> {
                    if (!BlockBreaking.INSTANCE.isActive()) {
                        // don't abort block which another module breaks
                        mc.gameMode.stopDestroyBlock();
                    }
                    Entity entity = mc.level.getEntity(villagerId);
                    if (entity == null) {
                        stop("Selected villager no longer exists");
                        return;
                    }
                    if (entity instanceof Villager villager) {
                        if (villager.getVillagerData().profession().is(VillagerProfession.NONE)) {
                            startPlacingLectern();
                        } else {
                            return;
                        }
                    } else {
                        stop("Selected villager is not a villager anymore. LOL");
                        return;
                    }
                }

                case PLACING_LECTERN -> {
                    // placing is driven by onAfterPlayerAiStep, block update is from server, so placement was not rolled back
                    if (lecternPlaced) {
                        lecternPlaced = false;
                        state = State.WAITING_FOR_PROFESSION_GAIN;
                    }
                    return;
                }

                case WAITING_FOR_PROFESSION_GAIN -> {
                    Entity entity = mc.level.getEntity(villagerId);
                    if (entity == null) {
                        stop("Selected villager no longer exists");
                        return;
                    }
                    if (!(entity instanceof Villager)) {
                        stop("Selected villager is not a villager anymore. LOL");
                        return;
                    }
                    // interaction is driven by onAfterPlayerAiStep
                    if (interactFuture != null && interactFuture.isDone()) {
                        interactFuture = null;
                        offers = null;
                        state = State.WAITING_FOR_TRADE_MENU;
                    }
                    return;
                }

                case WAITING_FOR_TRADE_MENU -> {
                    if (offers == null) {
                        return;
                    }

                    MerchantOffer offer = this.offers.stream()
                            .filter(o -> o.getResult().is(Items.ENCHANTED_BOOK))
                            .findFirst()
                            .orElse(null);
                    this.offers = null;

                    if (offer == null) {
                        // no enchanted book in trades
                        startBreakingLectern();
                        continue;
                    }

                    ItemEnchantments enchantments = offer.getResult().get(DataComponents.STORED_ENCHANTMENTS);
                    if (enchantments == null || enchantments.isEmpty()) {
                        stop("EnchantedBook with 0 enchantments");
                        return;
                    }

                    Enchantment enchantment = enchantments.keySet().stream().findFirst().get().value();
                    HolderLookup<Enchantment> lookup = mc.level.holderLookup(Registries.ENCHANTMENT);
                    Holder.Reference<Enchantment> holder = lookup.listElements().filter(ref -> ref.value() == enchantment).findFirst().get();

                    this.enchantmentId = holder.key().identifier().toString();
                    this.enchantmentName = enchantment.description().getString();
                    this.level = enchantments.getLevel(holder);
                    this.price = offer.getBaseCostA().getCount();

                    this.maxLevel = enchantment.getMaxLevel();
                    this.curse = holder.is(EnchantmentTags.CURSE);

                    // look at VillagerTrades.EnchantBookForEmeralds.getOffer
                    this.minPrice = 2 + this.level * 3;
                    this.maxPrice = 6 + this.level * 13;
                    if (holder.is(EnchantmentTags.DOUBLE_TRADE_PRICE)) {
                        this.minPrice *= 2;
                        this.maxPrice *= 2;
                    }
                    this.minPrice = Math.min(this.minPrice, 64);
                    this.maxPrice = Math.min(this.maxPrice, 64);

                    ScriptActivation<Runnable> script = this.script;
                    if (script != null) {
                        if (!script.run("trade evaluation", script.program)) {
                            stop("Script execution stopped");
                            return;
                        }
                    }

                    if (!active) {
                        return;
                    }

                    startBreakingLectern();
                }

                case BREAKING_LECTERN -> {
                    // breaking is driven by onAfterPlayerAiStep, block update is from server
                    if (lecternDestroyed) {
                        lecternDestroyed = false;
                        state = State.WAITING_FOR_PROFESSION_LOSE;
                    }
                    return;
                }
            }
        }
    }

    /**
     * Block update flags are set at any time, for example rejected placement gives air update, so the state waiting
     * for the flag reacts only to updates which arrived after it started
     */
    private void startPlacingLectern() {
        lecternPlaced = false;
        state = State.PLACING_LECTERN;
    }

    /** See {@link #startPlacingLectern()} */
    private void startBreakingLectern() {
        lecternDestroyed = false;
        state = State.BREAKING_LECTERN;
    }

    /** Runs here so rotation can be set for the position packet of this tick */
    private void onAfterPlayerAiStep() {
        if (!active || mc.level == null || mc.player == null || mc.gameMode == null) {
            stopLecternCalculator();
            return;
        }

        InteractionConfig config = getConfig().interaction();
        switch (state) {
            case PLACING_LECTERN, BREAKING_LECTERN -> getLecternCalculator(mc.level, mc.gameMode, mc.player, config).tick(true);
            case WAITING_FOR_PROFESSION_GAIN -> {
                stopLecternCalculator();
                if (interactFuture == null && isLibrarian(mc.level.getEntity(villagerId))) {
                    interactFuture = getVillagerCalculator(mc.level, mc.gameMode, mc.player, config).tick(true);
                }
            }
            default -> stopLecternCalculator();
        }
    }

    /** {@link com.zergatul.cheatutils.blocks.itemuse.ItemUseRequestProvider} for lectern calculator */
    private @Nullable ItemUseRequest getLecternRequest(BlockPos pos) {
        if (!pos.equals(this.pos) || mc.level == null) {
            return null;
        }

        BlockState blockState = mc.level.getBlockState(pos);
        return switch (state) {
            case PLACING_LECTERN -> blockState.canBeReplaced() ? PLACE_LECTERN : null;
            case BREAKING_LECTERN -> blockState.is(Blocks.LECTERN) ? BREAK_LECTERN : null;
            default -> null;
        };
    }

    private boolean isLibrarian(@Nullable Entity entity) {
        return entity instanceof Villager villager && villager.getVillagerData().profession().is(VillagerProfession.LIBRARIAN);
    }

    // calculators are reused between ticks, so they can keep working on the same target
    private ItemUseCalculator getLecternCalculator(ClientLevel level, MultiPlayerGameMode gameMode, LocalPlayer player, InteractionConfig config) {
        CachedCalculator<ItemUseCalculator> cached = lecternCalculator;
        if (cached != null && cached.matches(level, gameMode, player, config)) {
            return cached.calculator();
        }

        stopLecternCalculator();
        ItemUseCalculator calculator = ItemUseCalculator.create(level, gameMode, player, this::getLecternRequest, config);
        lecternCalculator = new CachedCalculator<>(level, gameMode, player, config, calculator);
        return calculator;
    }

    private AttackTargetCalculator getVillagerCalculator(ClientLevel level, MultiPlayerGameMode gameMode, LocalPlayer player, InteractionConfig config) {
        CachedCalculator<AttackTargetCalculator> cached = villagerCalculator;
        if (cached != null && cached.matches(level, gameMode, player, config)) {
            return cached.calculator();
        }

        // priority reads current villager id, negative priority skips entity
        AttackTargetCalculator calculator = AttackTargetCalculator.create(
                level, gameMode, player,
                entity -> entity.getId() == villagerId ? 0 : -1,
                entity -> true,
                config,
                EntityAction.INTERACT);
        villagerCalculator = new CachedCalculator<>(level, gameMode, player, config, calculator);
        return calculator;
    }

    /** Also releases breaking */
    private void stopLecternCalculator() {
        CachedCalculator<ItemUseCalculator> cached = lecternCalculator;
        if (cached != null) {
            cached.calculator().stop();
            lecternCalculator = null;
        }
    }

    private boolean onServerPacket(PacketListener listener, Packet<?> packet) {
        if (!active) {
            return true;
        }

        if (packet instanceof ClientboundOpenScreenPacket openScreenPacket) {
            if (openScreenPacket.getType() == MenuType.MERCHANT) {
                return false;
            }
        }

        if (packet instanceof ClientboundMerchantOffersPacket merchantOffersPacket) {
            offers = merchantOffersPacket.getOffers();
            PacketUtils.send(
                    Objects.requireNonNull(mc.player),
                    new ServerboundContainerClosePacket(merchantOffersPacket.getContainerId()));
            return true;
        }

        return true;
    }

    private void onBlockChanged(BlockUpdateEvent event) {
        if (active) {
            if (state == State.SETUP_WAITING_FOR_LECTERN_PLACE && event.state().getBlock() == Blocks.LECTERN) {
                pos = event.pos();
                lecternPlaced = true;
                return;
            }

            if (event.pos().equals(pos)) {
                if (event.state().isAir()) {
                    lecternDestroyed = true;
                }
                if (event.state().getBlock() == Blocks.LECTERN) {
                    lecternPlaced = true;
                }
            }
        }
    }

    private void onEntityInteract(Entity entity) {
        if (active && state == State.SETUP_WAITING_FOR_VILLAGER_INTERACT) {
            if (entity instanceof Villager) {
                villagerId = entity.getId();
                state = State.SETUP_WAITING_FOR_LECTERN_BREAK;
            }
        }
    }

    private void onPlayerLoggingOut() {
        stop("Logout");
        // calculators hold references to level and player, stop() clears them only when module is active
        lecternCalculator = null;
        villagerCalculator = null;
    }

    private void stop(String reason) {
        if (active) {
            stopReason = reason;
            state = State.STOPPED;
            active = false;
            interactFuture = null;
            stopLecternCalculator();
            villagerCalculator = null;
        }
    }

    private VillagerRollerConfig getConfig() {
        return settings.get();
    }

    private enum State {
        STOPPED,
        SETUP_WAITING_FOR_LECTERN_PLACE,
        SETUP_WAITING_FOR_VILLAGER_INTERACT,
        SETUP_WAITING_FOR_LECTERN_BREAK,
        WAITING_FOR_PROFESSION_LOSE,
        PLACING_LECTERN,
        WAITING_FOR_PROFESSION_GAIN,
        WAITING_FOR_TRADE_MENU,
        BREAKING_LECTERN
    }

    private record CachedCalculator<T>(
            ClientLevel level,
            MultiPlayerGameMode gameMode,
            LocalPlayer player,
            InteractionConfig config,
            T calculator) {

        public boolean matches(ClientLevel level, MultiPlayerGameMode gameMode, LocalPlayer player, InteractionConfig config) {
            return this.level == level && this.gameMode == gameMode && this.player == player && this.config.equals(config);
        }
    }

    private class ConfigWebApi extends WebApiBase {

        @Override
        public String getRoute() {
            return "villager-roller";
        }

        @Override
        public String get() {
            return gson.toJson(settings.get());
        }

        @Override
        public String post(String body) {
            VillagerRollerConfig.UpdateOptions options = gson.fromJson(body, VillagerRollerConfig.UpdateOptions.class);
            if (options != null) {
                settings.update(config -> config.withOptions(options));
            }
            return get();
        }
    }

    private final class StatusWebApi extends WebApiBase {

        @Override
        public String getRoute() {
            return "villager-roller-status";
        }

        @Override
        public String post(String body) {
            Request request = gson.fromJson(body, Request.class);
            ClientThread.run(() -> {
                if (request.start) {
                    VillagerRoller.this.start();
                }
                if (request.stop) {
                    VillagerRoller.this.stop();
                }
            });
            return "{}";
        }

        public record Request(boolean start, boolean stop) {}
    }

    private static final class CodeWebApi extends CodeWebApiBase {

        @Override
        public String getRoute() {
            return "villager-roller-code";
        }

        @Override
        protected ScriptType getScriptType() {
            return ScriptType.VILLAGER_ROLLER;
        }
    }
}