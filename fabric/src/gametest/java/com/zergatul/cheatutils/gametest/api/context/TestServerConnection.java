package com.zergatul.cheatutils.gametest.api.context;

import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;

/** Connection of a singleplayer world. In 4.3.5 this is {@code TestClientWorldContext} plus parts of 6.x. */
public interface TestServerConnection {

    /**
     * The default timeout in ticks to wait for chunks to load/render (1 minute).
     */
    int DEFAULT_CHUNK_LOAD_TIMEOUT = SharedConstants.TICKS_PER_MINUTE;

    /**
     * Waits for all chunks that will be downloaded from the server to be downloaded. Fails if the chunks haven't been
     * downloaded after {@link #DEFAULT_CHUNK_LOAD_TIMEOUT} ticks. See {@link #waitForChunksDownload(int)} for details.
     *
     * @return The number of ticks waited
     */
    default int waitForChunksDownload() {
        return waitForChunksDownload(DEFAULT_CHUNK_LOAD_TIMEOUT);
    }

    /**
     * Waits for all chunks that will be downloaded from the server to be downloaded. After this, the client level
     * returns the expected blocks, but the chunks may not appear in screenshots yet, use
     * {@link #waitForChunksRender(int)} for that. Fails if the chunks haven't been downloaded after {@code timeout}
     * ticks.
     *
     * @param timeout The number of ticks before timing out
     * @return The number of ticks waited
     */
    int waitForChunksDownload(int timeout);

    /**
     * Waits for all chunks to be downloaded and rendered. Fails if the chunks haven't been downloaded and rendered
     * after {@link #DEFAULT_CHUNK_LOAD_TIMEOUT} ticks.
     *
     * @return The number of ticks waited
     */
    default int waitForChunksRender() {
        return waitForChunksRender(DEFAULT_CHUNK_LOAD_TIMEOUT);
    }

    /**
     * Waits for all chunks to be downloaded and rendered. Fails if the chunks haven't been downloaded and rendered
     * after {@code timeout} ticks.
     *
     * @param timeout The number of ticks before timing out
     * @return The number of ticks waited
     */
    default int waitForChunksRender(int timeout) {
        return waitForChunksRender(true, timeout);
    }

    /**
     * Waits for all chunks to be rendered, optionally waiting for chunks to be downloaded first. Fails if the chunks
     * haven't been rendered (and optionally downloaded) after {@link #DEFAULT_CHUNK_LOAD_TIMEOUT} ticks.
     *
     * @param waitForDownload Whether to wait for chunks to be downloaded
     * @return The number of ticks waited
     */
    default int waitForChunksRender(boolean waitForDownload) {
        return waitForChunksRender(waitForDownload, DEFAULT_CHUNK_LOAD_TIMEOUT);
    }

    /**
     * Waits for all chunks to be rendered, optionally waiting for chunks to be downloaded first. Fails if the chunks
     * haven't been rendered (and optionally downloaded) after {@code timeout} ticks.
     *
     * @param waitForDownload Whether to wait for chunks to be downloaded
     * @param timeout The number of ticks before timing out
     * @return The number of ticks waited
     */
    int waitForChunksRender(boolean waitForDownload, int timeout);

    /**
     * Waits for all packets that have already been sent on the server to be received and processed by the client.
     *
     * <p>The server batches some updates and sends them later in the tick. Block changes need a
     * {@link ClientGameTestContext#waitTick()} before calling this method, and entity updates are handled by
     * {@link #waitForClientboundEntityUpdates}. Waiting a tick instead of calling this method is not reliable.
     */
    void waitForClientboundPackets();

    /**
     * Waits for all packets that have already been sent on the client to be received and processed by the server.
     */
    void waitForServerboundPackets();

    /**
     * Waits for updates to entities of the specified types on the server to be sent, and received and processed by
     * the client. This waits the maximum of all the update intervals of the specified entity types, then waits for
     * the packets to be received. Some entities interpolate on the client after this.
     *
     * @param entityType The entity type to wait for
     * @param moreEntityTypes Additional entity types to wait for
     */
    void waitForClientboundEntityUpdates(EntityType<?> entityType, EntityType<?>... moreEntityTypes);

    /**
     * Gets the client player.
     *
     * <p>This method can only be called from the render (client) thread.
     *
     * @return The client player
     */
    LocalPlayer getClientPlayer();

    /**
     * Gets the server player corresponding to the connected client.
     *
     * <p>This method can only be called from the server thread.
     *
     * @return The server player
     */
    ServerPlayer getServerPlayer();

    /**
     * Gets the client level.
     *
     * <p>This method can only be called from the render (client) thread.
     *
     * @return The client level
     */
    ClientLevel getClientLevel();

    /**
     * Gets the server level of the same dimension as the client level.
     *
     * <p>This method can only be called from the server thread.
     *
     * @return The server level
     */
    ServerLevel getServerLevel();
}
