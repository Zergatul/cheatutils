package com.zergatul.cheatutils.clienttest;

import com.mojang.authlib.GameProfile;
import com.zergatul.cheatutils.clienttest.mixins.ClientChunkCacheStorageInvoker;
import com.zergatul.cheatutils.clienttest.mixins.ClientPacketListenerAccessor;
import com.zergatul.cheatutils.clienttest.mixins.PlayerInfoInvoker;
import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.mixins.common.accessors.ClientChunkCacheAccessor;
import net.minecraft.client.ClientRecipeBook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.CommonListenerCookie;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.chat.ChatAbilities;
import net.minecraft.client.player.ItemActivation;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.telemetry.TelemetryEventSender;
import net.minecraft.client.telemetry.WorldSessionTelemetryManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.ServerLinks;
import net.minecraft.stats.StatsCounter;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.dimension.DimensionType;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A level created by {@link ClientSession#join} or {@link ClientSession#changeDimension},
 * with vanilla chunk storage and entity storage.
 * <p>
 * Chunks in a square around chunk 0,0 are loaded and empty. Blocks are set without neighbor and shape updates,
 * like a structure, so the world looks exactly as built. Entities are added the same way spawn packets add them.
 * Local player is in survival mode at 0,{@value #DEFAULT_Y},0.
 */
public final class ClientWorld {

    public static final String PLAYER_NAME = "Player";
    public static final int DEFAULT_Y = 64;

    private static final @Block.UpdateFlags int BUILD_FLAGS = Block.UPDATE_SKIP_ALL_SIDEEFFECTS;

    private final TestConnection connection;
    private final ClientPacketListener listener;
    private final ClientLevel level;
    private final MultiPlayerGameMode gameMode;
    private LocalPlayer player;
    private final int chunkRadius;
    private int nextEntityId = 2; // local player has id 1

    ClientWorld(int chunkRadius, ResourceKey<Level> dimension, @Nullable ClientWorld previous) {
        Minecraft mc = Minecraft.getInstance();
        RegistryAccess.Frozen registries = VanillaData.registryAccess();
        this.chunkRadius = chunkRadius;

        if (previous == null) {
            GameProfile profile = createProfile(PLAYER_NAME);
            connection = new TestConnection();
            listener = new ClientPacketListener(mc, connection.connection(), createCookie(profile, registries));
            addPlayerInfo(profile, GameType.SURVIVAL);
            mc.gameMode = gameMode = new MultiPlayerGameMode(mc, listener);
        } else {
            connection = previous.connection;
            listener = previous.listener;
            gameMode = previous.gameMode;
        }

        // Vanilla dimensions and their dimension types share the same identifier.
        Holder<DimensionType> dimensionType = registries.lookupOrThrow(Registries.DIMENSION_TYPE)
                .getOrThrow(ResourceKey.create(Registries.DIMENSION_TYPE, dimension.identifier()));
        int seaLevel = dimension == Level.NETHER ? 32 : dimension == Level.END ? 0 : 63;
        ClientLevel.ClientLevelData levelData = new ClientLevel.ClientLevelData(Difficulty.NORMAL, false, false);
        level = new ClientLevel(listener, levelData, dimension, dimensionType, chunkRadius, chunkRadius, null, seaLevel);
        ((ClientPacketListenerAccessor) listener).setLevelData_Test(levelData);
        ((ClientPacketListenerAccessor) listener).setLevel_Test(level);
        // Both handleLogin and handleRespawn install the level before creating the new player.
        mc.setLevel(level);
        player = createPlayer(previous == null ? null : previous.player);

        for (int x = -chunkRadius; x <= chunkRadius; x++) {
            for (int z = -chunkRadius; z <= chunkRadius; z++) {
                loadChunk(x, z);
            }
        }
    }

    private static CommonListenerCookie createCookie(GameProfile profile, RegistryAccess.Frozen registries) {
        return new CommonListenerCookie(
                null,
                profile,
                new WorldSessionTelemetryManager(TelemetryEventSender.DISABLED, false, null, null, UUID.randomUUID()),
                registries,
                FeatureFlags.DEFAULT_FLAGS,
                null,
                null,
                null,
                Map.of(),
                null,
                Map.of(),
                ServerLinks.EMPTY,
                Map.of(),
                false,
                null);
    }

    private LocalPlayer createPlayer(@Nullable LocalPlayer previous) {
        Minecraft mc = Minecraft.getInstance();
        // gameMode.createPlayer computes chat abilities from options
        LocalPlayer player = new LocalPlayer(
                mc, level, listener,
                previous == null ? new StatsCounter() : previous.getStats(),
                previous == null ? new ClientRecipeBook() : previous.getRecipeBook(),
                Input.EMPTY, false, ChatAbilities.NO_RESTRICTIONS,
                previous == null ? new ItemActivation() : previous.itemActivation());
        mc.player = player;
        player.setYRot(-180);
        // Player.aiStep keeps it equal to yRot, modules read client rotation from head
        player.setYHeadRot(player.getYRot());
        player.resetPos();
        if (previous == null) {
            Events.ClientPlayerLoggingIn.trigger(connection.connection());
        }
        player.setId(previous == null ? 1 : previous.getId());
        level.addEntity(player);
        gameMode.adjustPlayer(player);
        gameMode.setLocalMode(GameType.SURVIVAL, null);
        player.snapTo(0.5, DEFAULT_Y, 0.5);
        return player;
    }

    LocalPlayer respawn() {
        player = createPlayer(player);
        return player;
    }

    void closeConnection() {
        connection.close();
        listener.close();
    }

    public ClientLevel level() {
        return level;
    }

    public LocalPlayer player() {
        return player;
    }

    public MultiPlayerGameMode gameMode() {
        return gameMode;
    }

    public ClientPacketListener listener() {
        return listener;
    }

    public int chunkRadius() {
        return chunkRadius;
    }

    /** Packets sent since the previous call, oldest first. */
    public List<Packet<?>> takeSentPackets() {
        return connection.takeSentPackets();
    }

    public void clearSentPackets() {
        connection.clearSentPackets();
    }

    public void setBlock(int x, int y, int z, Block block) {
        setBlock(x, y, z, block.defaultBlockState());
    }

    public void setBlock(int x, int y, int z, BlockState state) {
        BlockPos pos = new BlockPos(x, y, z);
        // ClientLevel.hasChunk is always true
        if (!level.getChunkSource().hasChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z))) {
            throw new IllegalArgumentException("Chunk is not loaded: " + pos);
        }
        level.setBlock(pos, state, BUILD_FLAGS);
    }

    public void fill(int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
        fill(x1, y1, z1, x2, y2, z2, block.defaultBlockState());
    }

    public void fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockState state) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                    setBlock(x, y, z, state);
                }
            }
        }
    }

    /** Assigns next entity id, like the server does, and adds entity to the level. */
    public <T extends Entity> T addEntity(T entity) {
        entity.setId(nextEntityId++);
        level.addEntity(entity);
        return entity;
    }

    /** Survival player with a player list entry, like the server sends it. */
    public RemotePlayer addPlayer(String name, double x, double y, double z) {
        GameProfile profile = createProfile(name);
        addPlayerInfo(profile, GameType.SURVIVAL);
        RemotePlayer other = new RemotePlayer(level, profile);
        other.snapTo(x, y, z);
        return addEntity(other);
    }

    /** Crystal standing on top of the block at x,y,z. */
    public EndCrystal addEndCrystal(int x, int y, int z) {
        return addEntity(new EndCrystal(level, x + 0.5, y + 1, z + 0.5));
    }

    /**
     * Puts item into equipment slot and applies its attribute modifiers. Client doesn't apply them itself, server
     * does it and syncs attributes, so armor counts in {@link LivingEntity#getArmorValue()} only this way.
     */
    public void equip(LivingEntity entity, EquipmentSlot slot, ItemStack stack) {
        entity.getItemBySlot(slot).forEachModifier(slot, (attribute, modifier) -> {
            AttributeInstance instance = entity.getAttribute(attribute);
            if (instance != null) {
                instance.removeModifier(modifier.id());
            }
        });
        entity.setItemSlot(slot, stack);
        // same as LivingEntity.collectEquipmentChanges
        stack.forEachModifier(slot, (attribute, modifier) -> {
            AttributeInstance instance = entity.getAttribute(attribute);
            if (instance != null) {
                instance.removeModifier(modifier.id());
                instance.addTransientModifier(modifier);
            }
        });
    }

    private void addPlayerInfo(GameProfile profile, GameType gameType) {
        PlayerInfo info = new PlayerInfo(profile, false);
        ((PlayerInfoInvoker) info).setGameMode_Test(gameType);
        ((ClientPacketListenerAccessor) listener).getPlayerInfoMap_Test().put(profile.id(), info);
    }

    private void loadChunk(int x, int z) {
        // the rest of ClientChunkCache.replaceWithPacketData with an empty chunk
        ClientChunkCacheStorageInvoker storage = (ClientChunkCacheStorageInvoker) (Object) ((ClientChunkCacheAccessor) level.getChunkSource()).getStorage_CU();
        if (!storage.inRange_Test(x, z)) {
            throw new IllegalStateException("Chunk is out of client storage range: " + x + ", " + z);
        }
        LevelChunk chunk = new LevelChunk(level, new ChunkPos(x, z));
        chunk.initializeLightSources();
        storage.replace_Test(storage.getIndex_Test(x, z), chunk);
        level.onChunkLoaded(chunk.getPos());
        // The Fabric entrypoint that forwards ClientChunkEvents is skipped by the minimal client.
        Events.RawChunkLoaded.trigger(chunk);
    }

    private static GameProfile createProfile(String name) {
        return new GameProfile(UUIDUtil.createOfflinePlayerUUID(name), name);
    }
}