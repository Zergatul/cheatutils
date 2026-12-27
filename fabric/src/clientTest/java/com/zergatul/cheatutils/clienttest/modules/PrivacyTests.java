package com.zergatul.cheatutils.clienttest.modules;

import com.google.common.hash.Hashing;
import com.zergatul.cheatutils.clienttest.ClientSession;
import net.minecraft.client.resources.DownloadedPackSource;
import net.minecraft.server.packs.repository.PackSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.*;

public class PrivacyTests {

    @Test
    public void latePackFailureDoesNotClearNewServersPack(@TempDir Path directory) throws IOException {
        try (ClientSession session = new ClientSession()) {
            session.join(0);
            // Use vanilla's cache path to skip HTTP and hold the pack application until after reconnect.
            URL url = new URL("https://packs.invalid/test.zip");
            Path file = directory.resolve(Hashing.sha1().hashString(url.toString(), StandardCharsets.UTF_8).toString());
            Files.createFile(file);
            CompletableFuture<Void> applying = new CompletableFuture<>();
            DownloadedPackSource packs = new DownloadedPackSource(directory.toFile()) {
                @Override
                public CompletableFuture<Void> setServerPack(File pack, PackSource source) {
                    return applying;
                }

                @Override
                public CompletableFuture<Void> clearServerPack() {
                    return fail("Old failure cleared the new server's pack");
                }
            };
            CompletableFuture<?> download = packs.downloadAndSelectResourcePack(url, "", true);
            assertFalse(download.isDone());
            session.disconnect();
            session.join(0);

            IOException failure = new IOException("Failed to apply old pack");
            applying.completeExceptionally(failure);
            assertTrue(download.isDone());
            assertSame(failure, assertThrows(CompletionException.class, download::join).getCause());
            assertFalse(Files.exists(file));
        }
    }
}
