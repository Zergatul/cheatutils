package com.zergatul.cheatutils.modules.esp.phantom;

import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.Lifecycle;
import com.zergatul.cheatutils.Constants;
import com.zergatul.cheatutils.mixins.common.accessors.HolderSetNamedAccessor;
import net.minecraft.SystemReport;
import net.minecraft.commands.Commands;
import net.minecraft.core.HolderSet;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.Services;
import net.minecraft.server.TickTask;
import net.minecraft.server.WorldLoader;
import net.minecraft.server.WorldStem;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.level.progress.LoggingLevelLoadListener;
import net.minecraft.server.notifications.EmptyNotificationService;
import net.minecraft.server.notifications.NotificationManager;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.PlayerList;
import net.minecraft.util.Util;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.debugchart.LocalSampleLogger;
import net.minecraft.util.debugchart.SampleLogger;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelDataAndDimensions;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.PlayerDataStorage;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.net.Proxy;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * Server that only generates chunks. It never runs the vanilla server loop and never ticks its levels.
 * Mixins from {@code mixins.common.phantom} recognize this server and keep it away from the disk
 * and from the global state it would share with the client.
 * Unless stated otherwise, methods should be called from the thread that created the server.
 */
@NullMarked
public class PhantomMinecraftServer extends MinecraftServer {

    // Vanilla still looks for existing world data on disk. Never point it at a predictable save directory.
    public static final String LEVEL_ID = Constants.MOD_ID + "-phantom-server-" + UUID.randomUUID();

    // terrain, structures and features are generated at this point, only lighting and entities are missing
    private static final ChunkStatus CHUNK_STATUS = ChunkStatus.FEATURES;

    // vanilla methods define ticket level as a distance from the fully loaded chunk
    private static final int TICKET_RADIUS = ChunkLevel.byStatus(FullChunkStatus.FULL) - ChunkLevel.byStatus(CHUNK_STATUS);

    private final CloseableResourceManager resourceManager;
    private final SampleLogger tickTimeLogger = new LocalSampleLogger(1);
    private volatile @Nullable Throwable generationFailure;

    private PhantomMinecraftServer(Thread thread, LevelStorageSource.LevelStorageAccess storage, PackRepository packs, WorldStem stem) {
        super(
                thread,
                storage,
                packs,
                stem,
                Optional.empty(),
                Proxy.NO_PROXY,
                DataFixers.getDataFixer(),
                new Services(null, null, null, null, null),
                LoggingLevelLoadListener.forDedicatedServer(),
                false,
                new NotificationManager(),
                DEFAULT_MIN_REKEY_TIME_MS);
        this.resourceManager = stem.resourceManager();
    }

    /** Current thread becomes the server thread. */
    public static PhantomMinecraftServer create(LevelStorageSource storageSource, long seed) throws IOException, InterruptedException {
        PackRepository packs = ServerPacksSource.createVanillaTrustedRepository();
        WorldStem stem = loadWorldStem(packs, seed);
        try {
            PhantomMinecraftServer server = new PhantomMinecraftServer(Thread.currentThread(), storageSource.createAccess(LEVEL_ID), packs, stem);
            server.setPlayerList(new PhantomPlayerList(server, server.registries(), server.playerDataStorage));
            // skips searching for the spawn point, which generates chunks
            server.getWorldData().overworldData().setInitialized(true);
            server.createLevels();
            return server;
        } catch (Throwable throwable) {
            stem.resourceManager().close();
            throw throwable;
        }
    }

    private static WorldStem loadWorldStem(PackRepository packs, long seed) throws InterruptedException {
        WorldLoader.InitConfig config = new WorldLoader.InitConfig(
                new WorldLoader.PackConfig(packs, WorldDataConfiguration.DEFAULT, false, false),
                Commands.CommandSelection.INTEGRATED,
                LevelBasedPermissionSet.GAMEMASTER);

        // The last loading stage should run on this thread: MixinReloadableServerResources detects phantom server by its thread
        BlockingQueue<Runnable> tasks = new LinkedBlockingQueue<>();
        CompletableFuture<WorldStem> future = WorldLoader.load(
                config,
                context -> createWorldData(context, seed),
                WorldStem::new,
                Util.backgroundExecutor(),
                tasks::add);
        // wakes up the loop below
        future.whenComplete((_, _) -> tasks.add(() -> {}));
        while (!future.isDone()) {
            tasks.take().run();
        }
        return future.join();
    }

