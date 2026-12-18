package com.zergatul.cheatutils.clienttest;

import com.zergatul.cheatutils.concurrent.ClientTickEndExecutor;
import com.zergatul.cheatutils.modules.automation.schematica.Schematica;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

public class SchematicaDownloadTests {

    @AutoClose
    private final ClientSession session = new ClientSession();

    @ParameterizedTest
    @CsvSource({
            // x1, z1, x2, z2, missing chunk X and Z
            "15, 0, 17, 1, 1, 0",
            "0, 15, 1, 17, 0, 1",
            "0, 0, 1, 16, 0, 1",
            "0, 7, 16, 7, 1, 0",
            "-1, 0, -1, 0, -1, 0"
    })
    public void rejectsUnloadedChunk(int x1, int z1, int x2, int z2, int chunkX, int chunkZ) {
        session.join(0);
        var result = download(x1, z1, x2, z2);
        assertEquals("Chunk [%d; %d] is not loaded".formatted(chunkX, chunkZ), result.error());
        assertNull(result.data());
    }

    @Test
    public void acceptsLoadedSelectionEndingAtChunkEdge() {
        session.join(0);
        var result = download(0, 0, 15, 15);
        assertNull(result.error());
        assertNotNull(result.data());
    }

    private Schematica.DownloadInfo download(int x1, int z1, int x2, int z2) {
        // Initialize the executor and its tick handlers on the client thread.
        assertFalse(ClientTickEndExecutor.INSTANCE.isShutdown());
        Schematica schematica = Schematica.INSTANCE;
        // The web request blocks until the client processes the download at tick end.
        var result = CompletableFuture.supplyAsync(() -> schematica.download("schem-v1", x1, 64, z1, x2, 64, z2))
                .orTimeout(5, TimeUnit.SECONDS);
        while (!result.isDone()) {
            session.tick(1);
        }
        return result.join();
    }
}
