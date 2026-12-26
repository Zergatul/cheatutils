package com.zergatul.cheatutils.modules.esp;

import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import com.mojang.authlib.GameProfile;
import com.zergatul.cheatutils.collections.ImmutableList;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.concurrent.ClientTickEndExecutor;
import com.zergatul.cheatutils.configs.*;
import com.zergatul.cheatutils.configs.modules.EntityEspEntry;
import com.zergatul.cheatutils.configs.modules.EntityTitleConfig;
import com.zergatul.cheatutils.entities.EntityLike;
import com.zergatul.cheatutils.font.*;
import com.zergatul.cheatutils.common.events.RenderGuiEvent;
import com.zergatul.cheatutils.common.events.RenderWorldLastEvent;
import com.zergatul.cheatutils.modules.esp.entity.EntityEsp;
import com.zergatul.cheatutils.modules.esp.entity.EntityEspScriptRuntime;
import com.zergatul.cheatutils.modules.visuals.LogoutSpots;
import com.zergatul.cheatutils.ui.*;
import com.zergatul.cheatutils.web.WebApiRegistry;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.awt.*;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.List;
import java.util.concurrent.CompletableFuture;

@NullMarked
public class EntityTitle implements FontBackendHolder {

    public static final EntityTitle INSTANCE = new EntityTitle();

    private final SettingHandle<EntityTitleConfig> settings = Settings.get(EntityTitleConfig.class);
    private final Minecraft mc = Minecraft.getInstance();
    private final ArrayList<StylizedTextChunk> buffer = new ArrayList<>();
    private final StringBuilder builder = new StringBuilder();

    private final LoadingCache<UUID, Optional<String>> usernameCache = CacheBuilder
            .newBuilder()
            .expireAfterWrite(Duration.of(1, ChronoUnit.HOURS))
            .build(new CacheLoader<>() {
                @Override
                public Optional<String> load(UUID uuid) {
                    CompletableFuture.runAsync(() -> {
                        GameProfile profile = Minecraft.getInstance().getMinecraftSessionService().fillProfileProperties(new GameProfile(uuid, null), false);
                        if (profile.getName() == null) {
                            usernameCache.put(uuid, Optional.of(uuid.toString()));
                        } else {
                            usernameCache.put(uuid, Optional.of(profile.getName()));
                        }
                    });
                    return Optional.of("loading...");
                }
            });

    private final List<EntityEntry> entities = new ArrayList<>();

    private boolean titleFontChanged;
    private @Nullable CompletableFuture<FontBackend> titleFontBackendFuture;
    private @Nullable FontRenderer titleFontRenderer;

    private boolean enchantmentFontChanged;
    private @Nullable CompletableFuture<FontBackend> enchantmentFontBackendFuture;
    private @Nullable FontRenderer enchantmentFontRenderer;

    private EntityTitle() {
        Events.AfterRenderWorld.add(this::onRenderWorld);
        Events.PreRenderGui.add(this::onRenderGui);
        settings.observe(this::onConfigChanged);

        WebApiRegistry.INSTANCE.register("entity-title", settings, EntityTitleConfig.class);

        FontBackendHolders.add(this);
    }

    public SettingHandle<EntityTitleConfig> getSettings() {
        return settings;
    }

    @Override
    public boolean uses(FontBackend backend) {
        if (titleFontRenderer != null && titleFontRenderer.uses(backend)) {
            return true;
        }
        if (enchantmentFontRenderer != null && enchantmentFontRenderer.uses(backend)) {
            return true;
        }
        return false;
    }

    private void onConfigChanged(SettingNotificationReason reason, EntityTitleConfig prev, EntityTitleConfig curr) {
        ClientTickEndExecutor.INSTANCE.execute(() -> {
            switch (reason) {
                case INITIAL -> {
                    titleFontChanged = true;
                    enchantmentFontChanged = true;
                }
                case PROFILE_LOAD, UPDATE -> {
                    if (!prev.titleFont().equals(curr.titleFont())) {
                        titleFontChanged = true;
                    }
                    if (!prev.enchantmentFont().equals(curr.enchantmentFont())) {
                        enchantmentFontChanged = true;
                    }
                }
            }
        });
    }