    private static WorldLoader.DataLoadOutput<LevelDataAndDimensions.WorldDataAndGenSettings> createWorldData(WorldLoader.DataLoadContext context, long seed) {
        LevelSettings settings = new LevelSettings(
                LEVEL_ID,
                GameType.SURVIVAL,
                LevelSettings.DifficultySettings.DEFAULT,
                false,
                context.dataConfiguration());
        WorldDimensions dimensions = WorldPresets.createNormalWorldDimensions(context.datapackWorldRegistries());
        WorldDimensions.Complete complete = dimensions.bake(new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.stable()).freeze());
        return new WorldLoader.DataLoadOutput<>(
                new LevelDataAndDimensions.WorldDataAndGenSettings(
                        new PrimaryLevelData(settings, complete.specialWorldProperty(), complete.lifecycle()),
                        new WorldGenSettings(new WorldOptions(seed, true, false), dimensions)),
                complete.dimensionsRegistryAccess());
    }

    /**
     * Vanilla replaces tags and item components of the static registries when it finishes loading of server resources.
     * The client uses these registries too, so we only bind tags that belong to the new server,
     * using contents that the client currently has.
     */
    public static <T> void bindTags(Registry.PendingTags<T> pendingTags) {
        @SuppressWarnings("unchecked")
        Registry<T> registry = (Registry<T>) BuiltInRegistries.REGISTRY.getValue(pendingTags.key().identifier());
        assert registry != null;

        pendingTags.lookup().listTags().forEach(tag -> {
            HolderSet.Named<T> clientTag = registry.get(tag.key()).orElse(null);
            if (clientTag != tag) {
                @SuppressWarnings("unchecked")
                HolderSetNamedAccessor<T> accessor = (HolderSetNamedAccessor<T>) tag;
                accessor.bind_CU(clientTag == null ? List.of() : clientTag.stream().toList());
            }
        });
    }

    /** Generates the chunk and keeps it in memory until {@link #releaseChunk} is called. */
    public ChunkAccess loadChunk(ServerLevel level, ChunkPos pos) {
        // ticket doesn't trigger generation at this status
        level.getChunkSource().addTicketWithRadius(TicketType.PLAYER_LOADING, pos, TICKET_RADIUS);
        ChunkAccess chunk = level.getChunkSource().getChunk(pos.x(), pos.z(), CHUNK_STATUS, true);
        assert chunk != null;
        return chunk;
    }

    /** Memory is released during the next {@link #update} calls. */
    public void releaseChunk(ServerLevel level, ChunkPos pos) {
        level.getChunkSource().removeTicketWithRadius(TicketType.PLAYER_LOADING, pos, TICKET_RADIUS);
    }

    /** Parts of the vanilla server tick which are required to release memory. */
    public void update() {
        // queued tasks hold references to chunks
        runAllTasks();
        for (ServerLevel level : getAllLevels()) {
            // unloads chunks without tickets
            level.getChunkSource().tick(() -> true, false);
            // releases buffers used by terrain generation
            level.getChunkSource().randomState().garbageCollect();
        }
    }

    /** Does the same as vanilla when the container is opened for the first time. */
    public List<ItemStack> generateLoot(ResourceKey<Level> dimension, PhantomContainer container, RegistryAccess clientRegistries) {
        ServerLevel level = getLevel(dimension);
        assert level != null;

        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(container.pos()))
                .create(LootContextParamSets.CHEST);
        SimpleContainer items = new SimpleContainer(PhantomContainer.SIZE);
        reloadableRegistries().getLootTable(container.lootTable()).fill(items, params, container.lootTableSeed());

        // enchantments and other components refer to the registries of this server
        DynamicOps<Tag> serverOps = registryAccess().createSerializationContext(NbtOps.INSTANCE);
        DynamicOps<Tag> clientOps = clientRegistries.createSerializationContext(NbtOps.INSTANCE);
        return items.getItems().stream()
                .map(stack -> ItemStack.OPTIONAL_CODEC.encodeStart(serverOps, stack).getOrThrow())
                .map(tag -> ItemStack.OPTIONAL_CODEC.parse(clientOps, tag).getOrThrow())
                .toList();
    }

    /** Vanilla keeps more chunks than requested, because generation depends on the neighbors. */
    public int getChunkHoldersCount() {
        int count = 0;
        for (ServerLevel level : getAllLevels()) {
            count += level.getChunkSource().getLoadedChunksCount();
        }
        return count;
    }

    public void dispose() {
        resourceManager.close();
    }

    /** Any thread. */
    public void onGenerationFailure(Throwable throwable) {
        // next failures are consequences of the first one
        if (generationFailure == null) {
            generationFailure = throwable;
        }
    }

    public @Nullable Throwable getGenerationFailure() {
        return generationFailure;
    }

    @Override
    protected boolean shouldRun(TickTask task) {
        // vanilla postpones tasks depending on the time left in the current tick
        return true;
    }

    @Override
    protected boolean initServer() {
        return false;
    }

    @Override
    public LevelBasedPermissionSet operatorUserPermissions() {
        return LevelBasedPermissionSet.ALL;
    }

    @Override
    public PermissionSet getFunctionCompilationPermissions() {
        return LevelBasedPermissionSet.GAMEMASTER;
    }

    @Override
    public boolean shouldRconBroadcast() {
        return false;
    }

    @Override
    protected SampleLogger getTickTimeLogger() {
        return tickTimeLogger;
    }

    @Override
    public boolean isTickTimeLoggingEnabled() {
        return false;
    }

    @Override
    public SystemReport fillServerSystemReport(SystemReport report) {
        return report;
    }

    @Override
    public boolean isDedicatedServer() {
        return false;
    }

    @Override
    public int getRateLimitPacketsPerSecond() {
        return 0;
    }

    @Override
    public int getCommandSpamThresholdSeconds() {
        return 0;
    }

    @Override
    public int getChatSpamThresholdSeconds() {
        return 0;
    }

    @Override
    public boolean useNativeTransport() {
        return false;
    }

    @Override
    public boolean isPublished() {
        return false;
    }

    @Override
    public int getMaxPlayers() {
        return 0;
    }

    @Override
    public boolean shouldInformAdmins() {
        return false;
    }

    @Override
    public boolean isSingleplayerOwner(NameAndId nameAndId) {
        return false;
    }

    // Not anonymous: javac copies constructor parameters of anonymous classes from the superclass, including their flags.
    // They are different in Minecraft jars of mod loaders, and universal jar requires identical classes.
    private static class PhantomPlayerList extends PlayerList {

        private PhantomPlayerList(MinecraftServer server, LayeredRegistryAccess<RegistryLayer> registries, PlayerDataStorage playerIo) {
            super(server, registries, playerIo, new EmptyNotificationService());
        }
    }
}