    private void onRenderWorld(RenderWorldLastEvent event) {
        entities.clear();
        if (mc.level == null) {
            return;
        }

        if (!EntityEsp.INSTANCE.isEnabled() || !EspGlobal.enabled) {
            return;
        }

        ImmutableList<EntityEspEntry> entityConfigs = EntityEsp.INSTANCE.getSettings().get().entries();

        Vec3 view = event.getCamera().getPosition();
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity == mc.player && mc.options.getCameraType() == CameraType.FIRST_PERSON) {
                continue;
            }

            Vec3 pos = entity.getPosition(event.getTickDelta());
            double distanceSqr = pos.distanceToSqr(view);

            boolean drawTitles = false;
            boolean showDefaultNames = false;
            boolean showHp = false;
            boolean showEquippedItems = false;
            boolean useRaw = false;
            boolean showOwner = false;
            StylizedText title = null;
            for (EntityEspEntry entityConfig : entityConfigs) {
                if (!entityConfig.enabled() || !entityConfig.drawTitles()) {
                    continue;
                }
                if (!entityConfig.isValidEntity(entity)) {
                    continue;
                }

                if (distanceSqr < entityConfig.maxDistance() * entityConfig.maxDistance()) {
                    drawTitles = true;
                    showDefaultNames |= entityConfig.showDefaultNames();
                    useRaw |= entityConfig.useRawNames();
                    showHp |= entityConfig.showHp();
                    showEquippedItems |= entityConfig.showEquippedItems();
                    showOwner |= entityConfig.showOwner();
                    if (title == null) {
                        title = EntityEspScriptRuntime.INSTANCE.getTitleOverride(entityConfig, entity);
                    }
                }
            }

            if (drawTitles) {
                pos = pos.add(-view.x, -view.y + entity.getBbHeight(), -view.z);
                entities.add(new EntityEntry(
                        EntityLike.fromEntity(entity),
                        pos,
                        distanceSqr,
                        showDefaultNames,
                        useRaw,
                        showHp,
                        showEquippedItems,
                        showOwner,
                        title,
                        null));
            }
        }

        addDisconnectedPlayers(view);

        entities.sort((e1, e2) -> -Double.compare(e1.distanceSqr, e2.distanceSqr));
    }

    private void onRenderGui(RenderGuiEvent event) {
        if (!EspGlobal.enabled) {
            return;
        }
        if (entities.isEmpty()) {
            return;
        }

        EntityTitleConfig config = settings.get();

        if (titleFontChanged) {
            titleFontBackendFuture = FontLibrary.INSTANCE.createBackend(config.titleFont().asFontParameters());
            // titleFontRenderer = null; // more smooth transition, but shows prev font for few frames?
            titleFontChanged = false;
        }

        if (enchantmentFontChanged) {
            enchantmentFontBackendFuture = FontLibrary.INSTANCE.createBackend(config.enchantmentFont().asFontParameters());
            // enchantmentFontRenderer = null; // more smooth transition, but shows prev font for few frames?
            enchantmentFontChanged = false;
        }

        if (titleFontBackendFuture != null) {
            if (titleFontBackendFuture.isDone()) {
                titleFontRenderer = titleFontBackendFuture.join().createFontRenderer(config.titleFont().asFontRenderDetails());
                titleFontBackendFuture = null;
            }
        }
        if (enchantmentFontBackendFuture != null) {
            if (enchantmentFontBackendFuture.isDone()) {
                enchantmentFontRenderer = enchantmentFontBackendFuture.join().createFontRenderer(config.enchantmentFont().asFontRenderDetails());
                enchantmentFontBackendFuture = null;
            }
        }
        if (titleFontRenderer == null) {
            return;
        }

        int scale = (int) mc.getWindow().getGuiScale(); // currently it is always integer
        int scrWidth = mc.getWindow().getWidth();
        int scrHeight = mc.getWindow().getHeight();
        int halfScrWidth = scrWidth / 2;
        int halfScrHeight = scrHeight / 2;

        Matrix4f matrix = new Matrix4f();
        matrix.ortho(-halfScrWidth, scrWidth - halfScrWidth, scrHeight - halfScrHeight, -halfScrHeight, -1, 1);

        RenderingContext context = new RenderingContext(event.graphics(), matrix, halfScrWidth, halfScrHeight, config.itemScale());

        List<ItemStack> items = new ArrayList<>();
        List<List<EnchantmentEntry>> enchantments = new ArrayList<>();

        for (EntityEntry entry : entities) {
            Vector4f v1 = event.getWorldPoseMatrix().transform(new Vector4f((float)entry.position.x, (float)entry.position.y, (float)entry.position.z, 1));
            Vector4f v2 = event.getWorldProjectionMatrix().transform(v1);
            if (v2.z <= 0) {
                continue; // behind
            }

            int xc = Math.round(v2.x / v2.w * halfScrWidth);
            int yc = Math.round(-v2.y / v2.w * halfScrHeight);

            StylizedText text = getEntityText(config, entry);
            FlexColumnElement flex = new FlexColumnElement().setGap(context.getScale());

            if (text != null) {
                flex.append(
                        new DivisionElement()
                                .setMargin(context.getScale())
                                .setBackgroundColor(Color.BLACK.getRGB() & 0x40000000)
                                .setContent(
                                        new TextElement(titleFontRenderer, text)
                                                .setCompactHeight(true)));
            }

            if (entry.showOwner) {
                UUID owner = entry.entityLike.getOwner();
                if (owner != null) {
                    usernameCache.getUnchecked(owner).ifPresent(s -> {
                        flex.insertAt(0, new DivisionElement()
                                .setMargin(context.getScale())
                                .setBackgroundColor(Color.BLACK.getRGB() & 0x40000000)
                                .setContent(
                                        new TextElement(titleFontRenderer, StylizedText.of("Owner: " + s))
                                                .setCompactHeight(true)));
                    });
                }
            }

            if (entry.showEquippedItems && enchantmentFontRenderer != null) {
                entry.entityLike.collectEquipment(items);

                if (!items.isEmpty()) {
                    LivingEntity owner = entry.entityLike.getEquipmentOwner();

                    int maxEnchantments = 0;
                    enchantments.clear();
                    for (ItemStack item : items) {
                        List<EnchantmentEntry> entries = getEnchantments(item);
                        enchantments.add(entries);
                        if (entries.size() > maxEnchantments) {
                            maxEnchantments = entries.size();
                        }
                    }

                    TableElement table = new TableElement(1 + maxEnchantments, items.size());
                    //table.setBorderWidth(1);
                    for (int i = 0; i < items.size(); i++) {
                        List<EnchantmentEntry> itemEnchantments = enchantments.get(i);
                        for (int j = 0; j < itemEnchantments.size(); j++) {
                            table.setContent(maxEnchantments - itemEnchantments.size() + j, i,
                                    new TextElement(enchantmentFontRenderer, itemEnchantments.get(j).getText()));
                        }
                        table.setContent(maxEnchantments, i, new ItemStackElement(owner, items.get(i)));
                    }

                    flex.insertAt(0, table);
                }
            }

            context.render(flex, xc, yc - scale, HorizontalAlign.CENTER, VerticalAlign.BOTTOM);
        }
    }

    private void addDisconnectedPlayers(Vec3 view) {
        List<EntityLike> players = LogoutSpots.INSTANCE.getDisconnectedPlayers();
        if (players.isEmpty()) {
            return;
        }

        boolean drawTitles = false;
        boolean showDefaultNames = false;
        boolean showHp = false;
        boolean showEquippedItems = false;
        boolean useRaw = false;
        boolean showOwner = false;

        for (EntityEspEntry entityConfig : EntityEsp.INSTANCE.getSettings().get().entries()) {
            if (!entityConfig.enabled() || !entityConfig.drawTitles()) {
                continue;
            }
            if (entityConfig.type().isAssignableFrom(RemotePlayer.class)) {
                drawTitles = true;
                showDefaultNames |= entityConfig.showDefaultNames();
                useRaw |= entityConfig.useRawNames();
                showHp |= entityConfig.showHp();
                showEquippedItems |= entityConfig.showEquippedItems();
                showOwner |= entityConfig.showOwner();
            }
        }

        if (drawTitles) {
            for (EntityLike player : players) {
                Vec3 pos = player.getPosition().add(-view.x, -view.y + player.getHeight(), -view.z);
                entities.add(new EntityEntry(
                        player,
                        pos,
                        player.getPosition().distanceToSqr(view),
                        showDefaultNames,
                        useRaw,
                        showHp,
                        showEquippedItems,
                        showOwner,
                        null,
                        player.getTitleSuffix()));
            }
        }
    }

    private @Nullable StylizedText getEntityText(EntityTitleConfig config, EntityEntry entry) {
        if (entry.title != null) {
            return entry.title;
        }

        Component component;
        if (entry.showDefaultNames) {
            component = entry.entityLike.getDisplayName();
        } else {
            component = entry.entityLike.hasCustomName() ? entry.entityLike.getDisplayName() : null;
        }

        StylizedText text = null;
        if (component != null) {
            if (entry.useRaw) {
                String value = component.getString();
                if (!value.isEmpty()) {
                    text = StylizedText.of(value);
                }
            } else {
                buffer.clear();
                builder.delete(0, builder.length());
                FormattedCharSequence sequence = component.getVisualOrderText();
                ColorHolder last = new ColorHolder();
                sequence.accept((unknown, style, character) -> {
                    int color = style.getColor() != null ? (style.getColor().getValue() | 0xFF000000) : Color.WHITE.getRGB();
                    if (last.color != color) {
                        if (!builder.isEmpty()) {
                            buffer.add(new StylizedTextChunk(builder.toString(), last.color));
                            builder.delete(0, builder.length());
                        }
                    }
                    last.color = color;
                    builder.append((char) character);
                    return true;
                });
                if (!builder.isEmpty()) {
                    buffer.add(new StylizedTextChunk(builder.toString(), last.color));
                }
                if (!buffer.isEmpty()) {
                    text = new StylizedText();
                    text.chunks.addAll(buffer);
                }
            }
        }

        if (entry.showHp && entry.entityLike.hasHealth()) {
            if (text == null) {
                text = new StylizedText();
                text.append(config.hpPrefix(), 0xFFFF5555);
            } else {
                text.append(" " + config.hpPrefix(), 0xFFFF5555);
            }
            text.append(String.valueOf(entry.entityLike.getHealth()), Color.WHITE.getRGB());

            int absorption = entry.entityLike.getAbsorption();
            if (absorption > 0) {
                text.append("+" + absorption, Color.YELLOW.getRGB());
            }
        }

        if (entry.suffix != null) {
            if (text == null) {
                text = entry.suffix;
            } else {
                text.append(entry.suffix);
            }
        }

        return text;
    }

    private List<EnchantmentEntry> getEnchantments(ItemStack itemStack) {
        if (!itemStack.isEnchanted()) {
            return List.of();
        }

        List<EnchantmentEntry> result = new ArrayList<>();
        EnchantmentHelper.getEnchantments(itemStack).forEach((enchantment, level) -> {
            result.add(new EnchantmentEntry(BuiltInRegistries.ENCHANTMENT.getKey(enchantment), level));
        });

        result.sort(Comparator.comparingInt(e -> e.priority));
        return result;
    }

    private record EntityEntry(
            EntityLike entityLike,
            Vec3 position,
            double distanceSqr,
            boolean showDefaultNames,
            boolean useRaw,
            boolean showHp,
            boolean showEquippedItems,
            boolean showOwner,
            @Nullable StylizedText title,
            @Nullable StylizedText suffix
    ) {}

    private static class EnchantmentEntry {

        private static final Map<ResourceLocation, EnchantmentDisplayEntry> displayMap = Map.ofEntries(
                Map.entry(key(Enchantments.ALL_DAMAGE_PROTECTION), new EnchantmentDisplayEntry("Pr")),
                Map.entry(key(Enchantments.FIRE_PROTECTION), new EnchantmentDisplayEntry("FP")),
                Map.entry(key(Enchantments.BLAST_PROTECTION), new EnchantmentDisplayEntry("BP")),
                Map.entry(key(Enchantments.PROJECTILE_PROTECTION), new EnchantmentDisplayEntry("PP")),

                Map.entry(key(Enchantments.THORNS), new EnchantmentDisplayEntry("Th")),

                Map.entry(key(Enchantments.FALL_PROTECTION), new EnchantmentDisplayEntry("Fe")),
                Map.entry(key(Enchantments.RESPIRATION), new EnchantmentDisplayEntry("Re")),
                Map.entry(key(Enchantments.AQUA_AFFINITY), new EnchantmentDisplayEntry("Aq")),
                Map.entry(key(Enchantments.DEPTH_STRIDER), new EnchantmentDisplayEntry("De")),
                Map.entry(key(Enchantments.FROST_WALKER), new EnchantmentDisplayEntry("Fr")),
                Map.entry(key(Enchantments.SOUL_SPEED), new EnchantmentDisplayEntry("So")),
                Map.entry(key(Enchantments.SWIFT_SNEAK), new EnchantmentDisplayEntry("Sn")),

                Map.entry(key(Enchantments.SHARPNESS), new EnchantmentDisplayEntry("Sh")),
                Map.entry(key(Enchantments.SMITE), new EnchantmentDisplayEntry("Sm")),
                Map.entry(key(Enchantments.BANE_OF_ARTHROPODS), new EnchantmentDisplayEntry("Ar")),
                Map.entry(key(Enchantments.FIRE_ASPECT), new EnchantmentDisplayEntry("Fi")),
                Map.entry(key(Enchantments.KNOCKBACK), new EnchantmentDisplayEntry("Kn")),
                Map.entry(key(Enchantments.MOB_LOOTING), new EnchantmentDisplayEntry("Lo")),
                Map.entry(key(Enchantments.SWEEPING_EDGE), new EnchantmentDisplayEntry("Sw")),

                Map.entry(key(Enchantments.SILK_TOUCH), new EnchantmentDisplayEntry("Si")),
                Map.entry(key(Enchantments.BLOCK_FORTUNE), new EnchantmentDisplayEntry("Fo")),
                Map.entry(key(Enchantments.BLOCK_EFFICIENCY), new EnchantmentDisplayEntry("Ef")),

                Map.entry(key(Enchantments.POWER_ARROWS), new EnchantmentDisplayEntry("Po")),
                Map.entry(key(Enchantments.PUNCH_ARROWS), new EnchantmentDisplayEntry("Pu")),
                Map.entry(key(Enchantments.INFINITY_ARROWS), new EnchantmentDisplayEntry("In")),
                Map.entry(key(Enchantments.FLAMING_ARROWS), new EnchantmentDisplayEntry("Fl")),
                Map.entry(key(Enchantments.FISHING_LUCK), new EnchantmentDisplayEntry("Lc")),
                Map.entry(key(Enchantments.FISHING_SPEED), new EnchantmentDisplayEntry("Lr")),
                Map.entry(key(Enchantments.LOYALTY), new EnchantmentDisplayEntry("Lo")),
                Map.entry(key(Enchantments.IMPALING), new EnchantmentDisplayEntry("Im")),
                Map.entry(key(Enchantments.RIPTIDE), new EnchantmentDisplayEntry("Ri")),
                Map.entry(key(Enchantments.CHANNELING), new EnchantmentDisplayEntry("Ch")),
                Map.entry(key(Enchantments.MULTISHOT), new EnchantmentDisplayEntry("Mu")),
                Map.entry(key(Enchantments.QUICK_CHARGE), new EnchantmentDisplayEntry("Qu")),
                Map.entry(key(Enchantments.PIERCING), new EnchantmentDisplayEntry("Pi")),

                Map.entry(key(Enchantments.UNBREAKING), new EnchantmentDisplayEntry("Un")),

                Map.entry(key(Enchantments.MENDING), new EnchantmentDisplayEntry("Me")),
                Map.entry(key(Enchantments.VANISHING_CURSE), new EnchantmentDisplayEntry("Va", Color.RED)),
                Map.entry(key(Enchantments.BINDING_CURSE), new EnchantmentDisplayEntry("Bi", Color.RED)));

        private static ResourceLocation key(Enchantment enchantment) {
            return BuiltInRegistries.ENCHANTMENT.getKey(enchantment);
        }

        public final String text;
        public final int level;
        public final Color color;
        public final int priority;

        public EnchantmentEntry(ResourceLocation id, int level) {
            EnchantmentDisplayEntry entry = displayMap.get(id);
            if (entry != null) {
                text = entry.text;
                color = entry.color;
                priority = entry.priority;
            } else {
                text = id.toString();
                color = Color.YELLOW;
                priority = 100;
            }
            this.level = level;
        }

        public StylizedText getText() {
            StylizedText stylizedText = StylizedText.of(text, color.getRGB());
            stylizedText.append(Integer.toString(level), 0xFF00FFFF);
            return stylizedText;
        }
    }

    private record EnchantmentDisplayEntry(String text, Color color, int priority) {

        private static int index;

        public EnchantmentDisplayEntry(String text, Color color) {
            this(text, color, ++index);
        }

        public EnchantmentDisplayEntry(String text) {
            this(text, Color.WHITE, ++index);
        }
    }

    private static class ColorHolder {
        public int color;
    }
}